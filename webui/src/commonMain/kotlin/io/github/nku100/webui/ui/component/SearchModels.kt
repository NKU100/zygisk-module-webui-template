package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Immutable

enum class SearchResultStatus {
    Default,
    Loading,
    Results,
    Empty,
}

@Immutable
data class SearchDomainState(
    val query: String = "",
    val resultStatus: SearchResultStatus = SearchResultStatus.Default,
)

fun SearchDomainState.withQuery(query: String): SearchDomainState =
    if (query == this.query) {
        this
    } else {
        copy(
            query = query,
            resultStatus = if (query.isEmpty()) SearchResultStatus.Default else SearchResultStatus.Loading,
        )
    }

fun SearchDomainState.cleared(): SearchDomainState = SearchDomainState()
