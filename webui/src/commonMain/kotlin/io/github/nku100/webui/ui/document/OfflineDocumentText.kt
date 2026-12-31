package io.github.nku100.webui.ui.document

internal sealed interface OfflineDocumentBlock {
    data class Markdown(val text: String) : OfflineDocumentBlock
    data class Details(val summary: String, val body: String) : OfflineDocumentBlock
}

internal fun parseOfflineDocument(source: String): List<OfflineDocumentBlock> {
    if (!source.contains("<details", ignoreCase = true)) {
        return if (source.isBlank()) emptyList() else listOf(OfflineDocumentBlock.Markdown(source))
    }
    val literalAngle = generateSequence("\uE000") { it + it }.first { it !in source }
    val text = protectCode(source, literalAngle)
    fun restore(value: String) = value.replace(literalAngle, "<")
    val tags = Regex("(?is)<details\\b[^>]*>|</details\\s*>")
    val opening = Regex("(?is)<details\\b[^>]*>")
    val blocks = mutableListOf<OfflineDocumentBlock>()
    var cursor = 0
    while (cursor < text.length) {
        val open = opening.find(text, cursor) ?: break
        restore(text.substring(cursor, open.range.first)).trim().takeIf(String::isNotBlank)?.let(OfflineDocumentBlock::Markdown)
            ?.let(blocks::add)
        var depth = 1
        var scan = open.range.last + 1
        var close: MatchResult? = null
        while (depth > 0) {
            val next = tags.find(text, scan) ?: break
            if (next.value.startsWith("</", ignoreCase = true)) {
                depth--
                if (depth == 0) close = next
            } else depth++
            scan = next.range.last + 1
        }
        if (close == null) {
            cursor = open.range.first
            break
        }
        val inside = text.substring(open.range.last + 1, close.range.first)
        val summaryMatch = Regex("(?is)<summary\\b[^>]*>(.*?)</summary\\s*>").find(inside)
        val summary = summaryMatch?.groupValues?.get(1)?.replace(Regex("(?s)<[^>]*>"), "")?.trim().orEmpty()
        val body = (if (summaryMatch == null) inside else inside.removeRange(summaryMatch.range)).trim()
        blocks += OfflineDocumentBlock.Details(restore(summary), restore(body))
        cursor = close.range.last + 1
    }
    restore(text.substring(cursor)).trim().takeIf(String::isNotBlank)?.let(OfflineDocumentBlock::Markdown)?.let(blocks::add)
    return blocks
}

private fun protectCode(text: String, literalAngle: String): String {
    if ('<' !in text) return text
    val fence = Regex(" {0,3}(`{3,}|~{3,})(.*)")
    val inline = Regex("(`+)[^`]+?\\1")
    var open: String? = null
    return text.lineSequence().joinToString("\n") { line ->
        val marker = fence.matchEntire(line)
        val active = open
        if (marker != null) {
            val delimiter = marker.groupValues[1]
            if (active == null) open = delimiter
            else if (delimiter.startsWith(active) && marker.groupValues[2].isBlank()) open = null
        }
        if (active != null || open != null) line.replace("<", literalAngle)
        else line.replace(inline) { it.value.replace("<", literalAngle) }
    }
}

internal fun removeLeadingDocumentHeading(text: String): String {
    val firstContentLine = text.lineSequence().indexOfFirst { it.isNotBlank() }
    if (firstContentLine < 0) return text
    val lines = text.lines()
    if (!lines[firstContentLine].trim().matches(Regex("#\\s+.+"))) return text
    return lines.filterIndexed { index, _ -> index != firstContentLine }.joinToString("\n").trimStart()
}
