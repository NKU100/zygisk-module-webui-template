package io.github.nku100.webui.app

import io.github.nku100.webui.data.LogFileStore
import io.github.nku100.webui.data.LogLevel
import io.github.nku100.webui.data.LogRepository
import io.github.nku100.webui.platform.tailLinesText
import io.github.nku100.webui.ui.component.SearchResultStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogsControllerTest {
    private class FakeLogFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failClear: Boolean = false,
        var failDelete: Boolean = false,
        var listFailure: Throwable? = null,
        var readFailure: Throwable? = null,
    ) : LogFileStore {
        val reads = mutableListOf<String>()
        val cleared = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        override suspend fun list(path: String): List<String> {
            listFailure?.let { throw it }
            val prefix = if (path.endsWith("/")) path else "$path/"
            return files.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        }

        override suspend fun readTail(path: String, maxLines: Int): String {
            readFailure?.let { throw it }
            reads += path
            return tailLinesText(files[path].orEmpty(), maxLines)
        }

        override suspend fun clear(path: String) {
            if (failClear) error("write failed")
            cleared += path
            files[path] = ""
        }

        override suspend fun delete(path: String) {
            if (failDelete) error("delete failed")
            deleted += path
            files.remove(path)
        }
    }

    private val dir = LogRepository.DEFAULT_LOG_DIR
    private val newestPath = "$dir/2026-12-25.log"
    private val olderPath = "$dir/2026-12-24.log"
    private val newestLog = """
        2026-12-25 10:00:00.000   100   101 I LSP     : First line
        2026-12-25 10:00:01.000   100   101 E LSP     : Second line
    """.trimIndent()
    private val olderLog = """
        2026-12-24 10:00:00.000   100   101 W LSP     : Older line
    """.trimIndent()

    private fun controller(
        files: FakeLogFileStore,
        scope: CoroutineScope,
        toasts: MutableList<String> = mutableListOf(),
    ) = LogsController(
        repository = LogRepository(files),
        toast = toasts::add,
        scope = scope,
    )

    @Test
    fun refreshLoadsNewestPageAndAppliesCurrentQueryAndLevel() = runBlocking {
        val files = FakeLogFileStore(
            mutableMapOf(
                newestPath to newestLog,
                olderPath to olderLog,
            ),
        )
        val controller = controller(files, CoroutineScope(coroutineContext))

        controller.onQueryChanged("second")
        assertEquals(SearchResultStatus.Empty, controller.state.value.search.resultStatus)

        controller.refresh()
        yield()

        val loaded = controller.state.value
        assertEquals(listOf("2026-12-25", "2026-12-24"), loaded.pages.map { it.date })
        assertEquals(newestPath, loaded.selectedPage?.path)
        assertEquals(2, loaded.lines.size)
        assertEquals(1, loaded.visibleLines.size)
        assertEquals(SearchResultStatus.Results, loaded.search.resultStatus)
        assertEquals(listOf(newestPath), files.reads)

        controller.selectLevel(LogLevel.FATAL)
        assertTrue(controller.state.value.visibleLines.isEmpty())
        assertEquals(SearchResultStatus.Empty, controller.state.value.search.resultStatus)

        controller.selectLevel(null)
        assertEquals(1, controller.state.value.visibleLines.size)
        assertEquals(SearchResultStatus.Results, controller.state.value.search.resultStatus)

        controller.onQueryChanged("")
        assertEquals(2, controller.state.value.visibleLines.size)
        assertEquals(SearchResultStatus.Default, controller.state.value.search.resultStatus)
    }

    @Test
    fun selectingPageReadsOnlyThatPageAndKeepsSearchQuery() = runBlocking {
        val files = FakeLogFileStore(
            mutableMapOf(
                newestPath to newestLog,
                olderPath to olderLog,
            ),
        )
        val controller = controller(files, CoroutineScope(coroutineContext))
        controller.refresh()
        yield()

        controller.onQueryChanged("older")
        assertTrue(controller.state.value.visibleLines.isEmpty())
        val olderPage = controller.state.value.pages[1]

        controller.selectPage(olderPage)
        yield()

        val state = controller.state.value
        assertEquals(olderPath, state.selectedPage?.path)
        assertEquals(listOf(newestPath, olderPath), files.reads)
        assertEquals(1, state.visibleLines.size)
        assertEquals("Older line", state.visibleLines.single().message)
        assertEquals(SearchResultStatus.Results, state.search.resultStatus)
        assertEquals(2, state.pages.size)
    }

    @Test
    fun refreshPreservesSelectedPageAndFallsBackWhenItDisappears() = runBlocking {
        val files = FakeLogFileStore(
            mutableMapOf(
                newestPath to newestLog,
                olderPath to olderLog,
            ),
        )
        val controller = controller(files, CoroutineScope(coroutineContext))
        controller.refresh()
        yield()
        controller.selectPage(controller.state.value.pages[1])
        yield()

        files.files[olderPath] = olderLog +
            "\n2026-12-24 10:00:01.000   100   101 I LSP     : Refreshed older line"
        controller.refresh()
        yield()
        assertEquals(olderPath, controller.state.value.selectedPage?.path)
        assertEquals(2, controller.state.value.lines.size)

        files.files.remove(olderPath)
        controller.refresh()
        yield()
        assertEquals(newestPath, controller.state.value.selectedPage?.path)
        assertEquals(2, controller.state.value.lines.size)
    }

    @Test
    fun clearLatestTruncatesFileAndKeepsPageSelected() = runBlocking {
        val files = FakeLogFileStore(mutableMapOf(newestPath to newestLog))
        val controller = controller(files, CoroutineScope(coroutineContext))
        controller.refresh()
        yield()
        controller.onQueryChanged("second")

        controller.clear()
        yield()

        val state = controller.state.value
        assertEquals(listOf(newestPath), files.cleared)
        assertTrue(files.deleted.isEmpty())
        assertEquals("", files.files[newestPath])
        assertEquals(newestPath, state.selectedPage?.path)
        assertTrue(state.lines.isEmpty())
        assertTrue(state.visibleLines.isEmpty())
        assertEquals(SearchResultStatus.Empty, state.search.resultStatus)
        assertNull(state.errorMessage)
    }

    @Test
    fun clearOlderDeletesFileAndSelectsLatest() = runBlocking {
        val files = FakeLogFileStore(
            mutableMapOf(
                newestPath to newestLog,
                olderPath to olderLog,
            ),
        )
        val controller = controller(files, CoroutineScope(coroutineContext))
        controller.refresh()
        yield()
        controller.selectPage(controller.state.value.pages[1])
        yield()

        controller.clear()
        yield()

        val state = controller.state.value
        assertEquals(listOf(olderPath), files.deleted)
        assertTrue(files.cleared.isEmpty())
        assertFalse(olderPath in files.files)
        assertEquals(newestPath, state.selectedPage?.path)
        assertEquals(2, state.lines.size)
        assertEquals(1, state.pages.size)
    }

    @Test
    fun clearFailurePreservesLinesAndToasts() = runBlocking {
        val files = FakeLogFileStore(mutableMapOf(newestPath to newestLog))
        val toasts = mutableListOf<String>()
        val controller = controller(files, CoroutineScope(coroutineContext), toasts)
        controller.refresh()
        yield()
        files.failClear = true

        controller.clear()
        yield()

        val state = controller.state.value
        assertEquals(2, state.lines.size)
        assertEquals(2, state.visibleLines.size)
        assertEquals(SearchResultStatus.Default, state.search.resultStatus)
        assertNull(state.errorMessage)
        assertEquals(1, toasts.size)
        assertTrue(toasts.single().contains("Failed to clear logs"))
    }

    @Test
    fun readFailureSetsErrorWithoutPretendingLogsAreEmpty() = runBlocking {
        val files = FakeLogFileStore(
            files = mutableMapOf(newestPath to newestLog),
            readFailure = Throwable("read failed"),
        )
        val controller = controller(files, CoroutineScope(coroutineContext))

        controller.refresh()
        yield()

        val state = controller.state.value
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertTrue(state.errorMessage?.contains("read failed") == true)
    }

    @Test
    fun pageLoadIsLimitedToLastThousandLines() = runBlocking {
        val lines = (1..1005).joinToString("\n") {
            "2026-12-25 10:00:00.000   100   101 I LSP     : line $it"
        }
        val files = FakeLogFileStore(mutableMapOf(newestPath to lines))
        val controller = controller(files, CoroutineScope(coroutineContext))

        controller.refresh()
        yield()

        val state = controller.state.value
        assertEquals(1000, state.lines.size)
        assertEquals("line 6", state.lines.first().message)
        assertEquals("line 1005", state.lines.last().message)
    }
}
