package com.holoai.assistant

import com.holoai.assistant.ai.AiProvider
import com.holoai.assistant.ai.ChatMessage
import com.holoai.assistant.ai.CloudAiClient
import com.holoai.assistant.ai.MessageRole
import com.holoai.assistant.ai.SettingsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CloudAiClientTest {
    @Test
    fun sanitizeHistoryDropsGreetingErrorsAndLeadingAssistant() {
        val history = listOf(
            ChatMessage(id = "1", role = MessageRole.ASSISTANT, content = "Welcome", isSystemNotice = true),
            ChatMessage(id = "2", role = MessageRole.ASSISTANT, content = "Stale assistant"),
            ChatMessage(id = "3", role = MessageRole.USER, content = "Hi"),
            ChatMessage(id = "4", role = MessageRole.ASSISTANT, content = "Error: 400", isError = true),
            ChatMessage(id = "5", role = MessageRole.TOOL, content = "screen ok"),
            ChatMessage(id = "6", role = MessageRole.ASSISTANT, content = "Done")
        )

        val cleaned = CloudAiClient.sanitizeHistory(history)
        assertEquals(2, cleaned.size)
        assertEquals("user", cleaned[0].first)
        assertEquals("Hi\n\n[Tool Observation]\nscreen ok", cleaned[0].second)
        assertEquals("assistant", cleaned[1].first)
        assertEquals("Done", cleaned[1].second)
    }

    @Test
    fun normalizesProviderUrlsAndModels() {
        assertEquals(
            "https://generativelanguage.googleapis.com",
            CloudAiClient.normalizeGeminiBaseUrl("https://generativelanguage.googleapis.com/v1beta/")
        )
        assertEquals("gemini-2.5-flash", CloudAiClient.normalizeGeminiModel("models/gemini-2.5-flash"))
        assertEquals("https://api.anthropic.com", CloudAiClient.normalizeClaudeBaseUrl("https://api.anthropic.com/v1/"))
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            CloudAiClient.normalizeOpenAiChatUrl("https://api.openai.com/v1")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            CloudAiClient.normalizeOpenAiChatUrl("https://openrouter.ai/api/v1/chat/completions")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/models",
            CloudAiClient.normalizeOpenAiModelsUrl("https://api.groq.com/openai/v1/chat/completions")
        )
    }

    @Test
    fun parsesSseNullSafeNonStreamAndModelLists() {
        val geminiSse = """{"candidates":[{"content":{"parts":[{"text":"Hello"}]}}]}"""
        assertEquals("Hello", CloudAiClient.parseSseDelta(AiProvider.GEMINI, geminiSse))

        val claudeSse = """{"type":"content_block_delta","delta":{"type":"text_delta","text":"World"}}"""
        assertEquals("World", CloudAiClient.parseSseDelta(AiProvider.CLAUDE, claudeSse))

        val openAiNullDelta = """{"choices":[{"delta":{"role":"assistant","content":null}}]}"""
        assertEquals("", CloudAiClient.parseSseDelta(AiProvider.GROQ, openAiNullDelta))

        val openAiSse = """{"choices":[{"delta":{"content":"!"}}]}"""
        assertEquals("!", CloudAiClient.parseSseDelta(AiProvider.OPENROUTER_FREE, openAiSse))

        val errBody = """{"error":{"message":"Invalid model ID"}}"""
        val (txt, err) = CloudAiClient.parseNonStreamBody(AiProvider.GROQ, errBody)
        assertEquals("", txt)
        assertEquals("Invalid model ID", err)

        val geminiModelsJson = """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/embedding-001","supportedGenerationMethods":["embedContent"]}]}"""
        assertEquals(listOf("gemini-2.5-flash"), CloudAiClient.parseModelsList(AiProvider.GEMINI, geminiModelsJson))

        val openAiModelsJson = """{"data":[{"id":"llama-3.3-70b-versatile"},{"id":"llama-3.1-8b-instant"}]}"""
        assertEquals(
            listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant"),
            CloudAiClient.parseModelsList(AiProvider.GROQ, openAiModelsJson)
        )
    }

    @Test
    fun perProviderSettingsAndExtraKeysStayIsolated() {
        val cfg = SettingsConfig(
            provider = AiProvider.GROQ,
            geminiKey = "g-key",
            openRouterKey = "or-key",
            apiKeys = mapOf("GROQ" to "gsk-test"),
            modelsByProvider = mapOf(AiProvider.OPENROUTER_FREE to "qwen/qwen3-coder:free"),
            baseUrlsByProvider = mapOf(AiProvider.OLLAMA to "http://192.168.1.50:11434/v1")
        )
        assertEquals("gsk-test", cfg.activeApiKey())
        assertEquals("llama-3.3-70b-versatile", cfg.activeModel())
        assertEquals("qwen/qwen3-coder:free", cfg.modelFor(AiProvider.OPENROUTER_FREE))
        assertEquals("or-key", cfg.apiKeyFor(AiProvider.OPENROUTER_FREE))
        assertEquals("http://192.168.1.50:11434/v1", cfg.baseUrlFor(AiProvider.OLLAMA))
        assertFalse(AiProvider.OLLAMA.requiresKey)
    }
}
