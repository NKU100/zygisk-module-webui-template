package io.github.nku100.webui.ui.screen.logs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.nku100.webui.platform.navigationBarBottomPadding
import io.github.nku100.webui.ui.component.OverlayBackHandler
import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.component.SearchPanelState
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold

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
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)
    var selectedLine by remember { mutableStateOf<LogLine?>(null) }
    val searchOpen = searchPanel.phase == SearchPanelPhase.Expanding ||
        searchPanel.phase == SearchPanelPhase.Expanded

    LaunchedEffect(Unit) {
        actions.onRefresh()
    }

    OverlayBackHandler(enabled = searchOpen || selectedLine != null) {
        when {
            selectedLine != null -> selectedLine = null
            searchOpen -> searchPanel.collapse()
        }
    }

    // Miuix Scaffold 提供 GlassDialog 所需的弹窗宿主，透明容器只承载路由级弹层。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            LogsPage(
                state = state,
                actions = actions,
                searchPanel = searchPanel,
                bottomPadding = bottomPadding,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                onLogClick = { selectedLine = it },
                enableBlur = enableBlur,
                blurBackdrop = blurBackdrop,
            )
            LogsSearchOverlay(
                state = state,
                actions = actions,
                searchPanel = searchPanel,
                bottomPadding = bottomPadding,
                scrollBehavior = scrollBehavior,
                onLogClick = { selectedLine = it },
            )
            LogDetailDialog(
                line = selectedLine,
                backdrop = blurBackdrop,
                onDismiss = { selectedLine = null },
            )
        }
    }
}
