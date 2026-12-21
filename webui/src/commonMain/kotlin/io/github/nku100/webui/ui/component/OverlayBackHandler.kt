package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

@Stable
class OverlayBackState {
    private val entries = mutableStateListOf<OverlayBackEntry>()

    val depth: Int
        get() = entries.sumOf { it.backDepth }

    internal fun createEntry(initialDepth: Int): OverlayBackEntry =
        OverlayBackEntry(initialDepth.coerceAtLeast(1))

    internal fun add(entry: OverlayBackEntry) {
        entries += entry
    }

    internal fun remove(entry: OverlayBackEntry) {
        entries -= entry
    }
}

@Stable
internal class OverlayBackEntry(initialDepth: Int) {
    var backDepth by mutableIntStateOf(initialDepth.coerceAtLeast(1))
}

val LocalOverlayBackState = staticCompositionLocalOf<OverlayBackState?> { null }

@Composable
fun TrackOverlayBackDepth(enabled: Boolean) {
    rememberOverlayBackEntry(enabled = enabled, backDepth = 1)
}

@Composable
fun OverlayBackHandler(
    enabled: Boolean = true,
    backDepth: Int = 1,
    onBack: () -> Unit,
) {
    rememberOverlayBackEntry(enabled = enabled, backDepth = backDepth)
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = onBack,
    )
}

@Composable
private fun rememberOverlayBackEntry(
    enabled: Boolean,
    backDepth: Int,
): OverlayBackEntry? {
    val state = checkNotNull(LocalOverlayBackState.current) {
        "OverlayBackState is required for overlay back handling"
    }
    val normalizedDepth = backDepth.coerceAtLeast(1)
    val entry = remember(state, enabled) {
        if (enabled) state.createEntry(normalizedDepth) else null
    }
    DisposableEffect(state, entry) {
        if (entry != null) {
            state.add(entry)
            onDispose { state.remove(entry) }
        } else {
            onDispose {}
        }
    }
    SideEffect {
        entry?.backDepth = normalizedDepth
    }
    return entry
}
