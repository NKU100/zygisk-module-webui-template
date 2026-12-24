package io.github.nku100.webui.app

import androidx.compose.runtime.Immutable
import io.github.nku100.webui.data.LogLevel
import io.github.nku100.webui.data.LogLine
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class LogsState(
    val lines: List<LogLine> = emptyList(),
    val visibleLines: List<LogLine> = emptyList(),
    val isLoading: Boolean = false,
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

    fun load() {
        launchNow {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            fetchLogs()
        }
    }

    fun refresh() {
        launchNow {
            if (_state.value.isRefreshing) return@launchNow
            _state.update { it.copy(isRefreshing = true, errorMessage = null) }
            fetchLogs()
        }
    }

    fun clear() {
        launchNow {
            try {
                repository.clear()
                _state.update { current ->
                    current.copy(
                        lines = emptyList(),
                        visibleLines = emptyList(),
                        search = current.search.copy(
                            resultStatus = resultStatus(current.search.query, emptyList()),
                        ),
                        errorMessage = null,
                    )
                }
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

    private suspend fun fetchLogs() {
        try {
            val content = repository.read()
            val lines = if (content.isBlank()) emptyList() else parseLogContent(content)
            _state.update { current ->
                val visible = filterLogLines(lines, current.search.query, current.selectedLevel)
                current.copy(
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
            _state.update { it.copy(isLoading = false, isRefreshing = false) }
            throw error
        } catch (error: Throwable) {
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = error.message ?: "Failed to read ${LogRepository.DEFAULT_LOG_PATH}",
                )
            }
        }
    }

    private fun launchNow(block: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { block() }
    }

    private fun resultStatus(query: String, visible: List<LogLine>): SearchResultStatus = when {
        query.isEmpty() -> SearchResultStatus.Default
        visible.isEmpty() -> SearchResultStatus.Empty
        else -> SearchResultStatus.Results
    }
}
