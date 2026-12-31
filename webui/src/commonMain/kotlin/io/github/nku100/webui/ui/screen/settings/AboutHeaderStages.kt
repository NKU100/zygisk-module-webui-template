package io.github.nku100.webui.ui.screen.settings

/** The cards rise behind a fixed header. Fade each line before the next one is reached. */
internal class AboutHeaderStages(gap: Int, nameHeight: Int, versionHeight: Int) {
    private val versionEnd = gap
    private val nameStart = if (versionHeight > 0) gap else gap / 2
    private val nameEnd = gap + versionHeight
    private val iconEnd = nameEnd + nameHeight

    fun version(offset: Int) = progress(offset, versionEnd / 2, versionEnd)
    fun name(offset: Int) = progress(offset, nameStart, nameEnd)
    fun icon(offset: Int) = progress(offset, nameEnd, iconEnd)

    private fun progress(offset: Int, start: Int, end: Int) =
        ((offset - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

// On short displays the header must reveal its last line before it can stay fixed behind the cards.
internal fun pinnedHeaderOffset(scroll: Int, header: Int, available: Int): Int =
    (scroll - (header - available).coerceAtLeast(0)).coerceAtLeast(0)
