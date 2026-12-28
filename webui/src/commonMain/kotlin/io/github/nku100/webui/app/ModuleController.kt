package io.github.nku100.webui.app

import androidx.compose.runtime.Immutable
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.data.ModuleRepository
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.data.withTargetPackageEnabled
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.ui.screen.settings.UpdateChannel
import io.github.nku100.webui.ui.theme.ThemeMode
import io.github.nku100.webui.ui.theme.normalizePageScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class ModuleState(
    val config: ModuleConfig = ModuleConfig(),
    val configReady: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val updateChannelVisible: Boolean = false,
    val rootEnvironment: RootEnvironment? = null,
    val moduleMetadata: ModuleMetadata = ModuleMetadata(),
    val isLoading: Boolean = true,
    val hasLoaded: Boolean = false,
    val isRefreshing: Boolean = false,
    val loadError: String? = null,
)

class ModuleController(
    private val configRepository: ConfigRepository,
    private val moduleRepository: ModuleRepository,
    private val rootEnvironment: suspend () -> RootEnvironment,
    private val toast: (String) -> Unit,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ModuleState())
    val state: StateFlow<ModuleState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private val configMutex = Mutex()
    private val channelMutex = Mutex()

    fun load() {
        launchNow {
            loadMutex.withLock {
                _state.update { it.copy(isLoading = true, configReady = false, loadError = null) }
                val errors = mutableListOf<String>()

                val (environmentResult, configError, metadataResult) = coroutineScope {
                    val environment = async(start = CoroutineStart.UNDISPATCHED) {
                        loadPart { rootEnvironment() }
                    }
                    val config = async(start = CoroutineStart.UNDISPATCHED) {
                        loadConfig()
                    }
                    val metadata = async(start = CoroutineStart.UNDISPATCHED) {
                        loadPart { moduleRepository.read() }
                    }
                    Triple(environment.await(), config.await(), metadata.await())
                }

                environmentResult.error?.let {
                    errors += "Failed to inspect root environment: $it"
                }
                configError?.let {
                    errors += "Failed to load config: $it"
                }
                metadataResult.error?.let {
                    errors += "Failed to read module metadata: $it"
                }

                _state.update { current ->
                    val nextMetadata = metadataResult.value ?: current.moduleMetadata
                    current.copy(
                        updateChannel = metadataResult.value?.updateChannel ?: current.updateChannel,
                        updateChannelVisible = metadataResult.value?.updateChannelVisible
                            ?: current.updateChannelVisible,
                        rootEnvironment = environmentResult.value ?: RootEnvironment(),
                        moduleMetadata = nextMetadata,
                        isLoading = false,
                        hasLoaded = true,
                        loadError = errors.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                    )
                }
                errors.forEach(toast)
            }
        }
    }

    private suspend fun loadConfig(): String? = configMutex.withLock {
        val result = loadPart { configRepository.load() }
        result.value?.let { loaded ->
            _state.update {
                it.copy(config = loaded, themeMode = resolveThemeMode(loaded), configReady = true)
            }
        }
        result.error
    }

    fun setEnabled(enabled: Boolean) = persistConfig { it.copy(enabled = enabled) }

    fun setThemeMode(mode: ThemeMode) = persistConfig { it.copy(themeMode = mode.name) }

    fun setEnableMonet(enabled: Boolean) = persistConfig { it.copy(enableMonet = enabled) }

    fun setPageScale(scale: Float) =
        persistConfig { it.copy(pageScale = normalizePageScale(scale)) }

    fun setNavigationBadgeEnabled(enabled: Boolean) =
        persistConfig { it.copy(enableNavigationBadge = enabled) }

    fun setEnableBlur(enabled: Boolean) = persistConfig { it.copy(enableBlur = enabled) }

    fun setEnableFloatingBottomBar(enabled: Boolean) =
        persistConfig { it.copy(enableFloatingBottomBar = enabled) }

    fun setEnableFloatingBottomBarBlur(enabled: Boolean) =
        persistConfig { it.copy(enableFloatingBottomBarBlur = enabled) }

    fun toggleTargetPackage(packageName: String, enabled: Boolean) =
        persistConfig { it.withTargetPackageEnabled(packageName, enabled) }

    fun savePackageSettings(packageName: String, settings: PackageSettings) =
        persistConfig { config ->
            config.copy(packageSettings = config.packageSettings + (packageName to settings))
        }

    fun setUpdateChannel(channel: UpdateChannel) {
        launchNow {
            channelMutex.withLock {
                val previous = _state.value.updateChannel
                if (!_state.value.updateChannelVisible || previous == channel) return@withLock
                _state.update { it.copy(updateChannel = channel) }
                try {
                    moduleRepository.setUpdateChannel(channel)
                    _state.update { current ->
                        current.copy(
                            moduleMetadata = current.moduleMetadata.copy(updateChannel = channel),
                        )
                    }
                } catch (error: CancellationException) {
                    _state.update { it.copy(updateChannel = previous) }
                    throw error
                } catch (error: Throwable) {
                    _state.update { it.copy(updateChannel = previous) }
                    toast("Failed to update channel: ${error.message ?: "unknown error"}")
                }
            }
        }
    }

    fun refreshRoot() {
        val current = _state.value
        if (!current.configReady) {
            if (!current.isLoading) load()
            return
        }
        launchNow {
            _state.update { it.copy(isRefreshing = true, loadError = null) }
            try {
                val environment = rootEnvironment()
                _state.update {
                    it.copy(
                        rootEnvironment = environment,
                        isRefreshing = false,
                    )
                }
            } catch (error: CancellationException) {
                _state.update { it.copy(isRefreshing = false) }
                throw error
            } catch (error: Throwable) {
                val message = "Failed to inspect root environment: ${error.message ?: "unknown error"}"
                _state.update {
                    it.copy(
                        rootEnvironment = RootEnvironment(),
                        isRefreshing = false,
                        loadError = message,
                    )
                }
                toast(message)
            }
        }
    }

    fun packageSettings(packageName: String): PackageSettings =
        _state.value.config.packageSettings[packageName] ?: PackageSettings()

    private fun persistConfig(transform: (ModuleConfig) -> ModuleConfig) {
        launchNow {
            persistConfigNow(transform)
        }
    }

    private suspend fun persistConfigNow(transform: (ModuleConfig) -> ModuleConfig): Boolean {
        // A failed read leaves display defaults in memory. Never write them back as a full config.
        if (!_state.value.configReady) {
            toast("Cannot save changes until the configuration is loaded.")
            return false
        }
        return configMutex.withLock {
            val current = _state.value
            if (!current.configReady) return@withLock false
            val previous = current.config
            val next = transform(previous)
            if (next == previous) return@withLock true
            _state.update {
                it.copy(config = next, themeMode = resolveThemeMode(next))
            }
            try {
                configRepository.save(next)
                true
            } catch (error: CancellationException) {
                restoreConfig(previous)
                throw error
            } catch (error: Throwable) {
                restoreConfig(previous)
                toast("Failed to save config: ${error.message ?: "unknown error"}")
                false
            }
        }
    }

    private fun restoreConfig(previous: ModuleConfig) {
        _state.update {
            it.copy(config = previous, themeMode = resolveThemeMode(previous))
        }
    }

    private fun launchNow(block: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { block() }
    }
}

private data class LoadPartResult<T>(
    val value: T? = null,
    val error: String? = null,
)

private suspend fun <T> loadPart(block: suspend () -> T): LoadPartResult<T> =
    try {
        LoadPartResult(value = block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        LoadPartResult(error = error.message ?: "unknown error")
    }

internal fun resolveThemeMode(config: ModuleConfig): ThemeMode =
    ThemeMode.entries.find { it.name == config.themeMode } ?: ThemeMode.FOLLOW_SYSTEM
