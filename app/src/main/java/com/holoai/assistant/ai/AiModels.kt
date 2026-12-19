package com.holoai.assistant.ai

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com"
    ),
    CLAUDE(
        displayName = "Anthropic Claude",
        defaultModel = "claude-sonnet-4-20250514",
        defaultBaseUrl = "https://api.anthropic.com"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "anthropic/claude-sonnet-4",
        defaultBaseUrl = "https://openrouter.ai/api/v1"
    )
}

enum class HoloOrbState {
    IDLE,
    THINKING,
    STREAMING,
    EXECUTING
}

enum class MessageRole {
    USER,
    ASSISTANT,
    TOOL
}

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val providerLabel: String = "",
    val isStreaming: Boolean = false
)

data class ToolCall(
    val name: String,
    val argsJson: String
)

data class SettingsConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiKey: String = "",
    val claudeKey: String = "",
    val openAiKey: String = "",
    val openRouterKey: String = "",
    val modelOverride: String = "",
    val customBaseUrl: String = "",
    val systemPrompt: String = DEFAULT_AGENT_SYSTEM_PROMPT
) {
    fun activeApiKey(): String = when (provider) {
        AiProvider.GEMINI -> geminiKey
        AiProvider.CLAUDE -> claudeKey
        AiProvider.OPENAI -> openAiKey
        AiProvider.OPENROUTER -> openRouterKey
    }.trim()

    fun activeModel(): String = modelOverride.trim().ifEmpty { provider.defaultModel }

    fun activeBaseUrl(): String = customBaseUrl.trim().ifEmpty { provider.defaultBaseUrl }.trimEnd('/')
}

const val DEFAULT_AGENT_SYSTEM_PROMPT = """You are HoloAI, an advanced Android phone assistant and built-in browser agent.
Answer clearly, accurately, and thoroughly. When the user asks you to control the phone or browse the web, emit tool calls using this exact syntax (one per action, followed by nothing else until you get the observation):
[[TOOL:read_screen{}]]
[[TOOL:tap{"x":540,"y":900}]]
[[TOOL:tap_text{"target":"Settings"}]]
[[TOOL:swipe{"direction":"down"}]]
[[TOOL:type_text{"text":"hello"}]]
[[TOOL:global_action{"action":"back"}]]
[[TOOL:open_app{"app":"youtube"}]]
[[TOOL:browser_open{"url":"https://example.com"}]]
[[TOOL:browser_search{"query":"latest tech news"}]]
[[TOOL:browser_read{}]]
[[TOOL:browser_eval_js{"script":"document.title"}]]

Allowed global_action values: back, home, recents, notifications, quick_settings.
Allowed swipe directions: up, down, left, right.
For normal questions, knowledge, coding, or conversation, just answer directly without emitting tools."""
