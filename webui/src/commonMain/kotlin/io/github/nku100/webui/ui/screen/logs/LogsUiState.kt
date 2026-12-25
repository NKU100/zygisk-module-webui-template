package io.github.nku100.webui.ui.screen.logs

import io.github.nku100.webui.app.LogsState
import io.github.nku100.webui.data.LogPage

typealias LogsUiState = LogsState

data class LogsActions(
    val onRefresh: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onSelectPage: (LogPage) -> Unit = {},
    val onQueryChanged: (String) -> Unit = {},
    val onSelectLevel: (LogLevel?) -> Unit = {},
    val onClearSearch: () -> Unit = {},
)
