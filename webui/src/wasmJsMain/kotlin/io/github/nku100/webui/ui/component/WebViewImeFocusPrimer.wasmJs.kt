package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import org.w3c.dom.HTMLInputElement

@Composable
internal actual fun WebViewImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
) {
    if (!isAndroidWebView()) return
    ensureAndroidWebViewTracking()

    val currentActive by rememberUpdatedState(active)
    val currentOnActivate by rememberUpdatedState(onActivate)

    HtmlElementView(
        factory = {
            (document.createElement("input") as HTMLInputElement).apply {
                setAttribute("type", "text")
                setAttribute("inputmode", "search")
                setAttribute("enterkeyhint", "search")
                setAttribute("autocomplete", "off")
                setAttribute("autocorrect", "off")
                setAttribute("autocapitalize", "off")
                setAttribute("spellcheck", "false")
                setAttribute("aria-hidden", "true")
                setAttribute("tabindex", "-1")
                style.setProperty("width", "100%")
                style.setProperty("height", "100%")
                style.setProperty("padding", "0")
                style.setProperty("margin", "0")
                style.setProperty("border", "0")
                style.setProperty("outline", "0")
                style.setProperty("opacity", "0")
                style.setProperty("background", "transparent")
                style.setProperty("color", "transparent")
                style.setProperty("caret-color", "transparent")
                style.setProperty("font-size", "16px")
                style.setProperty("pointer-events", if (currentActive) "auto" else "none")

                addEventListener("focus", {
                    if (currentActive && !hasAttribute("data-ime-primer-activated")) {
                        setAttribute("data-ime-primer-activated", "true")
                        style.setProperty("pointer-events", "none")
                        currentOnActivate()
                    }
                })
            }
        },
        modifier = modifier,
        update = { input ->
            input.style.setProperty("pointer-events", if (active) "auto" else "none")
        },
    )
}
