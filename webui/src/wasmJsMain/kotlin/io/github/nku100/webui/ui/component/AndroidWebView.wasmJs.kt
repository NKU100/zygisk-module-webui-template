package io.github.nku100.webui.ui.component

import kotlinx.browser.document
import kotlinx.browser.window

@JsFun("() => /Android.*;\\s*wv\\)/i.test(navigator.userAgent)")
private external fun detectAndroidWebView(): Boolean

internal fun isAndroidWebView(): Boolean = detectAndroidWebView()

private var compositionTrackingInstalled = false
private var imeComposing = false
private var pendingAfterComposition: (() -> Unit)? = null

internal fun ensureAndroidWebViewTracking() {
    if (compositionTrackingInstalled) return
    compositionTrackingInstalled = true
    document.addEventListener("compositionstart", { imeComposing = true })
    document.addEventListener("compositionend", {
        imeComposing = false
        val pending = pendingAfterComposition
        pendingAfterComposition = null
        if (pending != null) {
            window.requestAnimationFrame { pending() }
        }
    })
}

internal fun isImeComposing(): Boolean = imeComposing

// Compose Web applies compositionend in its next animation-frame checkpoint.
internal fun runAfterComposition(action: () -> Unit) {
    if (!imeComposing) {
        window.requestAnimationFrame { action() }
        return
    }
    pendingAfterComposition = action
}
