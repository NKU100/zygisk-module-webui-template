package io.github.nku100.webui.ui.screen.logs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.nku100.webui.platform.navigationBarBottomPadding
import io.github.nku100.webui.ui.component.OverlayBackHandler
import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.component.SearchPanelState
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior

@Composable
fun LogsRoute(
    state: LogsUiState,
    actions: LogsActions,
    onBack: () -> Unit,
    enableBlur: Boolean = false,
) {
    val searchPanel = remember { SearchPanelState() }
    val scrollBehavior = MiuixScrollBehavior()
    val bottomPadding = navigationBarBottomPadding()
    val searchOpen = searchPanel.phase == SearchPanelPhase.Expanding ||
        searchPanel.phase == SearchPanelPhase.Expanded

    OverlayBackHandler(enabled = searchOpen) {
        searchPanel.collapse()
    }

    Box(Modifier.fillMaxSize()) {
        LogsPage(
            state = state,
            actions = actions,
            searchPanel = searchPanel,
            bottomPadding = bottomPadding,
            scrollBehavior = scrollBehavior,
            onBack = onBack,
            enableBlur = enableBlur,
        )
        LogsSearchOverlay(
            state = state,
            actions = actions,
            searchPanel = searchPanel,
            bottomPadding = bottomPadding,
            scrollBehavior = scrollBehavior,
        )
    }
}
