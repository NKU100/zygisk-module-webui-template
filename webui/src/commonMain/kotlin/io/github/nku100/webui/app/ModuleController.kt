package io.github.nku100.webui.app

import androidx.compose.runtime.Immutable
import io.github.nku100.webui.data.ConfigConflict
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.data.ModuleRepository
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.data.mergeEdits
import io.github.nku100.webui.data.withTargetPackageEnabled
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.RootImplementation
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
import kotlinx.coroutines.withTimeoutOrNull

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
) {
    val status: ModuleStatus
        get() = when {
            !hasLoaded -> ModuleStatus.Checking
            rootEnvironment?.available != true -> ModuleStatus.RootRequired
            !configReady -> ModuleStatus.ConfigError
            config.enabled -> ModuleStatus.Enabled
            else -> ModuleStatus.Disabled
        }
}

enum class ModuleStatus { Checking, RootRequired, ConfigError, Enabled, Disabled }

class ModuleController(
    private val configRepository: ConfigRepository,
    private val moduleRepository: ModuleRepository,
    private val rootEnvironment: suspend () -> RootEnvironment,
    private val toast: (String) -> Unit,
    private val scope: CoroutineScope,
    private val updateDescription: suspend (ModuleConfig?) -> Unit = {},
    private val notifyConflict: suspend () -> Unit = { toast("Configuration changed elsewhere. Review your changes and try again.") },
) {
    private val _state = MutableStateFlow(ModuleState())
    val state: StateFlow<ModuleState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private val configMutex = Mutex()
    private val channelMutex = Mutex()

    fun load() {
        if (!loadMutex.tryLock()) return
        launchNow {
            try {
                _state.update { it.copy(isLoading = true, isRefreshing = it.hasLoaded, loadError = null) }
                val (environment, configError, metadataError) = coroutineScope {
                    val root = async(start = CoroutineStart.UNDISPATCHED) { loadPart { rootEnvironment() } }
                    val metadata = async(start = CoroutineStart.UNDISPATCHED) {
                        loadMetadata { root.await().value?.available == true }
                    }
                    val configError = loadConfig {
                        // On first load the card stays in Checking. Only refreshes can expose a stale grant.
                        if (_state.value.hasLoaded) root.await().value ?: RootEnvironment() else null
                    }
                    Triple(root.await(), configError, metadata.await())
                }
                val errors = buildList {
                    environment.error?.let { add("Failed to inspect root environment: $it") }
                    configError?.let { add("Failed to load config: $it") }
                    metadataError?.let { add("Failed to read module metadata: $it") }
                }
                _state.update {
                    it.copy(
                        rootEnvironment = environment.value ?: RootEnvironment(),
                        isLoading = false,
                        isRefreshing = false,
                        hasLoaded = true,
                        loadError = errors.takeIf { it.isNotEmpty() }?.joinToString("\n"),
                    )
                }
                syncDescription()
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(isLoading = false, isRefreshing = false) }
                throw cancelled
            } finally {
                loadMutex.unlock()
            }
        }
    }

    private fun syncDescription() {
        // A slow root probe or another queued edit may have overtaken the original read.
        // Take the confirmed state under the same lock as writes, never the optimistic preview.
        launchNow {
            configMutex.withLock {
                val state = _state.value
                val root = state.rootEnvironment ?: return@withLock
                if (!root.available || root.implementation == RootImplementation.MAGISK) return@withLock
                // A manager without overrides must not prevent edits or turn a save into a failure.
                withTimeoutOrNull(2_000) {
                    loadPart { updateDescription(state.config.takeIf { state.configReady }) }
                }
            }
        }
    }

    // Read and publish the channel under its writer's lock, independently of config edits.
    private suspend fun loadMetadata(hasRoot: suspend () -> Boolean): String? = channelMutex.withLock {
        val result = loadPart { moduleRepository.read() }
        // Only reuse display fields on a transient failure. A stale URL must not enable channel edits.
        val metadata = result.value ?: if (_state.value.hasLoaded && hasRoot() &&
            loadPart { moduleRepository.exists() }.value == true
        ) {
            _state.value.moduleMetadata.copy(updateJson = "", updateChannel = null)
        } else {
            ModuleMetadata()
        }
        publishMetadata(metadata)
        result.error
    }

    private fun publishMetadata(metadata: ModuleMetadata) {
        _state.update {
            it.copy(
                moduleMetadata = metadata,
                updateChannel = metadata.updateChannel ?: UpdateChannel.STABLE,
                updateChannelVisible = metadata.updateChannelVisible,
            )
        }
    }

    private suspend fun loadConfig(root: suspend () -> RootEnvironment?): String? = configMutex.withLock {
        val result = loadPart { configRepository.load() }
        val loaded = result.value
        val environment = root()
        _state.update { current ->
            current.copy(
                rootEnvironment = environment,
                config = loaded ?: current.config,
                configReady = loaded != null,
                themeMode = loaded?.let(::resolveThemeMode) ?: current.themeMode,
            )
        }
        result.error
    }

    fun setEnabled(enabled: Boolean) = updateConfig { copy(enabled = enabled) }

    fun setThemeMode(mode: ThemeMode) = updateConfig { copy(themeMode = mode.name) }

    fun setEnableMonet(enabled: Boolean) = updateConfig { copy(enableMonet = enabled) }

    fun setPageScale(scale: Float) = updateConfig { copy(pageScale = normalizePageScale(scale)) }

    fun setNavigationBadgeEnabled(enabled: Boolean) =
        updateConfig { copy(enableNavigationBadge = enabled) }

    fun setEnableBlur(enabled: Boolean) = updateConfig { copy(enableBlur = enabled) }

    fun setEnableFloatingBottomBar(enabled: Boolean) =
        updateConfig { copy(enableFloatingBottomBar = enabled) }

    fun toggleTargetPackage(packageName: String, enabled: Boolean) =
        updateConfig { withTargetPackageEnabled(packageName, enabled) }

    private fun updateConfig(edit: ModuleConfig.() -> ModuleConfig) {
        launchNow { persistConfigNow(transform = edit) }
    }

    fun changePackageSettings(packageName: String, edit: PackageSettings.() -> PackageSettings) =
        updateConfig { withPackageEdit(packageName, edit) }

    suspend fun savePackageSettings(
        packageName: String,
        before: PackageSettings,
        requested: PackageSettings,
        inlineConflict: Boolean = false,
    ): Boolean = persistConfigNow(inlineConflict) { config ->
        config.withPackageEdit(packageName) { mergeEdits(before, requested) }
    }

    private fun ModuleConfig.withPackageEdit(
        packageName: String,
        edit: PackageSettings.() -> PackageSettings,
    ): ModuleConfig {
        val current = packageSettings[packageName] ?: PackageSettings()
        val next = current.edit()
        return if (next == current) this else copy(packageSettings = packageSettings + (packageName to next))
    }

    fun setUpdateChannel(channel: UpdateChannel) {
        launchNow {
            channelMutex.withLock {
                val previous = _state.value.updateChannel
                if (!_state.value.updateChannelVisible || previous == channel) return@withLock
                _state.update { it.copy(updateChannel = channel) }
                try {
                    publishMetadata(moduleRepository.setUpdateChannel(channel))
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

    fun refreshRoot() = load()

    fun packageSettings(packageName: String): PackageSettings =
        _state.value.config.packageSettings[packageName] ?: PackageSettings()

    private suspend fun persistConfigNow(
        inlineConflict: Boolean = false,
        transform: (ModuleConfig) -> ModuleConfig,
    ): Boolean {
        // A failed read leaves display defaults in memory. Never write them back as a full config.
        if (!_state.value.configReady) {
            toast("Cannot save changes until the configuration is loaded.")
            return false
        }
        val committed = configMutex.withLock {
            val state = _state.value
            if (!state.configReady) return@withLock false
            var confirmed = state.config
            try {
                // The local preview may be older than a change already accepted on disk.
                try {
                    publishConfig(transform(confirmed))
                } catch (_: ConfigConflict) {
                    // Only the fresh snapshot below can establish a conflict.
                }
                val saved = configRepository.update { latest ->
                    confirmed = latest
                    transform(latest)
                }
                publishConfig(saved)
                true
            } catch (error: CancellationException) {
                publishConfig(confirmed)
                throw error
            } catch (conflict: ConfigConflict) {
                publishConfig(confirmed)
                if (!inlineConflict || conflict.contended) notifyConflict()
                false
            } catch (error: Throwable) {
                publishConfig(confirmed)
                toast("Failed to save config: ${error.message ?: "unknown error"}")
                false
            }
        }
        if (committed) syncDescription()
        return committed
    }

    private fun publishConfig(config: ModuleConfig) {
        _state.update { it.copy(config = config, themeMode = resolveThemeMode(config)) }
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
