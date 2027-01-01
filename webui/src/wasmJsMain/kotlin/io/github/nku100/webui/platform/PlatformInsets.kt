package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.ui.theme.LocalPageScale

@JsFun("() => parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--safe-area-inset-top')) || 0")
private external fun getSafeAreaInsetTopDp(): Float

@JsFun("() => parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--safe-area-inset-bottom')) || 0")
private external fun getSafeAreaInsetBottomDp(): Float

@JsFun("""(callback) => {
    window.__composeSafeAreaCallback = callback;
    if (!window.__composeSafeAreaObserver) {
        const notify = () => {
            const cb = window.__composeSafeAreaCallback;
            if (cb) cb();
        };
        const observer = new MutationObserver(notify);
        observer.observe(document.documentElement, {
            attributes: true,
            attributeFilter: ['style', 'class']
        });
        if (document.head) {
            observer.observe(document.head, {
                childList: true,
                subtree: true,
                characterData: true
            });
        }
        window.addEventListener('resize', notify);
        window.__composeSafeAreaObserver = { observer, notify };
    }
}""")
private external fun installSafeAreaObserver(callback: () -> Unit)

@JsFun("""() => {
    window.__composeSafeAreaCallback = null;
    const installed = window.__composeSafeAreaObserver;
    if (installed) {
        installed.observer.disconnect();
        window.removeEventListener('resize', installed.notify);
        window.__composeSafeAreaObserver = null;
    }
}""")
private external fun removeSafeAreaObserver()

private var hostSafeAreaTopDp by mutableStateOf(0f)
private var hostSafeAreaBottomDp by mutableStateOf(0f)
private var safeAreaSubscribers = 0

private fun refreshSafeArea() {
    hostSafeAreaTopDp = getSafeAreaInsetTopDp()
    hostSafeAreaBottomDp = getSafeAreaInsetBottomDp()
}

private val safeAreaCallback: () -> Unit = { refreshSafeArea() }

// APatch enables edge-to-edge when serving this stylesheet. Calling enableInsets(true)
// alone removes native padding without supplying the safe-area variables.
@JsFun("""(onLoaded) => {
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = 'internal/insets.css';
    link.onload = () => onLoaded();
    document.head.appendChild(link);
}""")
private external fun loadAPatchInsetsJs(onLoaded: () -> Unit)

internal fun loadAPatchInsets() = loadAPatchInsetsJs(safeAreaCallback)

@Composable
private fun rememberSafeAreaRegistration() {
    DisposableEffect(Unit) {
        if (safeAreaSubscribers == 0) {
            refreshSafeArea()
            installSafeAreaObserver(safeAreaCallback)
        }
        safeAreaSubscribers++
        onDispose {
            safeAreaSubscribers--
            if (safeAreaSubscribers == 0) {
                removeSafeAreaObserver()
            }
        }
    }
}

@Composable
actual fun statusBarTopPadding(): Dp {
    rememberSafeAreaRegistration()
    val scale = LocalPageScale.current
    return (hostSafeAreaTopDp / scale).dp
}

@Composable
actual fun navigationBarBottomPadding(): Dp {
    rememberSafeAreaRegistration()
    val scale = LocalPageScale.current
    return (hostSafeAreaBottomDp / scale).dp
}
