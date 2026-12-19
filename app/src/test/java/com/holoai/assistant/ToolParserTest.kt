package com.holoai.assistant

import com.holoai.assistant.ai.ToolParser
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolParserTest {
    @Test
    fun extractsMultipleToolsAndStripsMarkers() {
        val raw = """
            Opening Wikipedia for you.
            [[TOOL:browser_open{"url":"https://wikipedia.org"}]]
            [[TOOL:read_screen{}]]
        """.trimIndent()

        val tools = ToolParser.extractTools(raw)
        assertEquals(2, tools.size)
        assertEquals("browser_open", tools[0].name)
        assertEquals("""{"url":"https://wikipedia.org"}""", tools[0].argsJson)
        assertEquals("read_screen", tools[1].name)
        assertEquals("{}", tools[1].argsJson)

        val cleaned = ToolParser.stripTools(raw)
        assertEquals("Opening Wikipedia for you.", cleaned)
    }
}
