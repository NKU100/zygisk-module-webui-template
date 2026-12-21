package io.github.nku100.webui.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlin.js.JsString
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@JsFun("() => /Android.*;\\s*wv\\)/i.test(navigator.userAgent)")
private external fun detectAndroidWebViewJs(): Boolean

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
private external fun moveCompositionSelectionJs(): Boolean

@JsFun(
    """(left, top, width, height, value, surface, text, primary, multiline) => {
        const id = 'miuix-text-input-bridge';
        let field = document.getElementById(id);
        if (!field) {
            field = document.createElement(multiline ? 'textarea' : 'input');
            field.id = id;
            document.body.append(field);
            field.addEventListener('focus', () => {
                field.style.border = '2px solid ' + field.dataset.primary;
            });
            field.addEventListener('blur', () => {
                field.style.border = '2px solid transparent';
            });
        }
        if (!multiline) field.type = 'text';
        field.value = value;
        field.dataset.primary = primary;
        if (multiline) { field.rows = 4; field.wrap = 'soft'; }
        Object.assign(field.style, {
            position: 'fixed', left: left + 'px', top: top + 'px',
            width: width + 'px', height: height + 'px', boxSizing: 'border-box',
            margin: '0', padding: '12px 16px', border: '2px solid transparent',
            borderRadius: '16px', outline: 'none', resize: 'none',
            background: surface, color: text, caretColor: primary,
            fontFamily: 'Roboto, sans-serif', fontSize: '16px', lineHeight: '1.4',
            zIndex: '2147483647', WebkitTapHighlightColor: 'transparent'
        });
    }"""
)
private external fun showMiuixTextInput(
    left: Double,
    top: Double,
    width: Double,
    height: Double,
    value: String,
    surface: String,
    text: String,
    primary: String,
    multiline: Boolean,
)

@JsFun("() => document.getElementById('miuix-text-input-bridge')?.value ?? ''")
private external fun readMiuixTextInput(): JsString

@JsFun(
    "() => { const field = document.getElementById('miuix-text-input-bridge'); field?.blur(); field?.remove(); }"
)
private external fun removeMiuixTextInput()

@JsFun(
    """(left, top, width, height) => {
        const field = document.getElementById('miuix-text-input-bridge');
        if (field) Object.assign(field.style, {left: left + 'px', top: top + 'px', width: width + 'px', height: height + 'px'});
    }"""
)
private external fun updateMiuixTextInputBounds(left: Double, top: Double, width: Double, height: Double)

@JsFun(
    """(left, top) => {
        const canvas = document.querySelector('canvas');
        const rect = canvas?.getBoundingClientRect();
        return (rect ? rect.left + left : left) + ',' + (rect ? rect.top + top : top);
    }"""
)
private external fun miuixInputPositionInViewport(left: Double, top: Double): JsString

internal object WebViewTextInputBridge {
    private var compositionTrackingInstalled = false
    private var imeComposing = false
    private var pendingAfterComposition: (() -> Unit)? = null
    private var editableInputVisible = false

    fun isAndroidWebView(): Boolean = detectAndroidWebViewJs()

    fun ensureTracking() {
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

    fun isComposing(): Boolean = imeComposing

    fun moveCompositionSelection(): Boolean = moveCompositionSelectionJs()

    fun runAfterComposition(action: () -> Unit) {
        if (!imeComposing) {
            window.requestAnimationFrame { action() }
            return
        }
        pendingAfterComposition = action
    }

    fun showOrUpdateEditableInput(
        left: Double,
        top: Double,
        width: Double,
        height: Double,
        value: String,
        surface: String,
        text: String,
        primary: String,
        multiline: Boolean,
    ) {
        if (!editableInputVisible) {
            showMiuixTextInput(
                left = left,
                top = top,
                width = width,
                height = height,
                value = value,
                surface = surface,
                text = text,
                primary = primary,
                multiline = multiline,
            )
            editableInputVisible = true
        } else {
            updateMiuixTextInputBounds(left, top, width, height)
        }
    }

    fun positionInViewport(left: Double, top: Double): List<Double> =
        miuixInputPositionInViewport(left, top).toString().split(',').map { it.toDouble() }

    fun readEditableValue(fallback: String): String =
        if (editableInputVisible) readMiuixTextInput().toString() else fallback

    fun hideEditableInput() {
        if (editableInputVisible) removeMiuixTextInput()
        editableInputVisible = false
    }
}

private const val ClearTapSlopPx = 8

@Composable
internal actual fun SearchImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
) {
    if (!WebViewTextInputBridge.isAndroidWebView()) return
    WebViewTextInputBridge.ensureTracking()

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

@Composable
internal actual fun SearchClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier,
) {
    if (!WebViewTextInputBridge.isAndroidWebView()) return
    WebViewTextInputBridge.ensureTracking()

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
                        if (WebViewTextInputBridge.isComposing()) {
                            if (WebViewTextInputBridge.moveCompositionSelection()) {
                                WebViewTextInputBridge.runAfterComposition {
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

@Composable
internal actual fun EditableInputField(
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean,
    enabled: Boolean,
    modifier: Modifier,
) {
    val density = LocalDensity.current.density
    val colors = MiuixTheme.colorScheme

    Box(modifier = modifier.fillMaxWidth()) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            maxLines = if (singleLine) 1 else 4,
            readOnly = true,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    if (!enabled) return@onGloballyPositioned

                    val position = coordinates.positionInRoot()
                    val viewportPosition = WebViewTextInputBridge.positionInViewport(
                        (position.x / density).toDouble(),
                        (position.y / density).toDouble(),
                    )
                    val left = viewportPosition[0]
                    val top = viewportPosition[1]
                    val width = (coordinates.size.width / density).toDouble()
                    val height = (coordinates.size.height / density).toDouble()

                    WebViewTextInputBridge.showOrUpdateEditableInput(
                        left = left,
                        top = top,
                        width = width,
                        height = height,
                        value = value,
                        surface = colors.secondaryContainer.cssHex(),
                        text = colors.onSurface.cssHex(),
                        primary = colors.primary.cssHex(),
                        multiline = !singleLine,
                    )
                },
        )
    }
}

internal actual fun readEditableInputValue(fallback: String): String =
    WebViewTextInputBridge.readEditableValue(fallback)

internal actual fun hideEditableInput() {
    WebViewTextInputBridge.hideEditableInput()
}

private fun Color.cssHex(): String =
    "#${toArgb().toUInt().toString(16).padStart(8, '0').takeLast(6)}"
