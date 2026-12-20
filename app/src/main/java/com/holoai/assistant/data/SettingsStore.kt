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

        val models = buildMap {
            AiProvider.entries.forEach { p ->
                val v = prefs.getString("model_${p.name}", "").orEmpty()
                if (v.isNotBlank()) put(p, v)
            }
        }
        val baseUrls = buildMap {
            AiProvider.entries.forEach { p ->
                val v = prefs.getString("base_url_${p.name}", "").orEmpty()
                if (v.isNotBlank()) put(p, v)
            }
        }
        val extraKeys = AiProvider.entries
            .filter { it.usesExtraKey }
            .associate { it.name to prefs.getString("key_${it.name}", "").orEmpty() }

        return SettingsConfig(
            provider = provider,
            geminiKey = prefs.getString("gemini_key", "").orEmpty(),
            claudeKey = prefs.getString("claude_key", "").orEmpty(),
            openAiKey = prefs.getString("openai_key", "").orEmpty(),
            openRouterKey = prefs.getString("openrouter_key", "").orEmpty(),
            modelsByProvider = models,
            baseUrlsByProvider = baseUrls,
            systemPrompt = prefs.getString("system_prompt", DEFAULT_AGENT_SYSTEM_PROMPT)
                ?: DEFAULT_AGENT_SYSTEM_PROMPT,
            apiKeys = extraKeys
        )
    }

    fun save(config: SettingsConfig) {
        val editor = prefs.edit()
            .putString("provider", config.provider.name)
            .putString("gemini_key", config.geminiKey.trim())
            .putString("claude_key", config.claudeKey.trim())
            .putString("openai_key", config.openAiKey.trim())
            .putString("openrouter_key", config.openRouterKey.trim())
            .putString("system_prompt", config.systemPrompt)

        AiProvider.entries.forEach { p ->
            editor.putString("model_${p.name}", config.modelsByProvider[p].orEmpty().trim())
            editor.putString("base_url_${p.name}", config.baseUrlsByProvider[p].orEmpty().trim())
            if (p.usesExtraKey) {
                editor.putString("key_${p.name}", config.apiKeys[p.name].orEmpty().trim())
            }
        }
        editor.apply()
    }
}
