package io.github.nku100.webui.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class FileTailTest {
    @Test
    fun returnsLastLinesWithoutTrailingEmptyLine() {
        assertEquals("b\nc", tailLinesText("a\nb\nc\n", 2))
        assertEquals("b\nc", tailLinesText("a\nb\nc", 2))
        assertEquals("a\nb\nc", tailLinesText("a\nb\nc", 10))
    }

    @Test
    fun handlesEmptyAndInvalidLimits() {
        assertEquals("", tailLinesText("", 10))
        assertEquals("", tailLinesText("\n", 10))
        assertEquals("", tailLinesText("a\nb", 0))
    }

    @Test
    fun keepsAtMostRequestedNumberOfLines() {
        val content = (1..1005).joinToString("\n") { "line $it" }
        val tail = tailLinesText(content, 1000)
        val lines = tail.lines()

        assertEquals(1000, lines.size)
        assertEquals("line 6", lines.first())
        assertEquals("line 1005", lines.last())
    }
}
