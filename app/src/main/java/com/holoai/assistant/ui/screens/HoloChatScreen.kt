package com.holoai.assistant.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.holoai.assistant.ai.AttachmentKind
import com.holoai.assistant.ai.AttachmentReader
import com.holoai.assistant.ai.ChatAttachment
import com.holoai.assistant.ai.ChatMessage
import com.holoai.assistant.ai.HoloOrbState
import com.holoai.assistant.ai.MessageRole
import com.holoai.assistant.ui.holo.HoloOrbView
import com.holoai.assistant.ui.theme.HoloColors
import com.holoai.assistant.voice.VoiceController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HoloChatScreen(
    messages: List<ChatMessage>,
    orbState: HoloOrbState,
    providerLabel: String,
    hasApiKey: Boolean,
    onSend: (String, List<ChatAttachment>) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<ChatAttachment>>(emptyList()) }
    var attachError by remember { mutableStateOf<String?>(null) }
    var readingAttachments by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    fun loadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            readingAttachments = true
            attachError = null
            try {
                val loaded = withContext(Dispatchers.IO) { AttachmentReader.readAll(context, uris) }
                val room = AttachmentReader.MAX_ATTACHMENTS_PER_MESSAGE - pendingAttachments.size
                if (loaded.size > room) {
                    attachError = "Only the first ${AttachmentReader.MAX_ATTACHMENTS_PER_MESSAGE} attachments per message are kept."
                }
                if (room > 0) {
                    pendingAttachments = pendingAttachments + loaded.take(room)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                attachError = e.message ?: "Could not read that file."
            } finally {
                readingAttachments = false
            }
        }
    }

    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        loadUris(uris)
    }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        loadUris(uris)
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        loadUris(uris)
    }

    fun submitCurrent() {
        if (input.isBlank() && pendingAttachments.isEmpty()) return
        onSend(input, pendingAttachments)
        input = ""
        pendingAttachments = emptyList()
        attachError = null
    }

    var handsFree by remember { mutableStateOf(false) }
    var speakNextReply by remember { mutableStateOf(false) }
    var wakeMode by remember { mutableStateOf(false) }
    var wakeAwaitingCommand by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var lastSpokenId by remember { mutableStateOf<String?>(null) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val voiceController = remember { VoiceController(context) }

    DisposableEffect(voiceController) {
        voiceController.onListeningChanged = { value -> isListening = value }
        voiceController.onSpeakingChanged = { value -> isSpeaking = value }
        onDispose { voiceController.release() }
    }

    fun isSleepPhrase(lower: String): Boolean =
        listOf("jarvis sleep", "go to sleep", "sleep mode", "stop listening", "jarvis stop")
            .any { lower.contains(it) }

    fun wakeCommandRemainder(raw: String): String {
        var t = raw.lowercase()
        val idx = t.indexOf("jarvis")
        if (idx < 0) return ""
        t = t.substring(idx + "jarvis".length)
        val prefixes = listOf("wake up", "wakeup", "wake", "hey", "okay", "ok", ",", ".")
        var changed = true
        while (changed) {
            changed = false
            val trimmed = t.trim()
            for (prefix in prefixes) {
                if (trimmed.startsWith(prefix)) {
                    t = trimmed.substring(prefix.length)
                    changed = true
                    break
                }
            }
            if (!changed) t = trimmed
        }
        return t.trim()
    }

    // Single self-recursive listen entry point for both modes: wake=true listens
    // for the "Jarvis" wake word, wake=false listens for one spoken command.
    // (Separate mutually-calling local functions do not compile in Kotlin.)
    fun listenSession(wake: Boolean) {
        if (wake && !wakeMode) return
        if (orbState != HoloOrbState.IDLE || isSpeaking) return
        if (!voiceController.isRecognitionAvailable()) {
            voiceError = "Voice recognition isn't available on this phone (the Google app may be needed for speech recognition)."
            handsFree = false
            wakeMode = false
            wakeAwaitingCommand = false
            speakNextReply = false
            return
        }
        if (!wake) voiceError = null
        voiceController.listen(
            onResult = { spoken ->
                isListening = false
                val text = spoken.trim()
                val lower = text.lowercase()
                if (wake) {
                    if (!wakeMode) return@listen
                    when {
                        isSleepPhrase(lower) -> {
                            wakeMode = false
                            wakeAwaitingCommand = false
                            speakNextReply = false
                            voiceController.speak("Going to sleep", null)
                        }
                        lower.contains("jarvis") -> {
                            val command = wakeCommandRemainder(text)
                            if (command.isNotBlank()) {
                                // "Jarvis wake up <command>" in a single utterance.
                                wakeAwaitingCommand = false
                                handsFree = false
                                speakNextReply = true
                                onSend(command, emptyList())
                            } else {
                                // Wake word only: acknowledge, then listen for the command.
                                wakeAwaitingCommand = true
                                handsFree = true
                                speakNextReply = true
                                voiceController.speak("Yes?") {
                                    if (wakeMode && orbState == HoloOrbState.IDLE) {
                                        listenSession(false)
                                    }
                                }
                            }
                        }
                        else -> {
                            // Unrelated speech: keep silently waiting for the wake word.
                            scope.launch {
                                delay(400)
                                listenSession(true)
                            }
                        }
                    }
                } else {
                    handsFree = false
                    when {
                        isSleepPhrase(lower) -> {
                            wakeMode = false
                            wakeAwaitingCommand = false
                            speakNextReply = false
                            voiceController.speak("Going to sleep", null)
                        }
                        text.isEmpty() -> {
                            speakNextReply = false
                            wakeAwaitingCommand = false
                            voiceError = "Didn't hear anything. Tap the mic and try again."
                            if (wakeMode) {
                                scope.launch {
                                    delay(500)
                                    listenSession(true)
                                }
                            }
                        }
                        else -> {
                            wakeAwaitingCommand = false
                            onSend(text, emptyList())
                        }
                    }
                }
            },
            onError = { code ->
                isListening = false
                if (wake) {
                    if (wakeMode && !isSpeaking) {
                        scope.launch {
                            delay(600)
                            listenSession(true)
                        }
                    }
                } else {
                    handsFree = false
                    wakeAwaitingCommand = false
                    speakNextReply = false
                    if (wakeMode && !isSpeaking) {
                        scope.launch {
                            delay(600)
                            listenSession(true)
                        }
                    } else {
                        // Error codes 6 = speech timeout, 7 = no match heard.
                        voiceError = if (code == 6 || code == 7) {
                            "Didn't hear anything. Tap the mic and try again."
                        } else {
                            "Voice listening stopped (error $code). Tap the mic to try again."
                        }
                    }
                }
            }
        )
    }


    fun speakReply(raw: String) {
        val clean = cleanForSpeech(raw)
        if (clean.isBlank()) {
            speakNextReply = false
            handsFree = false
            if (wakeMode) listenSession(true)
            return
        }
        voiceController.speak(clean) {
            isSpeaking = false
            // Task done: no command listening loop (that was the beep loop).
            // Wake mode resumes silently waiting for "Jarvis"; otherwise stay silent
            // until the user taps the mic again.
            speakNextReply = false
            handsFree = false
            if (wakeMode && orbState == HoloOrbState.IDLE) {
                listenSession(true)
            }
        }
    }

    fun enableWakeMode() {
        voiceController.onListeningChanged = { value -> isListening = value }
        voiceController.onSpeakingChanged = { value -> isSpeaking = value }
        voiceError = null
        lastSpokenId = messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.id
        handsFree = true
        speakNextReply = true
        wakeMode = true
        wakeAwaitingCommand = false
        listenSession(true)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        if (granted) {
            enableWakeMode()
        } else {
            voiceError = "Microphone permission denied. Allow it in Settings > Apps > HoloAI > Permissions to talk hands-free."
        }
    }

    LaunchedEffect(messages, orbState, handsFree, speakNextReply) {
        if ((!handsFree && !speakNextReply) || orbState != HoloOrbState.IDLE || isSpeaking) return@LaunchedEffect
        val lastAssistant = messages.lastOrNull { it.role == MessageRole.ASSISTANT && !it.isStreaming }
        if (lastAssistant != null && lastAssistant.id != lastSpokenId && lastAssistant.content.isNotBlank()) {
            lastSpokenId = lastAssistant.id
            speakReply(lastAssistant.content)
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content) {
        val targetIndex = messages.lastIndex
        if (targetIndex >= 0) {
            try {
                listState.animateScrollToItem(targetIndex)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Scroll target raced with a new message; the next update re-scrolls.
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040712), Color(0xFF09112A), Color(0xFF040712))
                )
            )
    ) {
        // 3D Hologram Hero Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(215.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0x551A2A5E), Color(0x99060B1A))
                    )
                )
                .border(1.dp, HoloColors.BorderGlow, RoundedCornerShape(20.dp))
        ) {
            HoloOrbView(
                orbState = orbState,
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "HOLO.AI // CORE",
                        color = HoloColors.HoloCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "$providerLabel • ${orbState.name}",
                        color = HoloColors.TextMuted,
                        fontSize = 11.sp
                    )
                }

                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear Chat",
                        tint = HoloColors.TextMuted
                    )
                }
            }

            if (!hasApiKey) {
                AssistChip(
                    onClick = onOpenSettings,
                    label = { Text("Add API Key in Settings", fontSize = 11.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color(0xAA2D1B4E),
                        labelColor = HoloColors.HoloCyan
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                )
            }
        }

        // Streaming Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                HoloMessageBubble(msg)
            }
        }

        // Quick Action Prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val quickPrompts = listOf(
                "Read my screen",
                "Open YouTube",
                "Order a pizza",
                "Play the game on my screen",
                "Analyze my gameplay and play like me",
                "Predict the phone moves in my video",
                "Search the web for AI news",
                "Browse wikipedia.org",
                "Explain quantum computing"
            )
            quickPrompts.forEach { prompt ->
                AssistChip(
                    onClick = {
                        // Send any attachments the user already picked (e.g. a gameplay
                        // video) together with the tapped prompt.
                        onSend(prompt, pendingAttachments)
                        pendingAttachments = emptyList()
                        attachError = null
                    },
                    label = { Text(prompt, fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = HoloColors.GlassCard,
                        labelColor = HoloColors.TextPrimary
                    )
                )
            }
        }

        // Pending attachments preview + errors + voice status
        if (pendingAttachments.isNotEmpty() || readingAttachments || attachError != null || handsFree || wakeMode || voiceError != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            ) {
                if (handsFree || wakeMode) {
                    Text(
                        text = when {
                            isSpeaking -> "Holo is speaking…"
                            wakeAwaitingCommand && isListening -> "Listening… speak now (tap the mic to stop)"
                            wakeMode && isListening -> "Listening for \"Jarvis wake up\"…"
                            wakeMode -> "Wake word on — say \"Jarvis wake up\" (tap the mic to stop)"
                            isListening -> "Listening… speak now (tap the mic to stop)"
                            else -> "Hands-free on — tap the mic to stop"
                        },
                        color = HoloColors.HoloCyan,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                voiceError?.let { err ->
                    Text(
                        text = err,
                        color = HoloColors.HoloWarn,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (readingAttachments) {
                    Text(
                        text = "Reading attachment…",
                        color = HoloColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
                if (pendingAttachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pendingAttachments.forEach { att ->
                            PendingAttachmentChip(
                                att = att,
                                onRemove = {
                                    pendingAttachments = pendingAttachments.filter { it.id != att.id }
                                }
                            )
                        }
                    }
                }
                attachError?.let { err ->
                    Text(
                        text = err,
                        color = HoloColors.HoloWarn,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // Command Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                IconButton(
                    onClick = { showAttachMenu = true },
                    enabled = orbState == HoloOrbState.IDLE && !readingAttachments,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Attach file, image or video",
                        tint = HoloColors.HoloCyan
                    )
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Image") },
                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            imageLauncher.launch("image/*")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Video") },
                        leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            videoLauncher.launch("video/*")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("File (all types)") },
                        leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            fileLauncher.launch("*/*")
                        }
                    )
                }
            }

            IconButton(
                onClick = {
                    if (wakeMode || handsFree || isSpeaking) {
                        wakeMode = false
                        wakeAwaitingCommand = false
                        handsFree = false
                        speakNextReply = false
                        voiceController.stopListening()
                        voiceController.stopSpeaking()
                        isListening = false
                        isSpeaking = false
                    } else if (micGranted) {
                        enableWakeMode()
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (wakeMode || handsFree || isSpeaking) HoloColors.HoloWarn else HoloColors.GlassCard)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = if (wakeMode || handsFree || isSpeaking) "Stop wake-word listening" else "Start wake-word listening: say Jarvis wake up",
                    tint = if (wakeMode || handsFree || isSpeaking) Color(0xFF040712) else HoloColors.HoloCyan
                )
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask anything or command your phone...", color = HoloColors.TextMuted) },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HoloColors.HoloCyan,
                    unfocusedBorderColor = HoloColors.BorderGlow,
                    focusedContainerColor = HoloColors.GlassSurface,
                    unfocusedContainerColor = HoloColors.GlassSurface,
                    focusedTextColor = HoloColors.TextPrimary,
                    unfocusedTextColor = HoloColors.TextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { submitCurrent() }
                )
            )

            IconButton(
                onClick = { submitCurrent() },
                enabled = orbState == HoloOrbState.IDLE && (input.isNotBlank() || pendingAttachments.isNotEmpty()),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(HoloColors.HoloCyan, HoloColors.HoloViolet))
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = Color(0xFF040712)
                )
            }
        }
    }
}

