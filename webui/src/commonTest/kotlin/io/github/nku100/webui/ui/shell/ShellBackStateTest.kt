package io.github.nku100.webui.ui.shell

import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.screen.BottomTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShellBackStateTest {
    @Test
    fun tracksActiveTabSearchPhaseAndCallbacks() {
        val state = ShellBackState()
        var homeRequested = 0
        var collapseRequested = 0

        state.update(
            selectedTab = BottomTab.APPS.ordinal,
            appsSearchPhase = SearchPanelPhase.Expanded,
            logsSearchPhase = SearchPanelPhase.Collapsed,
            onCollapseSearch = { collapseRequested++ },
            onGoHome = { homeRequested++ },
        )

        assertEquals(SearchPanelPhase.Expanded, state.activeSearchPhase)
        assertTrue(state.searchOpen)
        state.collapseActiveSearch()
        state.goHome()
        assertEquals(1, collapseRequested)
        assertEquals(1, homeRequested)
    }

    @Test
    fun collapsingSearchIsNoLongerAnActiveBackTarget() {
        val state = ShellBackState(BottomTab.LOGS.ordinal)
        state.update(
            selectedTab = BottomTab.LOGS.ordinal,
            appsSearchPhase = SearchPanelPhase.Expanded,
            logsSearchPhase = SearchPanelPhase.Collapsing,
            onCollapseSearch = {},
            onGoHome = {},
        )

        assertEquals(SearchPanelPhase.Collapsing, state.activeSearchPhase)
        assertFalse(state.searchOpen)
    }
}
