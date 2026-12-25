package io.github.nku100.webui.ui.shell

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.screen.BottomTab

@Stable
class ShellBackState(initialSelectedTab: Int = 0) {
    var selectedTab by mutableIntStateOf(initialSelectedTab)
        private set

    var appsSearchPhase by mutableStateOf(SearchPanelPhase.Collapsed)
        private set

    private var collapseSearchAction: () -> Unit = {}
    private var goHomeAction: () -> Unit = {}

    val activeSearchPhase: SearchPanelPhase
        get() = if (selectedTab == BottomTab.APPS.ordinal) {
            appsSearchPhase
        } else {
            SearchPanelPhase.Collapsed
        }

    val searchOpen: Boolean
        get() = activeSearchPhase == SearchPanelPhase.Expanding ||
            activeSearchPhase == SearchPanelPhase.Expanded

    fun update(
        selectedTab: Int,
        appsSearchPhase: SearchPanelPhase,
        onCollapseSearch: () -> Unit,
        onGoHome: () -> Unit,
    ) {
        if (this.selectedTab != selectedTab) this.selectedTab = selectedTab
        if (this.appsSearchPhase != appsSearchPhase) this.appsSearchPhase = appsSearchPhase
        collapseSearchAction = onCollapseSearch
        goHomeAction = onGoHome
    }

    fun collapseActiveSearch() {
        collapseSearchAction()
    }

    fun goHome() {
        goHomeAction()
    }
}
