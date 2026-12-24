package io.github.nku100.webui.app

import io.github.nku100.webui.data.FileStore
import io.github.nku100.webui.data.LogLevel
import io.github.nku100.webui.data.LogRepository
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
    private class FakeFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failWrites: Boolean = false,
        var readFailure: Throwable? = null,
    ) : FileStore {
        override suspend fun exists(path: String): Boolean = path in files

        override suspend fun read(path: String): String {
            readFailure?.let { throw it }
            return files[path] ?: ""
        }

        override suspend fun write(path: String, content: String) {
            if (failWrites) error("write failed")
            files[path] = content
        }
    }

    private val sampleLog = """
        12-21 10:00:00.000   100   101 I LSP     : First line
        12-21 10:00:01.000   100   101 E LSP     : Second line
    """.trimIndent()

    @Test
    fun loadRefreshesResultStatusForCurrentQueryAndLevel() = runBlocking {
        val files = FakeFileStore(mutableMapOf(LogRepository.DEFAULT_LOG_PATH to sampleLog))
        val controller = LogsController(
            repository = LogRepository(files),
            toast = {},
            scope = CoroutineScope(coroutineContext),
        )

        controller.onQueryChanged("second")
        assertEquals(SearchResultStatus.Empty, controller.state.value.search.resultStatus)

        controller.load()
        yield()

        assertEquals(1, controller.state.value.visibleLines.size)
        assertEquals(SearchResultStatus.Results, controller.state.value.search.resultStatus)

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
    fun clearSuccessResetsLinesAndKeepsSearchStatusConsistent() = runBlocking {
        val files = FakeFileStore(mutableMapOf(LogRepository.DEFAULT_LOG_PATH to sampleLog))
        val controller = LogsController(
            repository = LogRepository(files),
            toast = {},
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()
        controller.onQueryChanged("second")
        assertEquals(SearchResultStatus.Results, controller.state.value.search.resultStatus)

        controller.clear()
        yield()

        val state = controller.state.value
        assertEquals("", files.files[LogRepository.DEFAULT_LOG_PATH])
        assertTrue(state.lines.isEmpty())
        assertTrue(state.visibleLines.isEmpty())
        assertEquals(SearchResultStatus.Empty, state.search.resultStatus)
        assertNull(state.errorMessage)
    }

    @Test
    fun clearFailurePreservesLinesAndToasts() = runBlocking {
        val files = FakeFileStore(mutableMapOf(LogRepository.DEFAULT_LOG_PATH to sampleLog))
        val toasts = mutableListOf<String>()
        val controller = LogsController(
            repository = LogRepository(files),
            toast = toasts::add,
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()
        files.failWrites = true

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
        val files = FakeFileStore(readFailure = Throwable("read failed"))
        val controller = LogsController(
            repository = LogRepository(files),
            toast = {},
            scope = CoroutineScope(coroutineContext),
        )

        controller.load()
        yield()

        val state = controller.state.value
        assertFalse(state.isLoading)
        assertTrue(state.errorMessage?.contains("read failed") == true)
    }
}
