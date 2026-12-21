package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class SearchPanelPhase {
    Collapsed,
    Expanding,
    Expanded,
    Collapsing,
}

fun SearchPanelPhase.hidesBottomBar(): Boolean = this != SearchPanelPhase.Collapsed

@Stable
class SearchPanelState(initialOffsetY: Dp = 0.dp) {
    var phase by mutableStateOf(SearchPanelPhase.Collapsed)
        private set

    var anchorOffsetY by mutableStateOf(initialOffsetY)
        private set

    fun updateAnchorOffset(offset: Dp) {
        if (phase == SearchPanelPhase.Collapsed && offset.value >= 0f) {
            anchorOffsetY = offset
        }
    }

    fun expand() {
        if (phase == SearchPanelPhase.Collapsed || phase == SearchPanelPhase.Collapsing) {
            phase = SearchPanelPhase.Expanding
        }
    }

    fun collapse() {
        if (phase == SearchPanelPhase.Expanded || phase == SearchPanelPhase.Expanding) {
            phase = SearchPanelPhase.Collapsing
        }
    }

    /**
     * Called when the panel position animation settles.
     * Returns true only on the transition that finishes closing the panel.
     */
    fun onAnimationSettled(): Boolean = when (phase) {
        SearchPanelPhase.Expanding -> {
            phase = SearchPanelPhase.Expanded
            false
        }
        SearchPanelPhase.Collapsing -> {
            phase = SearchPanelPhase.Collapsed
            true
        }
        SearchPanelPhase.Expanded,
        SearchPanelPhase.Collapsed,
        -> false
    }
}
