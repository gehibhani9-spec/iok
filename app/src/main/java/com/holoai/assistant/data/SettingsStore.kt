package com.holoai.assistant.data

import android.content.Context
import com.holoai.assistant.ai.AiProvider
import com.holoai.assistant.ai.DEFAULT_AGENT_SYSTEM_PROMPT
import com.holoai.assistant.ai.SettingsConfig

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("holo_ai_settings", Context.MODE_PRIVATE)

    fun load(): SettingsConfig {
        val providerName = prefs.getString("provider", AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        val provider = runCatching { AiProvider.valueOf(providerName) }.getOrDefault(AiProvider.GEMINI)
        return SettingsConfig(
            provider = provider,
            geminiKey = prefs.getString("gemini_key", "").orEmpty(),
            claudeKey = prefs.getString("claude_key", "").orEmpty(),
            openAiKey = prefs.getString("openai_key", "").orEmpty(),
            openRouterKey = prefs.getString("openrouter_key", "").orEmpty(),
            modelOverride = prefs.getString("model_override", "").orEmpty(),
            customBaseUrl = prefs.getString("custom_base_url", "").orEmpty(),
            systemPrompt = prefs.getString("system_prompt", DEFAULT_AGENT_SYSTEM_PROMPT)
                ?: DEFAULT_AGENT_SYSTEM_PROMPT
        )
    }

    fun save(config: SettingsConfig) {
        prefs.edit()
            .putString("provider", config.provider.name)
            .putString("gemini_key", config.geminiKey)
            .putString("claude_key", config.claudeKey)
            .putString("openai_key", config.openAiKey)
            .putString("openrouter_key", config.openRouterKey)
            .putString("model_override", config.modelOverride)
            .putString("custom_base_url", config.customBaseUrl)
            .putString("system_prompt", config.systemPrompt)
            .apply()
    }
}
