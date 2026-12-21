package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

@JsFun("""(n) => {
    window.__composeSyncing = true;
    for (var i = 1; i <= n; i++) location.hash = '#g' + i;
    setTimeout(function() { window.__composeSyncing = false; }, 0);
}""")
private external fun pushHashGuards(count: Int)

@JsFun("""(n) => {
    if (n > 0) {
        window.__composeSyncing = true;
        history.go(-n);
        setTimeout(function() { window.__composeSyncing = false; }, 0);
    }
}""")
private external fun clearGuards(count: Int)

@JsFun("() => { var h = location.hash; var m = h.match(/^#g(\\d+)$/); return m ? parseInt(m[1], 10) : 0; }")
private external fun currentGuardDepth(): Int

@JsFun("""(callback) => {
    if (!window.__composeHashChangeHandler) {
        window.__composeHashChangeHandler = (event) => {
            if (window.__composeSyncing) return;
            if (window.__composeHashChangeCallback) {
                window.__composeHashChangeCallback(event);
            }
        };
        window.addEventListener('hashchange', window.__composeHashChangeHandler);
    }
    window.__composeHashChangeCallback = callback;
}""")
private external fun addHashChangeListener(callback: (JsAny?) -> Unit)

@JsFun("() => { window.__composeHashChangeCallback = null; }")
private external fun removeHashChangeListener()

private const val GUARD_DEPTH = 8

@Composable
actual fun PlatformBackDispatcher(enabled: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    var hasGuards by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (enabled && !hasGuards) {
            pushHashGuards(GUARD_DEPTH)
            hasGuards = true
        } else if (!enabled && hasGuards) {
            val depth = currentGuardDepth()
            if (depth > 0) clearGuards(depth)
            hasGuards = false
        }
    }

    DisposableEffect(Unit) {
        val listener: (JsAny?) -> Unit = listener@{ _ ->
            val depth = currentGuardDepth()
            if (depth < GUARD_DEPTH) {
                currentOnBack()
            }
        }
        addHashChangeListener(listener)
        onDispose { removeHashChangeListener() }
    }
}
