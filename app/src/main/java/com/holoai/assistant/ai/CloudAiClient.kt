package com.holoai.assistant.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

internal data class PreparedMessage(
    val role: String,
    val text: String,
    val attachments: List<ChatAttachment> = emptyList()
)

class CloudAiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        config: SettingsConfig,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = config.activeApiKey()
        if (apiKey.isEmpty() && config.provider.requiresKey) {
            return@withContext Result.failure(
                IllegalStateException("No API key set for ${config.provider.displayName}. Open Settings to add your key.")
            )
        }

        if (config.activeBaseUrl().isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "No Base URL set for ${config.provider.displayName}. Enter it in Settings > Base URL (e.g. https://host/v1)."
                )
            )
        }

        val cleanHistory = buildHistory(history)
        if (cleanHistory.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No user message to send.")
            )
        }

        try {
            val request = when (config.provider) {
                AiProvider.GEMINI -> buildGeminiRequest(config, apiKey, cleanHistory)
                AiProvider.CLAUDE -> buildClaudeRequest(config, apiKey, cleanHistory)
                else -> buildOpenAiRequest(config, apiKey, cleanHistory)
            }

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty().take(500)
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: $errBody")
                    )
                }

                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("Empty response body")
                )

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/json")) {
                    val rawJson = body.string()
                    val (singleText, errMsg) = parseNonStreamBody(config.provider, rawJson)
                    if (singleText.isNotEmpty()) {
                        onDelta(singleText)
                        return@withContext Result.success(singleText)
                    }
                    if (errMsg.isNotEmpty()) {
                        return@withContext Result.failure(IllegalStateException(errMsg))
                    }
                    return@withContext Result.failure(
                        IllegalStateException("Unexpected JSON response: ${rawJson.take(300)}")
                    )
                }

                val fullText = StringBuilder()
                val nonSse = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val raw = line ?: continue
                        if (raw.startsWith("data:")) {
                            val payload = raw.removePrefix("data:").trim()
                            if (payload.isEmpty() || payload == "[DONE]") continue

                            val delta = parseSseDelta(config.provider, payload)
                            if (delta.isNotEmpty()) {
                                fullText.append(delta)
                                onDelta(delta)
                            }
                        } else if (raw.isNotBlank() && !raw.startsWith("event:") && !raw.startsWith(":")) {
                            if (nonSse.length < 200_000) nonSse.append(raw).append('\n')
                        }
                    }
                }

                if (fullText.isEmpty() && nonSse.isNotBlank()) {
                    val (fallbackText, errMsg) = parseNonStreamBody(config.provider, nonSse.toString().trim())
                    if (fallbackText.isNotEmpty()) {
                        fullText.append(fallbackText)
                        onDelta(fallbackText)
                    } else if (errMsg.isNotEmpty()) {
                        return@withContext Result.failure(IllegalStateException(errMsg))
                    }
                }
                Result.success(fullText.toString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAvailableModels(config: SettingsConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        val apiKey = config.activeApiKey()
        if (apiKey.isEmpty() && config.provider.requiresKey) {
            return@withContext Result.failure(
                IllegalStateException("Enter an API key for ${config.provider.displayName} first.")
            )
        }
        if (config.activeBaseUrl().isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Enter a Base URL for ${config.provider.displayName} first.")
            )
        }

        try {
            val request = when (config.provider) {
                AiProvider.GEMINI -> {
                    val url = "${normalizeGeminiBaseUrl(config.activeBaseUrl())}/v1beta/models?key=$apiKey"
                    Request.Builder().url(url).get().build()
                }
                AiProvider.CLAUDE -> {
                    val url = "${normalizeClaudeBaseUrl(config.activeBaseUrl())}/v1/models"
                    Request.Builder()
                        .url(url)
                        .header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01")
                        .get()
                        .build()
                }
                else -> {
                    val url = normalizeOpenAiModelsUrl(config.activeBaseUrl())
                    val builder = Request.Builder().url(url).get()
                    if (apiKey.isNotEmpty()) {
                        builder.header("Authorization", "Bearer $apiKey")
                    }
                    builder.build()
                }
            }

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: ${raw.take(400)}")
                    )
                }
                val models = parseModelsList(config.provider, raw)
                if (models.isEmpty()) {
                    Result.failure(IllegalStateException("No compatible models returned by ${config.provider.displayName}."))
                } else {
                    Result.success(models)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testConnection(config: SettingsConfig): Result<String> {
        val testHistory = listOf(
            ChatMessage(
                id = "test",
                role = MessageRole.USER,
                content = "Reply with OK only."
            )
        )
        val probeConfig = config.copy(systemPrompt = "You are a connectivity test. Reply with OK.")
        val result = streamChat(probeConfig, testHistory) {}
        return result.map { reply ->
            "Connected to ${config.provider.displayName} (${config.activeModel()}): ${reply.trim().take(80)}"
        }
    }

    private fun buildGeminiRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<PreparedMessage>
    ): Request {
        val contents = JSONArray()
        for (msg in history) {
            val geminiRole = if (msg.role == "assistant") "model" else "user"
            val parts = JSONArray()
            if (msg.text.isNotBlank()) {
                parts.put(JSONObject().put("text", msg.text))
            }
            for (att in msg.attachments) {
                when {
                    att.textContent != null ->
                        parts.put(JSONObject().put("text", textAttachmentText(att)))
                    att.base64Data != null ->
                        parts.put(
                            JSONObject().put(
                                "inline_data",
                                JSONObject()
                                    .put("mime_type", att.mimeType)
                                    .put("data", att.base64Data)
                            )
                        )
                    else ->
                        parts.put(JSONObject().put("text", unsupportedNote(att)))
                }
            }
            if (parts.length() == 0) {
                parts.put(JSONObject().put("text", ""))
            }
            contents.put(
                JSONObject().apply {
                    put("role", geminiRole)
                    put("parts", parts)
                }
            )
        }

        val bodyJson = JSONObject().apply {
            if (config.systemPrompt.isNotBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", config.systemPrompt)))
                )
            }
            put("contents", contents)
            put("generationConfig", JSONObject().put("temperature", 0.5))
        }

        val base = normalizeGeminiBaseUrl(config.activeBaseUrl())
        val model = normalizeGeminiModel(config.activeModel())
        val url = "$base/v1beta/models/$model:streamGenerateContent?alt=sse&key=$apiKey"
        return Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
    }

    private fun buildClaudeRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<PreparedMessage>
    ): Request {
        val messages = JSONArray()
        for (msg in history) {
            if (msg.attachments.isEmpty()) {
                messages.put(JSONObject().put("role", msg.role).put("content", msg.text))
            } else {
                val content = JSONArray()
                if (msg.text.isNotBlank()) {
                    content.put(JSONObject().put("type", "text").put("text", msg.text))
                }
                for (att in msg.attachments) {
                    when {
                        att.textContent != null ->
                            content.put(JSONObject().put("type", "text").put("text", textAttachmentText(att)))
                        att.kind == AttachmentKind.IMAGE && att.base64Data != null &&
                            att.mimeType.lowercase() in CLAUDE_IMAGE_MIMES ->
                            content.put(
                                JSONObject()
                                    .put("type", "image")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", att.mimeType.lowercase())
                                            .put("data", att.base64Data)
                                    )
                            )
                        att.mimeType.lowercase() == "application/pdf" && att.base64Data != null ->
                            content.put(
                                JSONObject()
                                    .put("type", "document")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", "application/pdf")
                                            .put("data", att.base64Data)
                                    )
                            )
                        else ->
                            content.put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", unsupportedNote(att, "Claude cannot receive this file type directly"))
                            )
                    }
                }
                messages.put(JSONObject().put("role", msg.role).put("content", content))
            }
        }

        val bodyJson = JSONObject().apply {
            put("model", config.activeModel())
            put("max_tokens", 2048)
            put("stream", true)
            if (config.systemPrompt.isNotBlank()) {
                put("system", config.systemPrompt)
            }
            put("messages", messages)
        }

        val base = normalizeClaudeBaseUrl(config.activeBaseUrl())
        return Request.Builder()
            .url("$base/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
    }

    private fun buildOpenAiRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<PreparedMessage>
    ): Request {
        val messages = JSONArray()
        if (config.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
        }
        for (msg in history) {
            if (msg.attachments.isEmpty()) {
                messages.put(JSONObject().put("role", msg.role).put("content", msg.text))
            } else {
                val content = JSONArray()
                if (msg.text.isNotBlank()) {
                    content.put(JSONObject().put("type", "text").put("text", msg.text))
                }
                for (att in msg.attachments) {
                    val dataUri = "data:${att.mimeType};base64,${att.base64Data.orEmpty()}"
                    val audioFmt = openAiAudioFormat(att)
                    when {
                        att.textContent != null ->
                            content.put(JSONObject().put("type", "text").put("text", textAttachmentText(att)))
                        att.base64Data == null ->
                            content.put(JSONObject().put("type", "text").put("text", unsupportedNote(att)))
                        att.kind == AttachmentKind.IMAGE ->
                            content.put(
                                JSONObject()
                                    .put("type", "image_url")
                                    .put("image_url", JSONObject().put("url", dataUri))
                            )
                        att.kind == AttachmentKind.AUDIO && audioFmt != null ->
                            content.put(
                                JSONObject()
                                    .put("type", "input_audio")
                                    .put(
                                        "input_audio",
                                        JSONObject()
                                            .put("data", att.base64Data)
                                            .put("format", audioFmt)
                                    )
                            )
                        att.kind == AttachmentKind.VIDEO ->
                            // Video itself is not sent to OpenAI-compatible providers;
                            // sampled frame images attached with the message carry its content.
                            content.put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", unsupportedNote(att, "this provider cannot receive video directly; sampled frames are attached with this message"))
                            )
                        else ->
                            // PDFs and other binary files: OpenAI-compatible
                            // "file" part (used by OpenAI / OpenRouter for documents).
                            content.put(
                                JSONObject()
                                    .put("type", "file")
                                    .put(
                                        "file",
                                        JSONObject()
                                            .put("filename", att.name)
                                            .put("file_data", dataUri)
                                    )
                            )
                    }
                }
                messages.put(JSONObject().put("role", msg.role).put("content", content))
            }
        }

        val bodyJson = JSONObject().apply {
            put("model", config.activeModel())
            put("stream", true)
            put("messages", messages)
        }

        val builder = Request.Builder()
            .url(normalizeOpenAiChatUrl(config.activeBaseUrl()))
            .post(bodyJson.toString().toRequestBody(jsonMediaType))

        if (apiKey.isNotEmpty()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        if (config.provider == AiProvider.OPENROUTER || config.provider == AiProvider.OPENROUTER_FREE) {
            builder.header("HTTP-Referer", "https://holoai.local")
            builder.header("X-Title", "HoloAI Android")
        }
        return builder.build()
    }

    companion object {
        internal val CLAUDE_IMAGE_MIMES = setOf("image/png", "image/jpeg", "image/gif", "image/webp")

        internal fun textAttachmentText(att: ChatAttachment): String =
            "[Attached file: ${att.name} (${att.mimeType})]\n${att.textContent.orEmpty()}"

        internal fun unsupportedNote(
            att: ChatAttachment,
            reason: String = "this file type could not be sent to the model"
        ): String =
            "[Attached file '${att.name}' (${att.mimeType}) was not sent: $reason. Its contents are unavailable.]"

        internal fun openAiAudioFormat(att: ChatAttachment): String? {
            val ext = att.name.substringAfterLast('.', "").lowercase()
            if (ext == "mp3" || ext == "wav") return ext
            return when (att.mimeType.lowercase()) {
                "audio/mpeg", "audio/mp3" -> "mp3"
                "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
                else -> null
            }
        }

        internal fun buildHistory(history: List<ChatMessage>): List<PreparedMessage> {
            val filtered = history
                .filter { msg ->
                    !msg.isSystemNotice && !msg.isError &&
                        (msg.content.isNotBlank() || msg.attachments.isNotEmpty())
                }
                .map { msg ->
                    val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
                    val text = if (msg.role == MessageRole.TOOL) "[Tool Observation]\n${msg.content}" else msg.content
                    PreparedMessage(role = role, text = text, attachments = msg.attachments)
                }
                .dropWhile { it.role != "user" }

            if (filtered.isEmpty()) return emptyList()

            val merged = mutableListOf<PreparedMessage>()
            for (next in filtered) {
                if (merged.isNotEmpty() && merged.last().role == next.role) {
                    val prev = merged.removeAt(merged.lastIndex)
                    val joined = listOf(prev.text, next.text)
                        .filter { it.isNotBlank() }
                        .joinToString("\n\n")
                    merged.add(
                        PreparedMessage(
                            role = next.role,
                            text = joined,
                            attachments = prev.attachments + next.attachments
                        )
                    )
                } else {
                    merged.add(next)
                }
            }
            return merged
        }

        internal fun sanitizeHistory(history: List<ChatMessage>): List<Pair<String, String>> =
            buildHistory(history).map { it.role to it.text }

        internal fun normalizeGeminiBaseUrl(raw: String): String {
            return raw.trim()
                .trimEnd('/')
                .removeSuffix("/v1beta")
                .removeSuffix("/v1")
                .trimEnd('/')
        }

        internal fun normalizeGeminiModel(raw: String): String {
            return raw.trim().removePrefix("models/")
        }

        internal fun normalizeClaudeBaseUrl(raw: String): String {
            return raw.trim()
                .trimEnd('/')
                .removeSuffix("/v1")
                .trimEnd('/')
        }

        internal fun normalizeOpenAiChatUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            return if (trimmed.endsWith("/chat/completions")) trimmed else "$trimmed/chat/completions"
        }

        internal fun normalizeOpenAiModelsUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/').removeSuffix("/chat/completions").trimEnd('/')
            return if (trimmed.endsWith("/models")) trimmed else "$trimmed/models"
        }

        internal fun parseSseDelta(provider: AiProvider, payload: String): String {
            return try {
                val json = JSONObject(payload)
                when (provider) {
                    AiProvider.GEMINI -> {
                        val candidates = json.optJSONArray("candidates") ?: return ""
                        val parts = candidates.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts") ?: return ""
                        val sb = StringBuilder()
                        for (i in 0 until parts.length()) {
                            val part = parts.optJSONObject(i) ?: continue
                            if (!part.isNull("text")) {
                                sb.append(part.optString("text", ""))
                            }
                        }
                        sb.toString()
                    }
                    AiProvider.CLAUDE -> {
                        when (json.optString("type")) {
                            "content_block_delta" -> {
                                val delta = json.optJSONObject("delta") ?: return ""
                                if (delta.isNull("text")) "" else delta.optString("text", "")
                            }
                            "content_block_start" -> {
                                val block = json.optJSONObject("content_block") ?: return ""
                                if (block.isNull("text")) "" else block.optString("text", "")
                            }
                            else -> ""
                        }
                    }
                    else -> {
                        val choices = json.optJSONArray("choices") ?: return ""
                        val choice = choices.optJSONObject(0) ?: return ""
                        val delta = choice.optJSONObject("delta")
                        if (delta != null && !delta.isNull("content")) {
                            delta.optString("content", "")
                        } else {
                            val msg = choice.optJSONObject("message")
                            if (msg != null && !msg.isNull("content")) msg.optString("content", "") else ""
                        }
                    }
                }
            } catch (_: Exception) {
                ""
            }
        }

        /** Returns (text, errorMessage) from a non-streamed JSON body. */
        internal fun parseNonStreamBody(provider: AiProvider, body: String): Pair<String, String> {
            return try {
                val json = JSONObject(body)
                val err = json.opt("error")
                if (err != null && err != JSONObject.NULL) {
                    val msg = (err as? JSONObject)?.optString("message").orEmpty().ifEmpty { err.toString() }
                    return "" to msg.take(500)
                }
                val text = when (provider) {
                    AiProvider.GEMINI -> parseSseDelta(AiProvider.GEMINI, body)
                    AiProvider.CLAUDE -> {
                        val content = json.optJSONArray("content")
                        if (content == null) {
                            ""
                        } else {
                            buildString {
                                for (i in 0 until content.length()) {
                                    val item = content.optJSONObject(i) ?: continue
                                    if (!item.isNull("text")) append(item.optString("text", ""))
                                }
                            }
                        }
                    }
                    else -> {
                        val msg = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                        if (msg == null || msg.isNull("content")) "" else msg.optString("content", "")
                    }
                }
                text to ""
            } catch (_: Exception) {
                "" to ""
            }
        }

        internal fun parseModelsList(provider: AiProvider, rawJson: String): List<String> {
            return try {
                val json = JSONObject(rawJson)
                when (provider) {
                    AiProvider.GEMINI -> {
                        val arr = json.optJSONArray("models") ?: return emptyList()
                        buildList {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val methods = obj.optJSONArray("supportedGenerationMethods")
                                val supportsGen = if (methods == null) {
                                    true
                                } else {
                                    (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                                }
                                if (supportsGen) {
                                    val name = obj.optString("name", "").removePrefix("models/")
                                    if (name.isNotBlank()) add(name)
                                }
                            }
                        }
                    }
                    else -> {
                        val arr = json.optJSONArray("data") ?: return emptyList()
                        buildList {
                            for (i in 0 until arr.length()) {
                                val id = arr.optJSONObject(i)?.optString("id", "").orEmpty()
                                if (id.isNotBlank()) add(id)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
