package com.holoai.assistant.ai

object ToolParser {
    private val TOOL_REGEX = Regex("""\[\[TOOL:([a-zA-Z0-9_]+)\s*(\{.*?})]\]""", RegexOption.DOT_MATCHES_ALL)

    fun extractTools(text: String): List<ToolCall> {
        return TOOL_REGEX.findAll(text).map { match ->
            ToolCall(
                name = match.groupValues[1].trim(),
                argsJson = match.groupValues[2].trim()
            )
        }.toList()
    }

    fun stripTools(text: String): String {
        return TOOL_REGEX.replace(text, "").trim()
    }
}
