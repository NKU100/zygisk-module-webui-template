package io.github.nku100.webui.ui.component

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchPanelStateTest {
    @Test
    fun expandAndCollapseOnlyAdvanceWhenAnimationSettles() {
        val state = SearchPanelState()
        state.updateAnchorOffset(64.dp)

        assertEquals(SearchPanelPhase.Collapsed, state.phase)
        assertEquals(64.dp, state.anchorOffsetY)
        assertFalse(state.phase.hidesBottomBar())

        state.expand()
        assertEquals(SearchPanelPhase.Expanding, state.phase)
        assertTrue(state.phase.hidesBottomBar())
        assertFalse(state.onAnimationSettled())
        assertEquals(SearchPanelPhase.Expanded, state.phase)
        assertFalse(state.onAnimationSettled())

        state.collapse()
        assertEquals(SearchPanelPhase.Collapsing, state.phase)
        assertTrue(state.phase.hidesBottomBar())
        assertTrue(state.onAnimationSettled())
        assertEquals(SearchPanelPhase.Collapsed, state.phase)
        assertFalse(state.phase.hidesBottomBar())
        assertFalse(state.onAnimationSettled())
    }

    @Test
    fun interruptingTransitionsUsesTheLatestTargetDirection() {
        val collapsing = SearchPanelState().apply {
            expand()
            onAnimationSettled()
            collapse()
            collapse()
        }
        assertEquals(SearchPanelPhase.Collapsing, collapsing.phase)

        collapsing.expand()
        assertEquals(SearchPanelPhase.Expanding, collapsing.phase)
        assertFalse(collapsing.onAnimationSettled())
        assertEquals(SearchPanelPhase.Expanded, collapsing.phase)

        val expanding = SearchPanelState().apply {
            expand()
            collapse()
        }
        assertEquals(SearchPanelPhase.Collapsing, expanding.phase)
        assertTrue(expanding.onAnimationSettled())
        assertEquals(SearchPanelPhase.Collapsed, expanding.phase)
    }

    @Test
    fun searchDomainQueryAndClearStatesAreExplicit() {
        val initial = SearchDomainState()
        assertEquals(SearchResultStatus.Default, initial.resultStatus)

        val typed = initial.withQuery("duck")
        assertEquals("duck", typed.query)
        assertEquals(SearchResultStatus.Loading, typed.resultStatus)
        assertEquals(typed, typed.withQuery("duck"))

        val results = typed.copy(resultStatus = SearchResultStatus.Results)
        assertEquals(SearchResultStatus.Results, results.withQuery("duck").resultStatus)
        assertEquals(SearchResultStatus.Loading, results.withQuery("next").resultStatus)
        assertEquals(SearchDomainState(), results.withQuery("").cleared())
        assertEquals(SearchDomainState(), results.cleared())
    }
}
