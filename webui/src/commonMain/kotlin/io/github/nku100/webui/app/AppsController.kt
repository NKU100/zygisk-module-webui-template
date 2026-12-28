package io.github.nku100.webui.app

import androidx.compose.runtime.Immutable
import io.github.nku100.webui.data.PackageRepository
import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.ui.component.SearchDomainState
import io.github.nku100.webui.ui.component.SearchResultStatus
import io.github.nku100.webui.ui.component.cleared
import io.github.nku100.webui.ui.component.withQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AppsState(
    val packageListFailed: Boolean = false,
    val packages: List<PackageInfo> = emptyList(),
    val visiblePackages: List<PackageInfo> = emptyList(),
    val targetPackages: Set<String> = emptySet(),
    val configuredPackages: Set<String> = emptySet(),
    val loading: Boolean = true,
    val hasLoaded: Boolean = false,
    val isRefreshing: Boolean = false,
    val showSystemApps: Boolean = false,
    val sortConfig: AppSortConfig = AppSortConfig(),
    val search: SearchDomainState = SearchDomainState(),
    val searchResults: List<PackageInfo> = emptyList(),
) {
    // PackageRepository rejects empty inventories and returns one entry per package name.
    val installedTargetCount: Int?
        get() = if (packages.isEmpty()) null else packages.count { it.packageName in targetPackages }
}

enum class AppSortType {
    NAME,
    PACKAGE_NAME,
}

data class AppSortConfig(
    val sortType: AppSortType = AppSortType.NAME,
    val reversed: Boolean = false,
) {
    fun withType(type: AppSortType): AppSortConfig = copy(sortType = type)
    fun toggleReversed(): AppSortConfig = copy(reversed = !reversed)
}

class AppsController(
    private val packages: PackageRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(AppsState())
    val state: StateFlow<AppsState> = _state.asStateFlow()

    fun load() {
        launchNow {
            _state.update { it.copy(loading = true) }
            fetchPackages()
        }
    }

    fun refresh() {
        launchNow {
            if (_state.value.isRefreshing) return@launchNow
            _state.update { it.copy(isRefreshing = true) }
            fetchPackages()
        }
    }

    fun toggleShowSystemApps() {
        _state.update { current ->
            deriveState(
                current.copy(showSystemApps = !current.showSystemApps),
                current.targetPackages,
                current.configuredPackages,
            )
        }
    }

    fun updateSortConfig(config: AppSortConfig) {
        _state.update { current ->
            if (current.sortConfig == config) {
                current
            } else {
                deriveState(
                    current.copy(sortConfig = config),
                    current.targetPackages,
                    current.configuredPackages,
                    resort = true,
                )
            }
        }
    }

    fun onQueryChanged(query: String) {
        _state.update { current ->
            deriveState(
                current.copy(search = current.search.withQuery(query)),
                current.targetPackages,
                current.configuredPackages,
            )
        }
    }

    fun clearSearch() {
        _state.update { current ->
            deriveState(
                current.copy(search = current.search.cleared()),
                current.targetPackages,
                current.configuredPackages,
            )
        }
    }

    fun updateTargetPackages(targetPackages: Collection<String>) {
        updateProfilePackages(targetPackages, _state.value.configuredPackages)
    }

    fun updateConfiguredPackages(configuredPackages: Collection<String>) {
        updateProfilePackages(_state.value.targetPackages, configuredPackages)
    }

    fun updateProfilePackages(
        targetPackages: Collection<String>,
        configuredPackages: Collection<String>,
    ) {
        val targets = targetPackages.toSet()
        val configured = configuredPackages.toSet()
        _state.update { current ->
            if (current.targetPackages == targets && current.configuredPackages == configured) {
                current
            } else {
                deriveState(current, targets, configured, resort = true)
            }
        }
    }

    fun findPackage(packageName: String): PackageInfo? =
        _state.value.packages.firstOrNull { it.packageName == packageName }

    private suspend fun fetchPackages() {
        try {
            val loaded = packages.listPackages()
            _state.update { current ->
                val sorted = sortPackages(
                    loaded,
                    current.targetPackages,
                    current.sortConfig,
                    current.configuredPackages,
                )
                deriveState(
                    current.copy(
                        packages = sorted,
                        packageListFailed = false,
                        loading = false,
                        hasLoaded = true,
                        isRefreshing = false,
                    ),
                    current.targetPackages,
                    current.configuredPackages,
                )
            }
        } catch (error: CancellationException) {
            _state.update { it.copy(loading = false, isRefreshing = false) }
            throw error
        } catch (_: Throwable) {
            _state.update {
                it.copy(
                    packageListFailed = true,
                    loading = false,
                    hasLoaded = true,
                    isRefreshing = false,
                )
            }
        }
    }

    private fun deriveState(
        state: AppsState,
        targets: Set<String>,
        configured: Set<String>,
        resort: Boolean = false,
    ): AppsState {
        val sortedPackages = if (resort) {
            sortPackages(state.packages, targets, state.sortConfig, configured)
        } else {
            state.packages
        }
        val visible = filterDisplayPackages(sortedPackages, state.showSystemApps, targets, configured)
        val query = state.search.query
        val results = if (query.isEmpty()) {
            emptyList()
        } else {
            searchPackages(visible, query, targets, state.sortConfig, configured)
        }
        val search = if (query.isEmpty()) {
            state.search.cleared()
        } else {
            state.search.copy(
                resultStatus = if (results.isEmpty()) {
                    SearchResultStatus.Empty
                } else {
                    SearchResultStatus.Results
                },
            )
        }
        return state.copy(
            packages = sortedPackages,
            visiblePackages = visible,
            targetPackages = targets,
            configuredPackages = configured,
            search = search,
            searchResults = results,
        )
    }

    private fun launchNow(block: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { block() }
    }
}

internal fun filterDisplayPackages(
    packages: List<PackageInfo>,
    showSystemApps: Boolean,
    targetPackages: Set<String>,
    configuredPackages: Set<String> = emptySet(),
): List<PackageInfo> = if (showSystemApps) {
    packages
} else {
    packages.filter {
        !it.isSystemApp || it.packageName in targetPackages || it.packageName in configuredPackages
    }
}

internal fun sortPackages(
    packages: List<PackageInfo>,
    targetPackages: Set<String>,
    sortConfig: AppSortConfig = AppSortConfig(),
    configuredPackages: Set<String> = emptySet(),
): List<PackageInfo> {
    val sortComparator = when (sortConfig.sortType) {
        AppSortType.NAME -> compareBy<PackageInfo> { it.label.lowercase() }
            .thenBy { it.packageName.lowercase() }
        AppSortType.PACKAGE_NAME -> compareBy<PackageInfo> { it.packageName.lowercase() }
            .thenBy { it.label.lowercase() }
    }
    val orderedComparator = if (sortConfig.reversed) sortComparator.reversed() else sortComparator
    return packages.sortedWith(
        compareBy<PackageInfo> {
            when {
                it.packageName in targetPackages -> 0
                it.packageName in configuredPackages -> 1
                else -> 2
            }
        }
            .then(orderedComparator)
    )
}

internal fun searchPackages(
    packages: List<PackageInfo>,
    query: String,
    targetPackages: Set<String>,
    sortConfig: AppSortConfig = AppSortConfig(),
    configuredPackages: Set<String> = emptySet(),
): List<PackageInfo> {
    val filtered = packages.filter {
        it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
    }
    return sortPackages(filtered, targetPackages, sortConfig, configuredPackages)
}
