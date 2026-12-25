package io.github.nku100.webui.ui.screen.logs

internal fun LogLine.displayText(): String = message

internal fun LogLine.displayTitle(): String =
    tag.ifBlank { level.name.lowercase().replaceFirstChar { it.uppercase() } }

internal fun LogLine.detailText(): String = raw.ifBlank { message }
