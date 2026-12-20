package com.holoai.assistant.ai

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
                IllegalStateException("No Base URL set for ${config.provider.displayName}. Enter it in Settings > Custom Base URL (e.g. https://host/v1).")
            )
        }

        try {
            val request = when (config.provider) {
                AiProvider.GEMINI -> buildGeminiRequest(config, apiKey, history)
                AiProvider.CLAUDE -> buildClaudeRequest(config, apiKey, history)
                else -> buildOpenAiRequest(config, apiKey, history)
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

                val fullText = StringBuilder()
                val nonSse = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val raw = line ?: continue
                        if (!raw.startsWith("data:")) {
                            if (nonSse.length < 200_000) nonSse.append(raw).append('\n')
                            continue
                        }
                        val payload = raw.removePrefix("data:").trim()
                        if (payload.isEmpty() || payload == "[DONE]") continue

                        val delta = parseSseDelta(config.provider, payload)
                        if (delta.isNotEmpty()) {
                            fullText.append(delta)
                            onDelta(delta)
                        }
                    }
                }
                if (fullText.isEmpty() && nonSse.isNotBlank()) {
                    // Some providers ignore stream=true and return one plain JSON body (or a JSON error).
                    val fallback = parseNonStreamBody(nonSse.toString().trim())
                    if (fallback.first.isNotEmpty()) {
                        fullText.append(fallback.first)
                        onDelta(fallback.first)
                    } else if (fallback.second.isNotEmpty()) {
                        return@withContext Result.failure(IllegalStateException(fallback.second))
                    }
                }
                Result.success(fullText.toString())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildGeminiRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<ChatMessage>
    ): Request {
        val contents = JSONArray()
        for (msg in history) {
            if (msg.content.isBlank()) continue
            val role = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
            val text = if (msg.role == MessageRole.TOOL) "[Tool Observation]\n${msg.content}" else msg.content
            contents.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                }
            )
        }

        val bodyJson = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", config.systemPrompt)))
            )
            put("contents", contents)
            put("generationConfig", JSONObject().put("temperature", 0.5))
        }

        val url = "${config.activeBaseUrl()}/v1beta/models/${config.activeModel()}:streamGenerateContent?alt=sse&key=$apiKey"
        return Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
    }

    private fun buildClaudeRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<ChatMessage>
    ): Request {
        val messages = JSONArray()
        for (msg in history) {
            if (msg.content.isBlank()) continue
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val text = if (msg.role == MessageRole.TOOL) "[Tool Observation]\n${msg.content}" else msg.content
            messages.put(JSONObject().put("role", role).put("content", text))
        }

        val bodyJson = JSONObject().apply {
            put("model", config.activeModel())
            put("max_tokens", 2048)
            put("stream", true)
            put("system", config.systemPrompt)
            put("messages", messages)
        }

        return Request.Builder()
            .url("${config.activeBaseUrl()}/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
    }

    private fun buildOpenAiRequest(
        config: SettingsConfig,
        apiKey: String,
        history: List<ChatMessage>
    ): Request {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
        for (msg in history) {
            if (msg.content.isBlank()) continue
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val text = if (msg.role == MessageRole.TOOL) "[Tool Observation]\n${msg.content}" else msg.content
            messages.put(JSONObject().put("role", role).put("content", text))
        }

        val bodyJson = JSONObject().apply {
            put("model", config.activeModel())
            put("stream", true)
            put("messages", messages)
        }

        val builder = Request.Builder()
            .url("${config.activeBaseUrl()}/chat/completions")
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

    private fun parseSseDelta(provider: AiProvider, payload: String): String {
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
                        sb.append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
                    }
                    sb.toString()
                }
                AiProvider.CLAUDE -> {
                    if (json.optString("type") == "content_block_delta") {
                        json.optJSONObject("delta")?.optString("text", "").orEmpty()
                    } else {
                        ""
                    }
                }
                else -> {
                    val choices = json.optJSONArray("choices") ?: return ""
                    val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ""
                    // Many providers send "content": null on role/finish chunks; org.json would turn that into "null".
                    if (delta.isNull("content")) "" else delta.optString("content", "")
                }
            }
        } catch (_: Exception) {
            ""
        }
    }

    /** Returns (text, errorMessage) from a non-streamed OpenAI-style JSON body. */
    private fun parseNonStreamBody(body: String): Pair<String, String> {
        return try {
            val json = JSONObject(body)
            val err = json.opt("error")
            if (err != null && err != JSONObject.NULL) {
                val msg = (err as? JSONObject)?.optString("message").orEmpty().ifEmpty { err.toString() }
                return "" to msg.take(500)
            }
            val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val text = if (message == null || message.isNull("content")) "" else message.optString("content", "")
            text to ""
        } catch (_: Exception) {
            "" to ""
        }
    }
}
