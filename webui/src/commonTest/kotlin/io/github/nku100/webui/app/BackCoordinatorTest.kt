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
    }
}
