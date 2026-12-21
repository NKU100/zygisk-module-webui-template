package io.github.nku100.webui.ui.screen.logs

import io.github.nku100.webui.app.LogsState

typealias LogsUiState = LogsState

data class LogsActions(
    val onRefresh: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onQueryChanged: (String) -> Unit = {},
    val onSelectLevel: (LogLevel?) -> Unit = {},
    val onClearSearch: () -> Unit = {},
)
