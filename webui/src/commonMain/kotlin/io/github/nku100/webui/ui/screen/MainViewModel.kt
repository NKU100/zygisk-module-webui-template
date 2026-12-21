package io.github.nku100.webui.ui.screen

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.data.withNormalizedTargetPackages
import io.github.nku100.webui.data.withTargetPackageEnabled
import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.platform.PlatformBridge
import io.github.nku100.webui.platform.RootAccess
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.awaitNextFrame
import io.github.nku100.webui.platform.hasPlatformApi
import io.github.nku100.webui.ui.component.SearchStatus
import io.github.nku100.webui.ui.theme.ThemeMode
import io.github.nku100.webui.ui.theme.normalizePageScale
import io.github.nku100.webui.ui.screen.settings.UpdateChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class MainUiState(
    val rootEnvironment: RootEnvironment? = null,
    val packageListFailed: Boolean = false,
    val config: ModuleConfig = ModuleConfig(),
    val packages: List<PackageInfo> = emptyList(),
    val isLoading: Boolean = true,
    val hasLoaded: Boolean = false,
    val isRefreshing: Boolean = false,
    val showSystemApps: Boolean = false,
    val appsSearchStatus: SearchStatus = SearchStatus(label = "Search apps..."),
    val searchResults: List<PackageInfo> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val updateChannelVisible: Boolean = false,
    // Dynamic metadata read from module.prop at runtime
    val moduleName: String = "",
    val moduleVersion: String = "",
    val moduleAuthor: String = "",
)

internal fun MainUiState.beginFetch(): MainUiState =
    copy(isLoading = true)

