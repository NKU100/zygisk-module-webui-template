package io.github.nku100.webui.app

import androidx.compose.runtime.Immutable
import io.github.nku100.webui.data.LogLevel
import io.github.nku100.webui.data.LogLine
import io.github.nku100.webui.data.LogPage
import io.github.nku100.webui.data.LogRepository
import io.github.nku100.webui.ui.component.SearchDomainState
import io.github.nku100.webui.ui.component.SearchResultStatus
import io.github.nku100.webui.ui.component.cleared
import io.github.nku100.webui.ui.component.withQuery
import io.github.nku100.webui.ui.screen.logs.filterLogLines
import io.github.nku100.webui.ui.screen.logs.parseLogContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class LogsState(
    val pages: List<LogPage> = emptyList(),
    val selectedPage: LogPage? = null,
    val lines: List<LogLine> = emptyList(),
    val visibleLines: List<LogLine> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val search: SearchDomainState = SearchDomainState(),
    val selectedLevel: LogLevel? = null,
    val errorMessage: String? = null,
)

class LogsController(
    private val repository: LogRepository,
    private val toast: (String) -> Unit,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(LogsState())
    val state: StateFlow<LogsState> = _state.asStateFlow()
    private var loadJob: Job? = null

    fun refresh() {
        if (_state.value.isRefreshing) return
        startLoad(
            preferredPath = _state.value.selectedPage?.path,
            selectingPage = null,
            refreshing = true,
        )
    }

    fun selectPage(page: LogPage) {
        if (_state.value.selectedPage?.path == page.path) return
        startLoad(
            preferredPath = page.path,
            selectingPage = page,
            refreshing = false,
        )
    }

    fun clear() {
        val current = _state.value
        val page = current.selectedPage ?: return
        val isLatest = current.pages.firstOrNull()?.path == page.path
        loadJob?.cancel()
        loadJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                if (isLatest) repository.clearPage(page) else repository.deletePage(page)
                fetchLogs(preferredPath = if (isLatest) page.path else null)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                toast("Failed to clear logs: ${error.message ?: "unknown error"}")
            }
        }
    }

    fun onQueryChanged(query: String) {
        _state.update { current ->
            val visible = filterLogLines(current.lines, query, current.selectedLevel)
            val search = current.search.withQuery(query).copy(
                resultStatus = resultStatus(query, visible),
            )
            current.copy(search = search, visibleLines = visible)
        }
    }

    fun clearSearch() {
        _state.update { current ->
            current.copy(
                search = current.search.cleared(),
                visibleLines = filterLogLines(current.lines, "", current.selectedLevel),
            )
        }
    }

    fun selectLevel(level: LogLevel?) {
        _state.update { current ->
            val visible = filterLogLines(current.lines, current.search.query, level)
            current.copy(
                selectedLevel = level,
                visibleLines = visible,
                search = current.search.copy(
                    resultStatus = resultStatus(current.search.query, visible),
                ),
            )
        }
    }

    private fun startLoad(
        preferredPath: String?,
        selectingPage: LogPage?,
        refreshing: Boolean,
    ) {
        loadJob?.cancel()
        loadJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (refreshing) {
                _state.update { it.copy(isRefreshing = true, errorMessage = null) }
            } else {
                _state.update { current ->
                    val page = selectingPage ?: current.selectedPage
                    val emptyVisible = emptyList<LogLine>()
                    current.copy(
                        selectedPage = page,
                        lines = emptyVisible,
                        visibleLines = emptyVisible,
                        search = current.search.copy(
                            resultStatus = resultStatus(current.search.query, emptyVisible),
                        ),
                        isLoading = true,
                        isRefreshing = false,
                        errorMessage = null,
                    )
                }
            }
            fetchLogs(preferredPath)
        }
    }

    private suspend fun fetchLogs(preferredPath: String? = _state.value.selectedPage?.path) {
        try {
            val pages = repository.listPages()
            val selectedPage = when {
                pages.isEmpty() -> null
                preferredPath != null -> pages.firstOrNull { it.path == preferredPath } ?: pages.first()
                else -> pages.first()
            }
            val content = selectedPage?.let {
                repository.readPage(it, LogRepository.PAGE_LINE_LIMIT)
            }.orEmpty()
            val lines = if (content.isBlank()) emptyList() else parseLogContent(content)
            _state.update { current ->
                val visible = filterLogLines(lines, current.search.query, current.selectedLevel)
                current.copy(
                    pages = pages,
                    selectedPage = selectedPage,
                    lines = lines,
                    visibleLines = visible,
                    search = current.search.copy(
                        resultStatus = resultStatus(current.search.query, visible),
                    ),
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = error.message ?: "Failed to read ${LogRepository.DEFAULT_LOG_DIR}",
                )
            }
        }
    }

    private fun resultStatus(query: String, visible: List<LogLine>): SearchResultStatus = when {
        query.isEmpty() -> SearchResultStatus.Default
        visible.isEmpty() -> SearchResultStatus.Empty
        else -> SearchResultStatus.Results
    }
}
