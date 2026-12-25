package io.github.nku100.webui.ui.screen.logs

import io.github.nku100.webui.data.LogLevel
import io.github.nku100.webui.data.LogLine

typealias LogLine = io.github.nku100.webui.data.LogLine
typealias LogLevel = io.github.nku100.webui.data.LogLevel

private val REGEX_THREADTIME = Regex(
    """^(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d+)\s+(\d+)\s+(\d+)\s+([VDIWEFS])\s+(\S+)\s*:\s*(.*)$"""
)
private val REGEX_BRIEF = Regex("""^([VDIWEFS])/(\S+?)\(\s*(\d+)\):\s*(.*)$""")
private val REGEX_TAG = Regex("""^([VDIWEFS])/(\S+?):\s*(.*)$""")

internal fun parseLogContent(content: String): List<LogLine> =
    content.lines().filter { it.isNotBlank() }.map(::parseLogLine)

internal fun parseLogLine(raw: String): LogLine {
    val threadtime = REGEX_THREADTIME.find(raw)
    if (threadtime != null) {
        val (timestamp, pid, tid, level, tag, message) = threadtime.destructured
        return LogLine(
            level = charToLevel(level[0]),
            tag = tag.trimEnd(':'),
            message = message,
            raw = raw,
            timestamp = timestamp,
            pid = pid,
            tid = tid,
        )
    }

    val brief = REGEX_BRIEF.find(raw)
    if (brief != null) {
        val (level, tag, pid, message) = brief.destructured
        return LogLine(
            level = charToLevel(level[0]),
            tag = tag,
            message = message,
            raw = raw,
            pid = pid,
        )
    }

    val tag = REGEX_TAG.find(raw)
    if (tag != null) {
        val (level, tagName, message) = tag.destructured
        return LogLine(level = charToLevel(level[0]), tag = tagName, message = message, raw = raw)
    }
    return LogLine(level = LogLevel.UNKNOWN, tag = "", message = raw, raw = raw)
}

internal fun filterLogLines(
    lines: List<LogLine>,
    query: String,
    level: LogLevel?,
): List<LogLine> {
    var result = lines
    if (level != null) {
        val minOrdinal = level.ordinal
        result = result.filter { it.level.ordinal >= minOrdinal || it.level == LogLevel.UNKNOWN }
    }
    if (query.isNotBlank()) {
        result = result.filter {
            it.tag.contains(query, ignoreCase = true) ||
                it.message.contains(query, ignoreCase = true)
        }
    }
    return result
}

private fun charToLevel(c: Char): LogLevel = when (c) {
    'V' -> LogLevel.VERBOSE
    'D' -> LogLevel.DEBUG
    'I' -> LogLevel.INFO
    'W' -> LogLevel.WARN
    'E' -> LogLevel.ERROR
    'F', 'S' -> LogLevel.FATAL
    else -> LogLevel.UNKNOWN
}
