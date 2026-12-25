package io.github.nku100.webui.platform

internal fun tailLinesText(content: String, maxLines: Int): String {
    if (content.isEmpty() || maxLines <= 0) return ""

    var end = content.length
    if (content[end - 1] == '\n') end -= 1
    if (end <= 0) return ""

    var cursor = end
    var remaining = maxLines
    while (cursor > 0 && remaining > 0) {
        val newline = content.lastIndexOf('\n', cursor - 1)
        if (newline < 0) return content.substring(0, end)
        cursor = newline
        remaining -= 1
        if (cursor == 0) return content.substring(0, end)
    }
    return content.substring(cursor + 1, end)
}
