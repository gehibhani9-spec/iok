package com.holoai.assistant.ai

object ToolParser {
    // NOTE: every literal brace/bracket is escaped. Android's ICU regex engine
    // rejects a bare '}' outside a character class (desktop JVM tolerates it),
    // which made Regex() throw during object init -> ExceptionInInitializerError
    // on the first streamed token, crashing the app.
    private val toolRegex = runCatching {
        Regex("""\[\[TOOL:([a-zA-Z0-9_]+)\s*(\{.*?\})\]\]""", RegexOption.DOT_MATCHES_ALL)
    }.getOrNull()

    fun extractTools(text: String): List<ToolCall> {
        val regex = toolRegex ?: return emptyList()
        return try {
            regex.findAll(text).map { match ->
                ToolCall(
                    name = match.groupValues[1].trim(),
                    argsJson = match.groupValues[2].trim()
                )
            }.toList()
        } catch (e: Throwable) {
            emptyList()
        }
    }

    fun stripTools(text: String): String {
        val regex = toolRegex ?: return text.trim()
        return try {
            regex.replace(text, "").trim()
        } catch (e: Throwable) {
            text.trim()
        }
    }
}
