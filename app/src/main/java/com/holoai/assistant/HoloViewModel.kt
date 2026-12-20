package com.holoai.assistant

import android.app.Application
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.holoai.assistant.ai.AiProvider
import com.holoai.assistant.ai.AttachmentKind
import com.holoai.assistant.ai.ChatAttachment
import com.holoai.assistant.ai.ChatMessage
import com.holoai.assistant.ai.CloudAiClient
import com.holoai.assistant.ai.HoloOrbState
import com.holoai.assistant.ai.MessageRole
import com.holoai.assistant.ai.SettingsConfig
import com.holoai.assistant.ai.ToolCall
import com.holoai.assistant.ai.ToolParser
import com.holoai.assistant.browser.BrowserController
import com.holoai.assistant.data.SettingsStore
import com.holoai.assistant.phone.PhoneBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

class HoloViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val aiClient = CloudAiClient()
    val browserController = BrowserController()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<SettingsConfig> = _settings.asStateFlow()

    private val _orbState = MutableStateFlow(HoloOrbState.IDLE)
    val orbState: StateFlow<HoloOrbState> = _orbState.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.ASSISTANT,
                content = "HoloAI online. Drag my 3D hologram anytime, ask me anything, tap the mic for hands-free talking, attach files/images/videos with +, open the Built-in Browser, or enable Accessibility Control so I can navigate your whole phone.",
                providerLabel = "System",
                isSystemNotice = true
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _activeTab = MutableStateFlow(0)
    val activeTab: StateFlow<Int> = _activeTab.asStateFlow()

    private val _fetchedModels = MutableStateFlow<Map<AiProvider, List<String>>>(emptyMap())
    val fetchedModels: StateFlow<Map<AiProvider, List<String>>> = _fetchedModels.asStateFlow()

    private val _settingsStatus = MutableStateFlow<Pair<Boolean, String>?>(null)
    val settingsStatus: StateFlow<Pair<Boolean, String>?> = _settingsStatus.asStateFlow()

    private val _settingsBusy = MutableStateFlow(false)
    val settingsBusy: StateFlow<Boolean> = _settingsBusy.asStateFlow()

    fun selectTab(index: Int) {
        _activeTab.value = index
    }

    fun updateSettings(updated: SettingsConfig) {
        _settings.value = updated
        settingsStore.save(updated)
    }

    fun fetchModels(config: SettingsConfig) {
        updateSettings(config)
        viewModelScope.launch {
            _settingsBusy.value = true
            _settingsStatus.value = null
            val res = aiClient.fetchAvailableModels(config)
            _settingsBusy.value = false
            res.onSuccess { list ->
                _fetchedModels.value = _fetchedModels.value + (config.provider to list)
                _settingsStatus.value = true to "Loaded ${list.size} models for ${config.provider.displayName}."
            }.onFailure { err ->
                _settingsStatus.value = false to (err.message ?: "Failed to fetch models.")
            }
        }
    }

    fun testConnection(config: SettingsConfig) {
        updateSettings(config)
        viewModelScope.launch {
            _settingsBusy.value = true
            _settingsStatus.value = null
            val res = aiClient.testConnection(config)
            _settingsBusy.value = false
            res.onSuccess { msg ->
                _settingsStatus.value = true to msg
            }.onFailure { err ->
                _settingsStatus.value = false to (err.message ?: "Connection test failed.")
            }
        }
    }

    fun clearChat() {
        _messages.value = listOf(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.ASSISTANT,
                content = "Memory cleared. Ready for your next command.",
                providerLabel = _settings.value.provider.displayName,
                isSystemNotice = true
            )
        )
    }

    fun sendMessage(text: String, attachments: List<ChatAttachment> = emptyList()) {
        val trimmed = text.trim()
        if ((trimmed.isEmpty() && attachments.isEmpty()) || _orbState.value != HoloOrbState.IDLE) return

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            content = trimmed,
            attachments = attachments
        )
        _messages.value = _messages.value + userMsg

        viewModelScope.launch(
            CoroutineExceptionHandler { _, error ->
                if (error !is CancellationException) {
                    _orbState.value = HoloOrbState.IDLE
                    _messages.value = _messages.value + ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        content = "Error: ${error.message ?: error.javaClass.simpleName}",
                        providerLabel = "System",
                        isError = true
                    )
                }
            }
        ) {
            runAgentLoop()
        }
    }

    fun askAboutCurrentPage() {
        viewModelScope.launch {
            val pageText = browserController.readPageText()
            _activeTab.value = 0
            sendMessage("Summarize and analyze this webpage I have open:\n\n$pageText")
        }
    }

    private suspend fun runAgentLoop() {
        var currentAssistantId: String? = null
        try {
        val cfg = _settings.value
        val maxRounds = 10

        for (round in 0 until maxRounds) {
            _orbState.value = HoloOrbState.THINKING
            val assistantId = UUID.randomUUID().toString()
            currentAssistantId = assistantId
            val placeholder = ChatMessage(
                id = assistantId,
                role = MessageRole.ASSISTANT,
                content = "",
                providerLabel = "${cfg.provider.displayName} • ${cfg.activeModel()}",
                isStreaming = true
            )
            _messages.value = _messages.value + placeholder

            val rawResponse = StringBuilder()
            // Keep only the latest tool screenshot in the API history (older ones are
            // still shown in chat) so long game sessions don't resend every frame.
            // Likewise, after the first round drop raw user videos (their sampled
            // frame sheets stay) so gameplay analysis is not resent every move.
            val historyForApi = _messages.value.dropLast(1).let { msgs ->
                val lastShotIdx = msgs.indexOfLast { it.role == MessageRole.TOOL && it.attachments.isNotEmpty() }
                msgs.mapIndexed { idx, msg ->
                    val atts = when {
                        msg.role == MessageRole.TOOL && msg.attachments.isNotEmpty() && idx != lastShotIdx ->
                            emptyList()
                        round > 0 && msg.role == MessageRole.USER ->
                            msg.attachments.filter { it.kind != AttachmentKind.VIDEO }
                        else -> msg.attachments
                    }
                    if (atts == msg.attachments) msg else msg.copy(attachments = atts)
                }
            }
            val result = aiClient.streamChat(
                config = cfg,
                history = historyForApi
            ) { delta ->
                _orbState.value = HoloOrbState.STREAMING
                rawResponse.append(delta)
                val visible = ToolParser.stripTools(rawResponse.toString())
                updateMessageContent(assistantId, visible.ifEmpty { "..." }, streaming = true)
            }

            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message ?: "Unknown error"
                updateMessageContent(assistantId, "Error: $err", streaming = false, isError = true)
                break
            }

            val fullText = result.getOrDefault(rawResponse.toString())
            val tools = ToolParser.extractTools(fullText)
            val cleanText = ToolParser.stripTools(fullText)

            if (tools.isEmpty()) {
                updateMessageContent(
                    assistantId,
                    cleanText.ifEmpty { "(Empty response)" },
                    streaming = false
                )
                break
            }

            // Show any assistant commentary before tool execution
            updateMessageContent(
                assistantId,
                if (cleanText.isNotEmpty()) cleanText else "Executing ${tools.joinToString { it.name }}...",
                streaming = false
            )

            _orbState.value = HoloOrbState.EXECUTING
            val observations = mutableListOf<String>()
            val observationAttachments = mutableListOf<ChatAttachment>()
            for (tool in tools) {
                try {
                    if (tool.name == "see_screen") {
                        val shot = PhoneBridge.takeScreenshot()
                        if (shot == null) {
                            observations.add(
                                "see_screen failed: screenshot needs Android 11+ and the Accessibility service enabled. " +
                                    "Tell the user to enable HoloAI Phone Controller in Accessibility Settings."
                            )
                        } else {
                            observationAttachments.add(
                                ChatAttachment(
                                    id = UUID.randomUUID().toString(),
                                    name = "screenshot-${System.currentTimeMillis()}.jpg",
                                    mimeType = "image/jpeg",
                                    kind = AttachmentKind.IMAGE,
                                    sizeBytes = shot.jpegBytes.size.toLong(),
                                    base64Data = Base64.encodeToString(shot.jpegBytes, Base64.NO_WRAP)
                                )
                            )
                            val sx = shot.deviceWidth.toDouble() / shot.imageWidth.coerceAtLeast(1)
                            val sy = shot.deviceHeight.toDouble() / shot.imageHeight.coerceAtLeast(1)
                            observations.add(
                                "see_screen: screenshot attached as an image (image size ${shot.imageWidth}x${shot.imageHeight}). " +
                                    "Device screen is ${shot.deviceWidth}x${shot.deviceHeight} pixels. tap/press/swipe_xy take DEVICE pixels: " +
                                    "deviceX = imageX * $sx, deviceY = imageY * $sy."
                            )
                        }
                    } else {
                        observations.add(executeTool(tool))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    observations.add("Tool '${tool.name}' failed: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            val obsText = observations.joinToString("\n\n")
            _messages.value = _messages.value + ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.TOOL,
                content = obsText,
                providerLabel = "Device Tool",
                attachments = observationAttachments
            )
        }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val id = currentAssistantId
            if (id != null) {
                updateMessageContent(
                    id,
                    "Error: ${e.message ?: e.javaClass.simpleName}",
                    streaming = false,
                    isError = true
                )
            }
        } finally {
            _orbState.value = HoloOrbState.IDLE
        }
    }

    private fun updateMessageContent(
        id: String,
        text: String,
        streaming: Boolean,
        isError: Boolean = false
    ) {
        _messages.value = _messages.value.map { msg ->
            if (msg.id == id) msg.copy(content = text, isStreaming = streaming, isError = isError) else msg
        }
    }

    private suspend fun executeTool(tool: ToolCall): String {
        val args = runCatching { JSONObject(tool.argsJson) }.getOrElse { JSONObject() }
        val ctx = getApplication<Application>()

        return when (tool.name) {
            "read_screen" -> {
                val (ok, nodes) = PhoneBridge.readScreen()
                if (!ok) {
                    "read_screen failed: Accessibility Service is not enabled."
                } else {
                    val summary = nodes.take(35).joinToString("\n") { n ->
                        "- text='${n.text}' desc='${n.contentDesc}' id='${n.viewId}' clickable=${n.clickable} center=(${n.centerX},${n.centerY})"
                    }
                    "read_screen (${nodes.size} elements):\n$summary"
                }
            }
            "tap" -> {
                val x = args.optDouble("x", 540.0).toFloat()
                val y = args.optDouble("y", 960.0).toFloat()
                val ok = PhoneBridge.tap(x, y)
                if (ok) "Tapped ($x, $y)." else "tap failed: Accessibility Service not enabled."
            }
            "tap_text" -> {
                val target = args.optString("target", "")
                val (_, msg) = PhoneBridge.tapText(target)
                msg
            }
            "swipe" -> {
                val dir = args.optString("direction", "down")
                val ok = PhoneBridge.swipe(dir)
                if (ok) "Swiped $dir." else "swipe failed: Accessibility Service not enabled."
            }
            "swipe_xy" -> {
                val x1 = args.optDouble("fromX", 540.0).toFloat()
                val y1 = args.optDouble("fromY", 1400.0).toFloat()
                val x2 = args.optDouble("toX", 540.0).toFloat()
                val y2 = args.optDouble("toY", 800.0).toFloat()
                val dur = args.optLong("durationMs", 300L)
                val ok = PhoneBridge.swipePoints(x1, y1, x2, y2, dur)
                if (ok) "Swiped ($x1,$y1) -> ($x2,$y2) over ${dur}ms." else "swipe_xy failed: Accessibility Service not enabled."
            }
            "press" -> {
                val x = args.optDouble("x", 540.0).toFloat()
                val y = args.optDouble("y", 960.0).toFloat()
                val dur = args.optLong("durationMs", 600L)
                val ok = PhoneBridge.press(x, y, dur)
                if (ok) "Pressed ($x, $y) for ${dur}ms." else "press failed: Accessibility Service not enabled."
            }
            "wait" -> {
                val ms = args.optLong("ms", 500L).coerceIn(0L, 5000L)
                delay(ms)
                "Waited ${ms}ms."
            }
            "type_text" -> {
                val text = args.optString("text", "")
                val ok = PhoneBridge.typeText(text)
                if (ok) "Typed '$text'." else "type_text failed: no editable field focused or Accessibility disabled."
            }
            "global_action" -> {
                val act = args.optString("action", "back")
                val ok = PhoneBridge.globalAction(act)
                if (ok) "Performed global action '$act'." else "global_action failed: Accessibility disabled."
            }
            "unlock_screen" -> {
                PhoneBridge.tryUnlockScreen()
            }
            "open_app" -> {
                val app = args.optString("app", "")
                val (_, msg) = PhoneBridge.openApp(ctx, app)
                msg
            }
            "browser_open" -> {
                val url = args.optString("url", "https://duckduckgo.com")
                val loaded = browserController.loadUrl(url)
                _activeTab.value = 1
                "Opened $loaded in Built-in Browser."
            }
            "browser_search" -> {
                val query = args.optString("query", "")
                val loaded = browserController.search(query)
                _activeTab.value = 1
                "Searched '$query' ($loaded) in Built-in Browser."
            }
            "browser_read" -> {
                val text = browserController.readPageText()
                "browser_read:\n$text"
            }
            "browser_eval_js" -> {
                val script = args.optString("script", "document.title")
                val res = browserController.evalJs(script)
                "browser_eval_js result:\n$res"
            }
            "browser_snapshot" -> {
                val text = browserController.snapshotPage()
                "browser_snapshot:\n$text"
            }
            "browser_click" -> {
                val target = args.optString("target", "")
                val res = browserController.clickByText(target)
                "browser_click('$target') -> $res"
            }
            "browser_fill" -> {
                val target = args.optString("target", "")
                val value = args.optString("text", "")
                val res = browserController.fillField(target, value)
                "browser_fill('$target') -> $res"
            }
            "browser_submit" -> {
                val res = browserController.submitPage()
                "browser_submit -> $res"
            }
            else -> "Unknown tool '${tool.name}'."
        }
    }
}
