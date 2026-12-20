package com.holoai.assistant.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class UiNodeInfo(
    val text: String,
    val contentDesc: String,
    val viewId: String,
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int
)

data class ScreenshotData(
    val jpegBytes: ByteArray,
    val imageWidth: Int,
    val imageHeight: Int,
    val deviceWidth: Int,
    val deviceHeight: Int
)

object PhoneBridge {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastNodes = MutableStateFlow<List<UiNodeInfo>>(emptyList())
    val lastNodes: StateFlow<List<UiNodeInfo>> = _lastNodes.asStateFlow()

    @Volatile
    internal var serviceInstance: HoloAccessibilityService? = null

    internal fun attach(service: HoloAccessibilityService) {
        serviceInstance = service
        _connected.value = true
    }

    internal fun detach() {
        serviceInstance = null
        _connected.value = false
    }

    fun readScreen(): Pair<Boolean, List<UiNodeInfo>> {
        val svc = serviceInstance ?: return false to emptyList()
        val nodes = svc.captureUiNodes()
        _lastNodes.value = nodes
        return true to nodes
    }

    suspend fun tap(x: Float, y: Float): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performTap(x, y)
    }

    suspend fun tapText(target: String): Pair<Boolean, String> {
        val svc = serviceInstance ?: return false to "Accessibility service not enabled."
        return svc.performTapByText(target)
    }

    suspend fun swipe(direction: String): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performSwipe(direction)
    }

    suspend fun press(x: Float, y: Float, durationMs: Long): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performPress(x, y, durationMs)
    }

    suspend fun swipePoints(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performSwipePoints(x1, y1, x2, y2, durationMs)
    }

    /** Screenshot (Android 11+) downscaled to [maxWidth]px as JPEG, for vision-capable models. */
    suspend fun takeScreenshot(maxWidth: Int = 512): ScreenshotData? {
        val svc = serviceInstance ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val bytes = svc.captureScreenshotJpeg(maxWidth) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val dm = svc.resources.displayMetrics
        return ScreenshotData(
            jpegBytes = bytes,
            imageWidth = if (bounds.outWidth > 0) bounds.outWidth else dm.widthPixels,
            imageHeight = if (bounds.outHeight > 0) bounds.outHeight else dm.heightPixels,
            deviceWidth = dm.widthPixels,
            deviceHeight = dm.heightPixels
        )
    }

    fun typeText(text: String): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performTypeText(text)
    }

    fun globalAction(action: String): Boolean {
        val svc = serviceInstance ?: return false
        return svc.performNamedGlobalAction(action)
    }

    suspend fun tryUnlockScreen(): String {
        val svc = serviceInstance ?: return "Accessibility service not enabled, so the screen cannot be unlocked by HoloAI."
        return svc.trySwipeUnlock()
    }

    fun openApp(context: Context, appQuery: String): Pair<Boolean, String> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
        val q = appQuery.trim().lowercase()

        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label == q || pkg == q
        } ?: apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains(q) || pkg.contains(q)
        }

        if (match == null) {
            return false to "Could not find an installed app matching '$appQuery'."
        }

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return false to "App '${match.loadLabel(pm)}' has no launchable activity."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return true to "Opened ${match.loadLabel(pm)} (${match.activityInfo.packageName})."
    }
}

class HoloAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        PhoneBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Events handled on-demand when AI or user inspects the screen
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        PhoneBridge.detach()
        super.onDestroy()
    }

    fun captureUiNodes(): List<UiNodeInfo> {
        val root = rootInActiveWindow ?: return emptyList()
        val list = mutableListOf<UiNodeInfo>()
        collectNodes(root, list, depth = 0)
        return list.take(80)
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, out: MutableList<UiNodeInfo>, depth: Int) {
        if (node == null || depth > 24 || out.size >= 80) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val viewId = node.viewIdResourceName?.substringAfterLast("/") ?: ""

        if ((text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) &&
            rect.width() > 0 && rect.height() > 0
        ) {
            out.add(
                UiNodeInfo(
                    text = text,
                    contentDesc = desc,
                    viewId = viewId,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }

        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out, depth + 1)
        }
    }

    suspend fun performTap(x: Float, y: Float): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    suspend fun performSwipe(direction: String): Boolean = suspendCancellableCoroutine { cont ->
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val (x1, y1, x2, y2) = when (direction.lowercase()) {
            "up" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.78f)
            "left" -> listOf(w * 0.85f, h * 0.5f, w * 0.15f, h * 0.5f)
            "right" -> listOf(w * 0.15f, h * 0.5f, w * 0.85f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.75f, w * 0.5f, h * 0.25f) // down (scroll down)
        }
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 200L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    suspend fun performTapByText(target: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window."
        val q = target.trim().lowercase()
        val match = findNodeByQuery(root, q)
        if (match != null) {
            if (match.isClickable && match.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true to "Clicked '$target' via Accessibility action."
            }
            val rect = Rect()
            match.getBoundsInScreen(rect)
            val tapped = performTap(rect.centerX().toFloat(), rect.centerY().toFloat())
            return tapped to if (tapped) "Tapped '$target' at (${rect.centerX()}, ${rect.centerY()})." else "Tap failed."
        }
        return false to "Could not find UI element matching '$target'."
    }

    private fun findNodeByQuery(node: AccessibilityNodeInfo?, q: String): AccessibilityNodeInfo? {
        if (node == null || q.isEmpty()) return null
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        if (text.contains(q) || desc.contains(q) || id.contains(q)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val childMatch = findNodeByQuery(node.getChild(i), q)
            if (childMatch != null) return childMatch
        }
        return null
    }

    fun performTypeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = if (focused != null && focused.isEditable) focused else findFirstEditable(root)
        target ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    suspend fun performPress(x: Float, y: Float, durationMs: Long): Boolean = suspendCancellableCoroutine { cont ->
        val dur = durationMs.coerceIn(50L, 10_000L)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    suspend fun performSwipePoints(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean =
        suspendCancellableCoroutine { cont ->
            val dur = durationMs.coerceIn(100L, 2_000L)
            val path = Path().apply {
                moveTo(x1, y1)
                lineTo(x2, y2)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) cont.resume(false)
        }

    /** Requires Android 11 (API 30) and canTakeScreenshot in the service config. Returns null on failure. */
    suspend fun captureScreenshotJpeg(maxWidth: Int = 512, quality: Int = 62): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            var result: ByteArray? = null
                            try {
                                val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                                val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                hw?.recycle()
                                if (soft != null) {
                                    val scaled: Bitmap = if (soft.width > maxWidth) {
                                        val targetH = (soft.height.toLong() * maxWidth / soft.width).toInt().coerceAtLeast(1)
                                        Bitmap.createScaledBitmap(soft, maxWidth, targetH, true)
                                    } else {
                                        soft
                                    }
                                    val out = ByteArrayOutputStream()
                                    if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                                        result = out.toByteArray()
                                    }
                                    if (scaled !== soft) scaled.recycle()
                                    soft.recycle()
                                }
                            } catch (_: Exception) {
                                result = null
                            } finally {
                                try {
                                    screenshot.hardwareBuffer.close()
                                } catch (_: Exception) {
                                }
                            }
                            if (cont.isActive) cont.resume(result)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /**
     * Best-effort unlock for swipe-only (no credential) lock screens. Secure
     * PIN/password/biometric locks cannot be bypassed by any app — reported honestly.
     */
    suspend fun trySwipeUnlock(): String {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && !km.isKeyguardLocked) return "Screen is not locked."
        val secure = km?.isDeviceSecure ?: false
        if (secure) {
            return "Device is locked with a PIN, password, pattern, or biometric. Android blocks apps from bypassing " +
                "this lock screen, so voice commands cannot unlock it. Unlock the phone manually with your credential, then HoloAI can run."
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val ok = performSwipePoints(w * 0.5f, h * 0.85f, w * 0.5f, h * 0.2f, 300L)
        if (!ok) return "Swipe unlock attempt failed (gesture not dispatched)."
        delay(700)
        val stillLocked = km?.isKeyguardLocked ?: true
        return if (!stillLocked) {
            "Screen unlocked: dismissed the swipe-only lock screen."
        } else {
            "Swiped up to unlock, but the screen is still locked. This device may require a credential or the " +
                "lock screen could not be dismissed by gesture — unlock it manually."
        }
    }

    fun performNamedGlobalAction(action: String): Boolean {
        val code = when (action.lowercase()) {
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> GLOBAL_ACTION_BACK
        }
        return performGlobalAction(code)
    }
}