private fun cleanForSpeech(raw: String): String {
    var text = raw
    text = text.replace(Regex("```[\\s\\S]*?```"), " code omitted, ")
    text = text.replace(Regex("\\[\\[TOOL:[^]]*]]"), " ")
    text = text.replace(Regex("!\\[[^]]*]\\([^)]*\\)"), " ")
    text = text.replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1")
    text = text.replace(Regex("https?://\\S+"), " link ")
    text = text.replace(Regex("[#>*_`~|]"), " ")
    text = text.replace(Regex("\\s+"), " ").trim()
    return text.take(1000)
}

private fun attachmentIcon(kind: AttachmentKind): ImageVector = when (kind) {
    AttachmentKind.IMAGE -> Icons.Default.Image
    AttachmentKind.VIDEO -> Icons.Default.Videocam
    AttachmentKind.AUDIO -> Icons.Default.MusicNote
    AttachmentKind.TEXT -> Icons.Default.Description
    AttachmentKind.DOCUMENT -> Icons.Default.InsertDriveFile
    AttachmentKind.OTHER -> Icons.Default.AttachFile
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun PendingAttachmentChip(att: ChatAttachment, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(HoloColors.GlassCard)
            .border(1.dp, HoloColors.BorderGlow, RoundedCornerShape(12.dp))
            .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = attachmentIcon(att.kind),
            contentDescription = null,
            tint = HoloColors.HoloCyan,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = att.name,
            color = HoloColors.TextPrimary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = formatSize(att.sizeBytes),
            color = HoloColors.TextMuted,
            fontSize = 11.sp
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove ${att.name}",
                tint = HoloColors.TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SentAttachment(att: ChatAttachment) {
    if (att.kind == AttachmentKind.IMAGE && att.base64Data != null) {
        AttachmentImage(att)
        Spacer(modifier = Modifier.height(4.dp))
    } else {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x33000000))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = attachmentIcon(att.kind),
                contentDescription = null,
                tint = HoloColors.HoloCyan,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${att.name} • ${formatSize(att.sizeBytes)}",
                color = HoloColors.TextPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun AttachmentImage(att: ChatAttachment) {
    var bitmap by remember(att.id, att.base64Data) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(att.id, att.base64Data) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                val data = att.base64Data ?: return@withContext null
                val bytes = Base64.decode(data, Base64.NO_WRAP)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) {
                        sample *= 2
                    }
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    bitmap?.let { bmp ->
        Image(
            bitmap = bmp,
            contentDescription = att.name,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun HoloMessageBubble(msg: ChatMessage) {
    val isUser = msg.role == MessageRole.USER
    val isTool = msg.role == MessageRole.TOOL

    val bg = when {
        isUser -> Brush.linearGradient(listOf(Color(0xCC3B2878), Color(0xCC1E3A5F)))
        isTool -> Brush.linearGradient(listOf(Color(0xAA0A2A24), Color(0xAA081B1E)))
        else -> Brush.linearGradient(listOf(Color(0xCC111936), Color(0xCC0C1228)))
    }
    val border = when {
        isUser -> Color(0x66A855F7)
        isTool -> Color(0x5510B981)
        else -> HoloColors.BorderGlow
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.84f else 0.95f)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (!isUser && msg.providerLabel.isNotEmpty()) {
                Text(
                    text = if (msg.isStreaming) "${msg.providerLabel} • streaming" else msg.providerLabel,
                    color = if (isTool) HoloColors.HoloEmerald else HoloColors.HoloCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            msg.attachments.forEach { att ->
                SentAttachment(att)
            }
            if (msg.content.isNotBlank()) {
                Text(
                    text = msg.content,
                    color = HoloColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp
                )
            }
        }
    }
}
