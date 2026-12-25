package io.github.nku100.webui.ui.screen.logs

import kotlin.test.Test
import kotlin.test.assertEquals

class LogFormattingTest {
    @Test
    fun logBodyShowsOnlyTheMessageInsteadOfRepeatingTheRawTimestamp() {
        val line = parseLogLine("2026-09-28 12:34:56.789  1234  5678 I SampleHook: module initialized")

        assertEquals("module initialized", line.displayText())
    }

    @Test
    fun logTitleUsesTheTagAndFallsBackToTheSeverityLevel() {
        val tagged = parseLogLine("W/SampleHook(1234): warning")
        val untagged = parseLogLine("plain message")

        assertEquals("SampleHook", tagged.displayTitle())
        assertEquals("Unknown", untagged.displayTitle())
    }

    @Test
    fun dialogDetailKeepsTheCompleteRawLine() {
        val raw = "2026-09-28 12:34:56.789  1234  5678 I SampleHook: initialized"
        val line = parseLogLine(raw)

        assertEquals(raw, line.detailText())
    }
}
