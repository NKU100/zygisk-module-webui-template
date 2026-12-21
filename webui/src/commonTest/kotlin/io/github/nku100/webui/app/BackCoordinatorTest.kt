package io.github.nku100.webui.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackCoordinatorTest {
    @Test
    fun backActionsFollowTheFixedPriorityOrder() {
        assertEquals(
            BackAction.HideIme,
            resolveBack(BackSnapshot(routeDepth = 2, selectedTab = 2, searchOpen = true, imeVisible = true)),
        )
        assertEquals(
            BackAction.PopRoute,
            resolveBack(BackSnapshot(routeDepth = 2, selectedTab = 2, searchOpen = true)),
        )
        assertEquals(
            BackAction.CollapseSearch,
            resolveBack(BackSnapshot(routeDepth = 1, selectedTab = 2, searchOpen = true)),
        )
        assertEquals(
            BackAction.GoHome,
            resolveBack(BackSnapshot(routeDepth = 1, selectedTab = 2, searchOpen = false)),
        )
        assertEquals(
            BackAction.Exit,
            resolveBack(BackSnapshot(routeDepth = 1, selectedTab = 0, searchOpen = false)),
        )
    }

    @Test
    fun onlyExitIsNotHandledInternally() {
        assertTrue(canHandleBack(BackSnapshot(2, 0, false)))
        assertTrue(canHandleBack(BackSnapshot(1, 2, true)))
        assertTrue(canHandleBack(BackSnapshot(1, 2, false)))
        assertFalse(canHandleBack(BackSnapshot(1, 0, false)))
        assertTrue(canHandleBack(BackSnapshot(1, 0, false, overlayDepth = 1)))
    }

    @Test
    fun pendingBackDepthCountsRoutesSearchAndNonHomeTabs() {
        assertEquals(0, pendingBackDepth(BackSnapshot(1, 0, false)))
        assertEquals(1, pendingBackDepth(BackSnapshot(1, 2, false)))
        assertEquals(2, pendingBackDepth(BackSnapshot(1, 2, true)))
        assertEquals(2, pendingBackDepth(BackSnapshot(2, 2, false)))
        assertEquals(3, pendingBackDepth(BackSnapshot(2, 2, true)))
        assertEquals(2, pendingBackDepth(BackSnapshot(2, 3, false)))
        assertEquals(3, pendingBackDepth(BackSnapshot(2, 3, false, overlayDepth = 1)))
        assertEquals(4, pendingBackDepth(BackSnapshot(2, 3, false, overlayDepth = 2)))
    }
}
