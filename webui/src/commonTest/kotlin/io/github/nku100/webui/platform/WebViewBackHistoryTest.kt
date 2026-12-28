package io.github.nku100.webui.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class WebViewBackHistoryTest {
    @Test
    fun repeatedBackToOpenAndDismissDiscardDialogReusesExistingEntries() {
        val guards = Guards()
        guards.sync(3) // Driver tab, editor, unsaved changes.
        val editorDepth = guards.depth

        repeat(editorDepth + 1) {
            guards.back()
            guards.sync(4) // Back opens the confirmation dialog.
            assertEquals(1, guards.pushes, "Opening a confirmation on Back must not push history")
            assertEquals(editorDepth, guards.depth)

            guards.back()
            guards.sync(3) // Dismiss without discarding the draft.
            assertEquals(editorDepth, guards.depth)
        }

        guards.sync(0)
        assertEquals(0, guards.depth)
    }

    @Test
    fun discardDialogRegisteredOnTheNextFrameMustNotAppendAfterRestoringHistory() {
        val guards = Guards()
        guards.sync(3)
        val editorDepth = guards.depth

        guards.back()
        guards.sync(3) // The traversal is observed before the dialog registers its handler.
        guards.sync(4)

        assertEquals(1, guards.pushes)
        assertEquals(editorDepth, guards.depth)
    }

    @Test
    fun twoBackEventsBeforeRecompositionDoNotDrainHistory() {
        val guards = Guards()
        guards.sync(3)
        val editorDepth = guards.depth

        repeat(editorDepth) {
            guards.back()
            guards.back()
            guards.sync(3) // Dialog opened and closed within the same frame.
            assertEquals(editorDepth, guards.depth)
        }
        assertEquals(1, guards.pushes)
    }

    @Test
    fun regularNavigationGrowsOnlyWhenNeededAndClearsFromTheCurrentDepth() {
        val guards = Guards()
        guards.sync(1)
        val tabDepth = guards.depth
        guards.sync(2)
        assertEquals(tabDepth + 1, guards.depth)
        guards.back()
        guards.sync(1)
        assertEquals(tabDepth, guards.depth)
        assertEquals(2, guards.pushes)
        guards.sync(0)
        guards.sync(0)
        assertEquals(listOf(-tabDepth), guards.moves)
    }

    @Test
    fun reopeningWhileClearIsPendingRestoresTheGuardsAfterTraversal() {
        val guards = Guards()
        guards.sync(1)
        val tabDepth = guards.depth
        guards.sync(0)
        guards.depth = tabDepth // Simulate a delayed asynchronous history.go().
        guards.sync(1)
        guards.depth = 0
        guards.sync(1)
        assertEquals(tabDepth, guards.depth)
    }

    private class Guards {
        var depth = 0
        var pushes = 0
        val moves = mutableListOf<Int>()
        private val history = WebViewBackHistory(
            push = { from, to ->
                assertEquals(depth, from)
                depth = to
                pushes++
            },
            go = { offset ->
                moves += offset
                depth += offset
            },
        )

        fun sync(backDepth: Int) = history.sync(depth, backDepth > 0, backDepth)

        fun back() {
            check(depth > 0)
            depth--
        }
    }
}
