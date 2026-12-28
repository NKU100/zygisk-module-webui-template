package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

@JsFun("""(fromDepth, toDepth) => {
    for (var i = fromDepth + 1; i <= toDepth; i++) {
        location.hash = '#g' + i;
    }
}""")
private external fun pushHashGuards(fromDepth: Int, toDepth: Int)

@JsFun("""(offset) => {
    if (offset < 0) {
        window.__composeIgnoredHashChanges = (window.__composeIgnoredHashChanges || 0) + 1;
    }
    history.go(offset);
}""")
private external fun moveInHistory(offset: Int)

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

@Composable
actual fun PlatformBackDispatcher(
    enabled: Boolean,
    backDepth: Int,
    onBack: () -> Unit,
) {
    val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current) {
        "NavigationEventDispatcherOwner is required for WebView back handling"
    }.navigationEventDispatcher
    val input = remember(dispatcher) { DirectNavigationEventInput() }
    val history = remember { WebViewBackHistory(::pushHashGuards, ::moveInHistory) }
    var traversal by remember { mutableIntStateOf(0) }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = onBack,
    )

    // Two Back events can open and close a dialog in one frame, leaving backDepth unchanged.
    LaunchedEffect(enabled, backDepth, traversal) {
        history.sync(currentGuardDepth(), enabled, backDepth)
    }

    DisposableEffect(dispatcher, input) {
        dispatcher.addInput(input)
        addHashChangeListener { _, internal ->
            if (!internal) input.backCompleted()
            traversal++
        }
        onDispose {
            removeHashChangeListener()
            dispatcher.removeInput(input)
        }
    }
}
