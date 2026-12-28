package io.github.nku100.webui.platform

internal class WebViewBackHistory(
    private val push: (fromDepth: Int, toDepth: Int) -> Unit,
    private val go: (offset: Int) -> Unit,
) {
    private var guardEndDepth = 0
    private var hasTraversed = false
    private var wasEnabled = false

    fun sync(currentDepth: Int, enabled: Boolean, backDepth: Int) {
        val clearing = wasEnabled && !enabled
        wasEnabled = enabled
        if (!enabled) {
            if (clearing && currentDepth > 0) go(-currentDepth)
            return
        }

        // After Back, even a dialog registering a frame later can make Chromium skip
        // this document if we push again. Recycle the same guards for its remaining lifetime.
        if (currentDepth < guardEndDepth) hasTraversed = true
        val targetDepth = GUARD_DEPTH + (backDepth - 1).coerceAtLeast(0)
        if (hasTraversed) {
            val reusableDepth = minOf(guardEndDepth, targetDepth)
            if (currentDepth < reusableDepth) go(reusableDepth - currentDepth)
        } else if (currentDepth < targetDepth) {
            push(currentDepth, targetDepth)
            guardEndDepth = targetDepth
        }
    }

    private companion object {
        const val GUARD_DEPTH = 8
    }
}
