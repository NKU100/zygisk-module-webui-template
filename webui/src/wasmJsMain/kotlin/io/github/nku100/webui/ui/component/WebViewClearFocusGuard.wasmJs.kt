package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent

private const val ClearTapSlopPx = 8

// Moving the DOM selection ends IME composition while keeping the WebView editable focused.
@JsFun(
    """() => {
        const host = document.activeElement;
        const active = host && host.shadowRoot ? host.shadowRoot.activeElement : null;
        if (!active || active.getAttribute('contenteditable') !== 'true') return false;
        const selection = host.shadowRoot.getSelection ? host.shadowRoot.getSelection() : window.getSelection();
        if (!selection) return false;
        const node = active.firstChild && active.firstChild.nodeType === 3 ? active.firstChild : active;
        const length = node.nodeType === 3 ? node.textContent.length : 0;
        const current = selection.anchorNode === node ? selection.anchorOffset : -1;
        const target = current === 0 ? length : 0;
        selection.setBaseAndExtent(node, target, node, target);
        return true;
    }"""
)
private external fun moveCompositionSelection(): Boolean

@Composable
internal actual fun WebViewClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier,
) {
    if (!isAndroidWebView()) return
    ensureAndroidWebViewTracking()

    val currentActive by rememberUpdatedState(active)
    val currentOnClear by rememberUpdatedState(onClear)

    HtmlElementView(
        factory = {
            (document.createElement("div") as HTMLDivElement).apply {
                setAttribute("role", "button")
                setAttribute("aria-hidden", "true")
                setAttribute("tabindex", "-1")
                style.setProperty("width", "100%")
                style.setProperty("height", "100%")
                style.setProperty("padding", "0")
                style.setProperty("margin", "0")
                style.setProperty("border", "0")
                style.setProperty("opacity", "0")
                style.setProperty("background", "transparent")
                style.setProperty("touch-action", "manipulation")
                style.setProperty("-webkit-tap-highlight-color", "transparent")
                style.setProperty("pointer-events", if (currentActive) "auto" else "none")

                var pointerDown = false
                var moved = false
                var startX = 0
                var startY = 0

                fun consume(event: Event) {
                    event.preventDefault()
                    event.stopPropagation()
                    event.stopImmediatePropagation()
                }

                addEventListener("pointerdown", { event ->
                    if (!currentActive) return@addEventListener
                    consume(event)
                    val pointer = event as MouseEvent
                    pointerDown = true
                    moved = false
                    startX = pointer.clientX
                    startY = pointer.clientY
                })
                addEventListener("pointermove", { event ->
                    if (!pointerDown) return@addEventListener
                    consume(event)
                    val pointer = event as MouseEvent
                    val dx = pointer.clientX - startX
                    val dy = pointer.clientY - startY
                    if (dx * dx + dy * dy > ClearTapSlopPx * ClearTapSlopPx) {
                        moved = true
                    }
                })
                addEventListener("pointerup", { event ->
                    if (!pointerDown) return@addEventListener
                    consume(event)
                    val shouldClear = !moved && currentActive
                    pointerDown = false
                    moved = false
                    if (shouldClear) {
                        if (isImeComposing()) {
                            if (moveCompositionSelection()) {
                                runAfterComposition {
                                    if (currentActive) currentOnClear()
                                }
                            } else {
                                currentOnClear()
                            }
                        } else {
                            currentOnClear()
                        }
                    }
                })
                addEventListener("pointercancel", { event ->
                    consume(event)
                    pointerDown = false
                    moved = false
                })
                for (name in listOf("mousedown", "mouseup", "click")) {
                    addEventListener(name, { event -> consume(event) })
                }
            }
        },
        modifier = modifier,
        update = { guard ->
            guard.style.setProperty("pointer-events", if (active) "auto" else "none")
        },
    )
}