@OptIn(FlowPreview::class)
class MainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val searchQuery = MutableStateFlow("")

    init {
        // Launch search query collector with debounce, mirroring KSU's launchSearchQueryCollector
        viewModelScope.launch {
            searchQuery.debounce(300.milliseconds).collect { applySearchText(it) }
        }

        // Auto-load data on init
        viewModelScope.launch {
            if (hasPlatformApi()) {
                fetchData()
            } else {
                loadMockData()
            }
        }
    }

    private suspend fun fetchData() {
        _uiState.update { it.beginFetch() }
        try {
            val environment = RootAccess.environment()
            _uiState.update { it.copy(rootEnvironment = environment) }
            check(environment.available) { "Root access unavailable" }
            val config = ConfigRepository.load()
            val rawPackages = PlatformBridge.listPackages()
            val targets = config.targetPackages.toSet()
            val packages = withContext(Dispatchers.Default) { sortPackages(rawPackages, targets) }
            val prop = readModuleProp()
            val channel = prop["updateJson"]?.let { url ->
                when {
                    url.contains(STABLE_PATH) -> UpdateChannel.STABLE
                    url.contains(BETA_PATH) -> UpdateChannel.BETA
                    else -> null
                }
            }
            _uiState.update {
                it.copy(
                    config = config,
                    packages = packages,
                    packageListFailed = false,
                    isLoading = false,
                    hasLoaded = true,
                    themeMode = resolveThemeMode(config),
                    updateChannel = channel ?: UpdateChannel.STABLE,
                    updateChannelVisible = channel != null,
                    moduleName = prop["name"].orEmpty(),
                    moduleVersion = prop["version"].orEmpty(),
                    moduleAuthor = prop["author"].orEmpty(),
                )
            }
            // Re-apply active search after data loads so results are not stale
            val currentSearch = searchQuery.value
            if (currentSearch.isNotEmpty()) {
                applySearchText(currentSearch)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, hasLoaded = true,
                rootEnvironment = it.rootEnvironment ?: RootEnvironment(), packages = emptyList(),
                searchResults = emptyList(), packageListFailed = true) }
        }
    }

    fun refresh(): Job = viewModelScope.launch {
        _uiState.update { it.copy(isRefreshing = true) }
        awaitNextFrame()
        try { fetchData() } finally {
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private fun loadMockData() {
        val targets = setOf("com.example.app", "com.android.chrome", "org.telegram.messenger")
        val rawPackages = listOf(
            PackageInfo(packageName = "com.android.chrome", label = "Chrome"),
            PackageInfo(packageName = "org.telegram.messenger", label = "Telegram"),
            PackageInfo(packageName = "com.example.app", label = "Example App"),
            PackageInfo(packageName = "com.whatsapp", label = "WhatsApp"),
            PackageInfo(packageName = "com.spotify.music", label = "Spotify"),
            PackageInfo(packageName = "com.instagram.android", label = "Instagram"),
            PackageInfo(packageName = "com.twitter.android", label = "X (Twitter)"),
            PackageInfo(packageName = "com.android.settings", label = "Settings", isSystemApp = true),
            PackageInfo(packageName = "com.android.systemui", label = "System UI", isSystemApp = true),
        )
        _uiState.update {
            it.copy(
                config = ModuleConfig(
                    targetPackages = targets.toList(),
                    enabled = true,
                    enableFloatingBottomBar = true,
                ),
                packages = sortPackages(rawPackages, targets),
                isLoading = false,
                hasLoaded = true,
                moduleName = ModuleInfo.PREVIEW_MODULE_NAME,
                moduleVersion = "v0.0.0-dev",
                moduleAuthor = ModuleInfo.PREVIEW_MODULE_AUTHOR,
            )
        }
    }

    private fun saveConfig(newConfig: ModuleConfig) {
        val normalizedConfig = newConfig.withNormalizedTargetPackages()
        _uiState.update { it.copy(config = normalizedConfig, themeMode = resolveThemeMode(normalizedConfig)) }
        viewModelScope.launch {
            try {
                ConfigRepository.save(normalizedConfig)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformBridge.toast("Failed to save config: ${e.message}")
            }
        }
    }

    fun setEnabled(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enabled = enabled))

    fun setThemeMode(mode: ThemeMode) =
        saveConfig(_uiState.value.config.copy(themeMode = mode.name))

    fun setEnableMonet(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enableMonet = enabled))

    fun setPageScale(scale: Float) =
        saveConfig(_uiState.value.config.copy(pageScale = normalizePageScale(scale)))

    fun setNavigationBadgeEnabled(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enableNavigationBadge = enabled))

    fun setEnableBlur(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enableBlur = enabled))

    fun setEnableFloatingBottomBar(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enableFloatingBottomBar = enabled))

    fun setEnableFloatingBottomBarBlur(enabled: Boolean) =
        saveConfig(_uiState.value.config.copy(enableFloatingBottomBarBlur = enabled))

    fun setUpdateChannel(channel: UpdateChannel) {
        _uiState.update { it.copy(updateChannel = channel) }
        viewModelScope.launch { writeUpdateChannelToProp(channel) }
    }

    /**
     * Read and parse module.prop into a key-value map.
     * Each line is expected to be in `key=value` format.
     */
    private suspend fun readModuleProp(): Map<String, String> {
        return try {
            PlatformBridge.readFile(ModuleInfo.MODULE_PROP_PATH)
                .lines()
                .filter { '=' in it }
                .associate { line ->
                    val key = line.substringBefore('=').trim()
                    val value = line.substringAfter('=').trim()
                    key to value
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Rewrite the updateJson line in module.prop by swapping the release path segment.
     * Stable ↔ Beta is a simple text replacement of the path portion.
     */
    private suspend fun writeUpdateChannelToProp(channel: UpdateChannel) {
        try {
            val content = PlatformBridge.readFile(ModuleInfo.MODULE_PROP_PATH)
            if (content.isBlank()) return
            val (from, to) = when (channel) {
                UpdateChannel.STABLE -> BETA_PATH to STABLE_PATH
                UpdateChannel.BETA -> STABLE_PATH to BETA_PATH
            }
            val newContent = content.lines().joinToString("\n") { line ->
                if (line.startsWith("updateJson=")) line.replace(from, to) else line
            }
            PlatformBridge.writeFile(ModuleInfo.MODULE_PROP_PATH, newContent)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { /* best-effort */ }
    }

    companion object {
        private const val STABLE_PATH = "/releases/latest/download/"
        private const val BETA_PATH = "/releases/download/ci/"
    }

    fun toggleTargetPackage(packageName: String, enabled: Boolean) {
        val newConfig = _uiState.value.config.withTargetPackageEnabled(packageName, enabled)
        // Don't re-sort here — mirrors KSU behavior where sort order updates on next refresh,
        // preventing the list from jumping while user is on the AppProfile page.
        _uiState.update { it.copy(config = newConfig, themeMode = resolveThemeMode(newConfig)) }
        viewModelScope.launch {
            try {
                ConfigRepository.save(newConfig)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformBridge.toast("Failed to save config: ${e.message}")
            }
        }
    }

    fun savePackageSettings(packageName: String, settings: PackageSettings) {
        val config = _uiState.value.config
        val newMap = config.packageSettings + (packageName to settings)
        saveConfig(config.copy(packageSettings = newMap))
    }

    fun getPackageSettings(packageName: String): PackageSettings =
        _uiState.value.config.packageSettings[packageName] ?: PackageSettings()

    fun toggleShowSystemApps(): Job {
        val newValue = !_uiState.value.showSystemApps
        _uiState.update { it.copy(showSystemApps = newValue) }
        // Re-apply search with new filter setting
        return viewModelScope.launch {
            applySearchText(_uiState.value.appsSearchStatus.searchText)
        }
    }

    fun updateSearchStatus(status: SearchStatus) {
        val previous = _uiState.value.appsSearchStatus
        _uiState.update { it.copy(appsSearchStatus = status) }
        if (previous.searchText != status.searchText) {
            searchQuery.value = status.searchText
        }
    }

    private suspend fun applySearchText(text: String) {
        // Set LOAD status while computing
        _uiState.update {
            it.copy(
                appsSearchStatus = it.appsSearchStatus.copy(
                    resultStatus = searchLoadingStatusFor(text)
                )
            )
        }

        if (text.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    appsSearchStatus = it.appsSearchStatus.copy(
                        resultStatus = SearchStatus.ResultStatus.DEFAULT
                    )
                )
            }
            return
        }

        val state = _uiState.value
        val targets = state.config.targetPackages.toSet()
        val sourceList = if (state.showSystemApps) state.packages
                         else state.packages.filter { !it.isSystemApp || it.packageName in targets }

        val result = withContext(Dispatchers.Default) {
            val filtered = sourceList.filter {
                it.label.contains(text, ignoreCase = true) ||
                    it.packageName.contains(text, ignoreCase = true)
            }
            sortPackages(filtered, targets)
        }

        _uiState.update {
            it.copy(
                searchResults = result,
                appsSearchStatus = it.appsSearchStatus.copy(
                    resultStatus = if (result.isEmpty()) SearchStatus.ResultStatus.EMPTY
                                   else SearchStatus.ResultStatus.SHOW
                )
            )
        }
    }

    private fun resolveThemeMode(config: ModuleConfig): ThemeMode =
        ThemeMode.entries.find { it.name == config.themeMode } ?: ThemeMode.FOLLOW_SYSTEM

    private fun searchLoadingStatusFor(text: String): SearchStatus.ResultStatus =
        if (text.isEmpty()) SearchStatus.ResultStatus.DEFAULT
        else SearchStatus.ResultStatus.LOAD

    /** Sort packages: targeted first (0), others last (1); within each group, sort by label. */
    private fun sortPackages(list: List<PackageInfo>, targetPackages: Set<String>): List<PackageInfo> =
        list.sortedWith(
            compareBy<PackageInfo> { if (it.packageName in targetPackages) 0 else 1 }
                .thenBy { it.label.lowercase() }
        )
}
