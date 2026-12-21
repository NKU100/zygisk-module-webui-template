package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

@JsFun("""(fromDepth, toDepth) => {
    for (var i = fromDepth + 1; i <= toDepth; i++) {
        location.hash = '#g' + i;
    }
}""")
private external fun pushHashGuards(fromDepth: Int, toDepth: Int)

@JsFun("""(n) => {
    if (n > 0) {
        window.__composeIgnoredHashChanges = (window.__composeIgnoredHashChanges || 0) + 1;
        history.go(-n);
    }
}""")
private external fun clearGuards(count: Int)

@JsFun("() => { var h = location.hash; var m = h.match(/^#g(\\d+)$/); return m ? parseInt(m[1], 10) : 0; }")
private external fun currentGuardDepth(): Int

@JsFun("""(callback) => {
    const guardDepth = () => {
        const hash = location.hash;
        if (!hash.startsWith('#g')) return 0;
        const depth = parseInt(hash.slice(2), 10);
        return Number.isNaN(depth) ? 0 : depth;
    };
    if (!window.__composeHashChangeHandler) {
        window.__composeLastGuardDepth = guardDepth();
        window.__composeHashChangeHandler = (event) => {
            const depth = guardDepth();
            const previousDepth = window.__composeLastGuardDepth;
            window.__composeLastGuardDepth = depth;
            const internal = window.__composeIgnoredHashChanges > 0;
            if (internal) {
                window.__composeIgnoredHashChanges--;
            }
            if (depth < previousDepth && window.__composeHashChangeCallback) {
                window.__composeHashChangeCallback(event, internal);
            }
        };
        window.addEventListener('hashchange', window.__composeHashChangeHandler);
    }
    window.__composeHashChangeCallback = callback;
}""")
private external fun addHashChangeListener(callback: (JsAny?, Boolean) -> Unit)

@JsFun("() => { window.__composeHashChangeCallback = null; }")
private external fun removeHashChangeListener()

private const val GUARD_DEPTH = 8

@Composable
actual fun PlatformBackDispatcher(
    enabled: Boolean,
    backDepth: Int,
    onBack: () -> Unit,
) {
    val currentOnBack by rememberUpdatedState(onBack)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentBackDepth by rememberUpdatedState(backDepth)
    var hasGuards by remember { mutableStateOf(false) }

    LaunchedEffect(enabled, backDepth) {
        if (enabled) {
            val depth = currentGuardDepth()
            val targetDepth = GUARD_DEPTH + (backDepth - 1).coerceAtLeast(0)
            if (depth < targetDepth) {
                pushHashGuards(depth, targetDepth)
            }
            hasGuards = true
        } else if (!enabled && hasGuards) {
            val depth = currentGuardDepth()
            if (depth > 0) clearGuards(depth)
            hasGuards = false
        }
    }

    DisposableEffect(Unit) {
        val listener: (JsAny?, Boolean) -> Unit = listener@{ _, internal ->
            if (internal) {
                if (currentEnabled) {
                    val depth = currentGuardDepth()
                    val targetDepth = GUARD_DEPTH + (currentBackDepth - 1).coerceAtLeast(0)
                    if (depth < targetDepth) {
                        pushHashGuards(depth, targetDepth)
                    }
                }
                return@listener
            }
            if (currentEnabled) {
                currentOnBack()
            }
        }
        addHashChangeListener(listener)
        onDispose { removeHashChangeListener() }
    }
}
