package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import io.github.nku100.webui.ui.theme.LocalPageScale
import kotlin.js.JsString
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent
import top.yukonga.miuix.kmp.theme.MiuixTheme

@JsFun("() => /Android.*;\\s*wv\\)/i.test(navigator.userAgent)")
private external fun detectAndroidWebViewJs(): Boolean

@JsFun("() => document.hasFocus()")
private external fun documentHasFocusJs(): Boolean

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
    """(left, top, width, height, value, surface, text, primary, multiline, numeric) => {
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
        if (numeric) {
            field.inputMode = 'numeric';
            let previous = value;
            field.addEventListener('input', () => {
                if (/[^0-9]/.test(field.value)) field.value = previous;
                previous = field.value;
            });
        }
        field.value = value;
        field.dataset.primary = primary;
        if (multiline) { field.rows = 4; field.wrap = 'soft'; }
        Object.assign(field.style, {
            position: 'fixed', left: left + 'px', top: top + 'px',
            width: width + 'px', height: height + 'px', boxSizing: 'border-box',
            margin: '0', padding: numeric ? '0 48px 0 14px' : '12px 16px', border: '2px solid transparent',
            borderRadius: '16px', outline: 'none', resize: 'none',
            background: numeric ? 'transparent' : surface, color: text, caretColor: primary,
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
    numeric: Boolean,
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
        numeric: Boolean,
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
                numeric = numeric,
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

@JsFun(
    """() => {
        const id = 'webview-search-ime-primer';
        let field = document.getElementById(id);
        if (!field) {
            field = document.createElement('input');
            field.id = id;
            field.type = 'text';
            field.setAttribute('inputmode', 'search');
            field.setAttribute('enterkeyhint', 'search');
            field.setAttribute('autocomplete', 'off');
            field.setAttribute('autocorrect', 'off');
            field.setAttribute('autocapitalize', 'off');
            field.setAttribute('spellcheck', 'false');
            field.setAttribute('aria-hidden', 'true');
            field.setAttribute('tabindex', '-1');
            Object.assign(field.style, {
                position: 'fixed', left: '0px', top: '0px',
                width: '1px', height: '1px', padding: '0', margin: '0',
                border: '0', outline: '0', opacity: '0',
                pointerEvents: 'none', background: 'transparent',
                color: 'transparent', caretColor: 'transparent',
                fontSize: '16px'
            });
            field.addEventListener('blur', () => field.remove(), { once: true });
            document.body.append(field);
            window.setTimeout(() => {
                if (document.activeElement === field) field.blur();
                field.remove();
            }, 1500);
        }
        field.focus();
    }"""
)
private external fun primeSearchImeFocusJs()

internal actual fun primeSearchImeFocus() {
    if (!WebViewTextInputBridge.isAndroidWebView()) return
    WebViewTextInputBridge.ensureTracking()
    primeSearchImeFocusJs()
}

private class SearchImeFocusSurface {
    private var element: HTMLDivElement? = null
    private var isActive: () -> Boolean = { false }
    private var onActivate: () -> Unit = {}
    private var attached = false

    // Listening on window keeps the overlay element free of mouse-button listeners, so Chromium's
    // touch adjustment does not treat it as a clickable target for touches on adjacent canvas buttons.
    private val clickListener: (Event) -> Unit = { event ->
        if (attached) {
            val target = element
            if (target != null && event.target === target && isActive()) {
                onActivate()
            }
            refresh()
        }
    }

    private val blurListener: (Event) -> Unit = {
        if (attached) refresh()
    }

    private val visibilityListener: (Event) -> Unit = {
        if (attached) refresh()
    }

    fun attach(
        element: HTMLDivElement,
        isActive: () -> Boolean,
        onActivate: () -> Unit,
    ) {
        detach()
        this.element = element
        this.isActive = isActive
        this.onActivate = onActivate
        attached = true
        window.addEventListener("click", clickListener)
        window.addEventListener("blur", blurListener)
        document.addEventListener("visibilitychange", visibilityListener)
        refresh()
    }

    fun refresh() {
        val target = element ?: return
        val pointerEvents = if (attached && isActive() && !documentHasFocusJs()) "auto" else "none"
        target.style.setProperty("pointer-events", pointerEvents)
        (target.parentElement as? HTMLElement)?.style?.setProperty("pointer-events", pointerEvents)
    }

    fun detach() {
        if (!attached) return
        attached = false
        window.removeEventListener("click", clickListener)
        window.removeEventListener("blur", blurListener)
        document.removeEventListener("visibilitychange", visibilityListener)
        element = null
        isActive = { false }
        onActivate = {}
    }
}

// Compose reports physical pixels. CSS pixels exclude the app's page scale.
@Composable
private fun cssPixelDensity(): Float = LocalDensity.current.density / LocalPageScale.current

@Composable
private fun SearchTouchSurface(
    factory: () -> HTMLDivElement,
    modifier: Modifier,
    update: (HTMLDivElement) -> Unit,
) {
    // The parent already sized the button. HtmlElementView uses LocalDensity to position its DOM node.
    val density = Density(cssPixelDensity(), LocalDensity.current.fontScale)
    CompositionLocalProvider(LocalDensity provides density) {
        HtmlElementView(factory = factory, modifier = modifier, update = update)
    }
}

@Composable
internal actual fun SearchImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
) {
    if (!WebViewTextInputBridge.isAndroidWebView()) return
    WebViewTextInputBridge.ensureTracking()

    // The DOM surface sits above the Compose canvas, including menus covering the search button.
    val currentActive by rememberUpdatedState(active && !isGlassMenuOpen())
    val currentOnActivate by rememberUpdatedState(onActivate)
    val surface = remember { SearchImeFocusSurface() }

    DisposableEffect(surface) {
        onDispose { surface.detach() }
    }

    SearchTouchSurface(
        factory = {
            (document.createElement("div") as HTMLDivElement).apply {
                setAttribute("aria-hidden", "true")
                style.setProperty("width", "100%")
                style.setProperty("height", "100%")
                style.setProperty("background", "transparent")
                surface.attach(
                    element = this,
                    isActive = { currentActive },
                    onActivate = { currentOnActivate() },
                )
            }
        },
        modifier = modifier,
        update = { surface.refresh() },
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

    SearchTouchSurface(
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
internal actual fun Modifier.editableInputOverlay(
    value: String,
    enabled: Boolean,
    singleLine: Boolean,
    numeric: Boolean,
): Modifier {
    val density = cssPixelDensity()
    val colors = MiuixTheme.colorScheme

    return onGloballyPositioned { coordinates ->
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
            numeric = numeric,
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
