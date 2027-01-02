package io.github.nku100.webui.app

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.data.ModuleRepository
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.data.TestConfigFileStore
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.RootImplementation
import io.github.nku100.webui.ui.screen.settings.UpdateChannel
import io.github.nku100.webui.ui.theme.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleControllerTest {
    private class FakeFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failWrites: Boolean = false,
        val writeGate: CompletableDeferred<Unit>? = null,
        var readGate: CompletableDeferred<Unit>? = null,
        var failModuleRead: Boolean = false,
    ) : TestConfigFileStore() {
        override suspend fun exists(path: String): Boolean = path in files

        override suspend fun read(path: String): String {
            if (path == ModuleInfo.CONFIG_PATH) readGate?.await()
            if (path == ModuleInfo.MODULE_PROP_PATH && failModuleRead) error("module.prop unavailable")
            return files[path] ?: error("Missing file: $path")
        }

        override suspend fun write(path: String, content: String) {
            writeGate?.await()
            if (failWrites) error("write failed")
            files[path] = content
        }
    }

    private val moduleProp = """
        name=Sample Module
        version=v1.0.0
        author=Sample Author
        updateJson=https://github.com/example/sample/releases/latest/download/update.json
    """.trimIndent()

    @Test
    fun descriptionUsesConfirmedTargetsAndRefreshesEvenWithoutEdits() = runBlocking {
        val files = FakeFileStore(mutableMapOf(
            ModuleInfo.MODULE_PROP_PATH to moduleProp,
            ModuleInfo.CONFIG_PATH to """{"targetPackages":["a","a"]}""",
        ))
        val descriptions = mutableListOf<ModuleConfig?>()
        val controller = ModuleController(
            ConfigRepository(files), ModuleRepository(files),
            { RootEnvironment(true, RootImplementation.KERNEL_SU) }, {}, this,
            updateDescription = { descriptions += it },
        )
        controller.load()
        val original = ModuleConfig(targetPackages = listOf("a"))
        assertEquals(listOf<ModuleConfig?>(original), descriptions)
        files.failWrites = true
        controller.toggleTargetPackage("b", true)
        assertEquals(listOf<ModuleConfig?>(original), descriptions, "Failed saves must not publish the preview")
        files.failWrites = false
        controller.toggleTargetPackage("b", true)
        controller.setEnabled(false)
        val selected = original.copy(targetPackages = listOf("a", "b"))
        val disabled = selected.copy(enabled = false)
        controller.refreshRoot()
        assertEquals(listOf<ModuleConfig?>(original, selected, disabled, disabled), descriptions)
    }

    @Test
    fun descriptionDistinguishesUnreadableConfigurationFromMissingRootAndDefaults() = runBlocking {
        val files = FakeFileStore(mutableMapOf(
            ModuleInfo.MODULE_PROP_PATH to moduleProp,
            ModuleInfo.CONFIG_PATH to "{",
        ))
        var environment = RootEnvironment()
        val descriptions = mutableListOf<ModuleConfig?>()
        val controller = ModuleController(
            ConfigRepository(files), ModuleRepository(files), { environment }, {}, this,
            updateDescription = { descriptions += it },
        )
        controller.load()
        assertTrue(descriptions.isEmpty())
        environment = RootEnvironment(true, RootImplementation.APATCH)
        controller.refreshRoot()
        assertEquals(listOf<ModuleConfig?>(null), descriptions)
        files.files.remove(ModuleInfo.CONFIG_PATH)
        controller.refreshRoot()
        assertEquals(listOf(null, ModuleConfig()), descriptions)
        environment = RootEnvironment(true, RootImplementation.MAGISK)
        controller.refreshRoot()
        controller.setEnabled(false)
        assertEquals(2, descriptions.size)
    }

    @Test
    fun descriptionFailureDoesNotRollBackACommittedSave() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val repository = ConfigRepository(files)
        val toasts = mutableListOf<String>()
        var attempts = 0
        val controller = ModuleController(
            repository, ModuleRepository(files), { RootEnvironment(true, RootImplementation.KERNEL_SU) },
            toasts::add, this, updateDescription = { attempts++; error("unavailable") },
        )
        controller.load()
        controller.setEnabled(false)
        assertEquals(2, attempts)
        assertNull(controller.state.value.loadError)
        assertFalse(controller.state.value.config.enabled)
        assertFalse(repository.load().enabled)
        assertTrue(toasts.isEmpty())
    }

    @Test
    fun slowRootProbeDoesNotBlockOrOverwriteEditsAfterConfigLoads() = runBlocking {
        for (granted in listOf(true, false)) {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
            val repository = ConfigRepository(files)
            val original = ModuleConfig(themeMode = "DARK", targetPackages = listOf("com.example.keep"))
            repository.update { original }
            val pendingRoot = CompletableDeferred<RootEnvironment>()
            val controller = ModuleController(repository, ModuleRepository(files), { pendingRoot.await() }, {}, this)

            controller.load()
            val whileChecking = controller.state.value
            controller.toggleTargetPackage("com.example.new", true)
            val beforeRoot = repository.load()
            pendingRoot.complete(RootEnvironment(granted))
            val settled = controller.state.first { it.hasLoaded }

            val expected = original.copy(targetPackages = listOf("com.example.keep", "com.example.new"))
            assertEquals(ModuleStatus.Checking, whileChecking.status)
            assertEquals(expected, beforeRoot)
            assertEquals(expected, settled.config)
            assertEquals(if (granted) ModuleStatus.Enabled else ModuleStatus.RootRequired, settled.status)
        }
    }

    @Test
    fun loadPublishesConfigMetadataRootAndChannel() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val configRepository = ConfigRepository(files)
        configRepository.update {
            ModuleConfig(
                targetPackages = listOf("com.example.app"),
                enabled = false,
                themeMode = "DARK",
            )
        }
        val environment = RootEnvironment(true, RootImplementation.KERNEL_SU, "v3.3.2")
        val controller = createController(
            files = files,
            configRepository = configRepository,
            environment = environment,
            scope = CoroutineScope(coroutineContext),
        )

        controller.load()
        yield()

        val state = controller.state.value
        assertEquals(listOf("com.example.app"), state.config.targetPackages)
        assertEquals(false, state.config.enabled)
        assertEquals(ThemeMode.DARK, state.themeMode)
        assertEquals(environment, state.rootEnvironment)
        assertEquals("Sample Module", state.moduleMetadata.name)
        assertEquals("v1.0.0", state.moduleMetadata.version)
        assertEquals("Sample Author", state.moduleMetadata.author)
        assertEquals(UpdateChannel.STABLE, state.updateChannel)
        assertTrue(state.updateChannelVisible)
        assertFalse(state.isLoading)
        assertTrue(state.hasLoaded)
    }

    @Test
    fun statusUsesRequiredPrecedence() {
        assertEquals(ModuleStatus.Checking, ModuleState().status)
        assertEquals(ModuleStatus.RootRequired, ModuleState(hasLoaded = true).status)
        assertEquals(
            ModuleStatus.ConfigError,
            ModuleState(hasLoaded = true, rootEnvironment = RootEnvironment(true), configReady = false).status,
        )
        assertEquals(
            ModuleStatus.Enabled,
            ModuleState(hasLoaded = true, rootEnvironment = RootEnvironment(true), configReady = true).status,
        )
        assertEquals(
            ModuleStatus.Disabled,
            ModuleState(
                config = ModuleConfig(enabled = false), hasLoaded = true,
                rootEnvironment = RootEnvironment(true), configReady = true,
            ).status,
        )
    }

    @Test
    fun refreshPreservesDisplayedValuesWhileLoadingAndRecoversConfigError() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val controller = createController(
            files, ConfigRepository(files), environment = RootEnvironment(true),
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()
        val original = controller.state.value
        val gate = CompletableDeferred<Unit>()
        files.readGate = gate
        files.files[ModuleInfo.CONFIG_PATH] = "{invalid"

        controller.refreshRoot()
        assertTrue(controller.state.value.isRefreshing)
        assertTrue(controller.state.value.configReady)
        assertEquals(original.config, controller.state.value.config)
        gate.complete(Unit)
        controller.state.first { !it.isRefreshing }

        assertFalse(controller.state.value.configReady)
        assertEquals(ModuleStatus.ConfigError, controller.state.value.status)
        assertTrue(controller.state.value.loadError?.contains("Failed to load config") == true)
        files.files[ModuleInfo.CONFIG_PATH] = "{}"
        files.readGate = null
        controller.refreshRoot()
        controller.state.first { it.configReady && !it.isRefreshing }
        assertTrue(controller.state.value.configReady)
        assertNull(controller.state.value.loadError)
    }

    @Test
    fun aFastConfigReadCannotPairWithThePreviousRootGrant() = runBlocking {
        val files = FakeFileStore(mutableMapOf(
            ModuleInfo.MODULE_PROP_PATH to moduleProp,
            ModuleInfo.CONFIG_PATH to """{"enabled":false}""",
        ))
        val result = CompletableDeferred<RootEnvironment>()
        var firstRead = true
        val controller = ModuleController(ConfigRepository(files), ModuleRepository(files), {
            if (firstRead) RootEnvironment(true) else result.await()
        }, {}, this)
        controller.load()
        firstRead = false
        files.files[ModuleInfo.CONFIG_PATH] = """{"enabled":true}"""
        controller.refreshRoot()
        val pending = controller.state.value
        result.complete(RootEnvironment(false))
        val refreshed = controller.state.first { !it.isLoading }
        assertEquals(ModuleStatus.Disabled, pending.status)
        assertEquals(ModuleStatus.RootRequired, refreshed.status)
    }

    @Test
    fun refreshSerializesWithImmediateConfigAndChannelEditsAndCoalescesCalls() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val configRepository = ConfigRepository(files)
        var envReads = 0
        val refreshGate = CompletableDeferred<RootEnvironment>()
        var blockRefresh = false
        val refreshed = ModuleController(
            configRepository, ModuleRepository(files), {
                envReads++
                if (blockRefresh) refreshGate.await() else RootEnvironment(true, RootImplementation.KERNEL_SU, "v3.3.2")
            }, {}, CoroutineScope(coroutineContext),
        )
        refreshed.load()
        yield()
        blockRefresh = true
        refreshed.refreshRoot()
        refreshed.refreshRoot()
        refreshed.setEnabled(false)
        refreshed.setUpdateChannel(UpdateChannel.BETA)
        refreshGate.complete(RootEnvironment(true, RootImplementation.KERNEL_SU, "v3.3.2"))
        refreshed.state.first { it.updateChannel == UpdateChannel.BETA && !it.isRefreshing }

        assertFalse(configRepository.load().enabled)
        assertEquals(UpdateChannel.BETA, refreshed.state.value.updateChannel)
        assertEquals(UpdateChannel.BETA, ModuleRepository(files).read().updateChannel)
        assertFalse(refreshed.state.value.isRefreshing)
        assertEquals(2, envReads)
    }

    @Test
    fun switchingChannelPublishesThePersistedUpdateUrl() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val controller = createController(files, ConfigRepository(files), RootEnvironment(true), scope = this)
        controller.load()
        controller.state.first { it.hasLoaded }
        controller.setUpdateChannel(UpdateChannel.BETA)
        val current = controller.state.first { it.moduleMetadata.updateChannel == UpdateChannel.BETA }
        assertEquals(ModuleRepository(files).read(), current.moduleMetadata)
    }

    @Test
    fun reloadDoesNotPublishTheOldChannelWhenRootFinishesLast() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val gate = CompletableDeferred<Unit>()
        var waitForRoot = false
        val controller = ModuleController(ConfigRepository(files), ModuleRepository(files), {
            if (waitForRoot) gate.await()
            RootEnvironment(true)
        }, {}, this)
        controller.load()
        waitForRoot = true
        controller.load()
        controller.setUpdateChannel(UpdateChannel.BETA)
        gate.complete(Unit)
        controller.state.first { !it.isLoading }
        assertEquals(UpdateChannel.BETA, controller.state.value.updateChannel)
        assertEquals(UpdateChannel.BETA, controller.state.value.moduleMetadata.updateChannel)
        assertEquals(UpdateChannel.BETA, ModuleRepository(files).read().updateChannel)
    }

    @Test
    fun editDuringConfigRefreshUsesNewFileOrStopsOnFailure() = runBlocking {
        for (valid in listOf(true, false)) {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
            val repository = ConfigRepository(files)
            val content = if (valid) """{"pageScale":0.9}""" else "{broken"
            val controller = coroutineScope {
                val client = createController(files, repository, RootEnvironment(true), scope = this)
                client.load()
                files.files[ModuleInfo.CONFIG_PATH] = content
                val gate = CompletableDeferred<Unit>()
                files.readGate = gate
                client.refreshRoot()
                client.setEnabled(false)
                assertEquals(content, files.files[ModuleInfo.CONFIG_PATH])
                gate.complete(Unit)
                client
            }
            if (valid) {
                assertEquals(ModuleConfig(enabled = false, pageScale = 0.9f), repository.load())
                assertEquals(repository.load(), controller.state.value.config)
            } else {
                assertFalse(controller.state.value.configReady)
                assertEquals(content, files.files[ModuleInfo.CONFIG_PATH])
            }
        }
    }

    @Test
    fun temporaryMetadataFailureKeepsReadOnlyDetailsUntilRecoveryOrRemoval() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val controller = createController(files, ConfigRepository(files), RootEnvironment(true), scope = this)
        controller.load()
        val original = controller.state.value.moduleMetadata
        assertTrue(original.version.isNotBlank())
        files.failModuleRead = true
        controller.refreshRoot()
        val failed = controller.state.first { !it.isLoading }
        assertEquals(original.copy(updateChannel = null, updateJson = ""), failed.moduleMetadata)
        assertFalse(failed.updateChannelVisible)
        assertTrue(failed.loadError?.contains("module.prop unavailable") == true)
        assertEquals(ModuleStatus.Enabled, failed.status)
        controller.setUpdateChannel(UpdateChannel.BETA)
        assertEquals(moduleProp, files.files[ModuleInfo.MODULE_PROP_PATH])

        files.failModuleRead = false
        files.files[ModuleInfo.MODULE_PROP_PATH] = moduleProp.replace("v1.0.0", "v2.0.0")
        controller.refreshRoot()
        val recovered = controller.state.first { !it.isLoading }
        assertEquals("v2.0.0", recovered.moduleMetadata.version)
        assertTrue(recovered.updateChannelVisible)
        assertNull(recovered.loadError)

        files.files.remove(ModuleInfo.MODULE_PROP_PATH)
        controller.refreshRoot()
        val removed = controller.state.first { !it.isLoading }
        assertEquals(ModuleMetadata(), removed.moduleMetadata)
        assertFalse(removed.updateChannelVisible)
    }

    @Test
    fun failedMetadataRefreshWithoutRootHidesStaleFieldsWithoutDisablingConfig() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val controller = createController(files, ConfigRepository(files), scope = CoroutineScope(coroutineContext))
        controller.load()
        assertTrue(controller.state.value.updateChannelVisible)
        files.failModuleRead = true
        controller.refreshRoot()
        yield()
        assertEquals(ModuleMetadata(), controller.state.value.moduleMetadata)
        assertFalse(controller.state.value.updateChannelVisible)
        assertTrue(controller.state.value.loadError?.contains("module.prop unavailable") == true)
        assertTrue(controller.state.value.configReady)
    }

    @Test
    fun throwableLoadFailureFinishesLoadingAndRefreshRecovers() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val environment = RootEnvironment(true, RootImplementation.KERNEL_SU, "v3.3.2")
        var bridgeAvailable = false
        val controller = ModuleController(
            configRepository = ConfigRepository(files),
            moduleRepository = ModuleRepository(files),
            rootEnvironment = {
                if (!bridgeAvailable) throw Throwable("bridge unavailable")
                environment
            },
            toast = {},
            scope = CoroutineScope(coroutineContext),
        )

        controller.load()
        yield()

        val failed = controller.state.value
        assertFalse(failed.isLoading)
        assertTrue(failed.hasLoaded)
        assertTrue(failed.loadError?.contains("bridge unavailable") == true)

        bridgeAvailable = true
        controller.refreshRoot()
        yield()

        assertEquals(environment, controller.state.value.rootEnvironment)
        assertNull(controller.state.value.loadError)
    }

    @Test
    fun configSaveFailureRestoresPreviousConfigAndToasts() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val configRepository = ConfigRepository(files)
        configRepository.update { ModuleConfig(enabled = true, pageScale = 1f) }
        val toasts = mutableListOf<String>()
        val controller = createController(
            files = files,
            configRepository = configRepository,
            toasts = toasts,
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()
        files.failWrites = true

        controller.setEnabled(false)
        yield()

        assertTrue(controller.state.value.config.enabled)
        assertEquals(1, toasts.size)
        assertTrue(toasts.single().contains("Failed to save config"))
    }

    @Test
    fun channelWriteFailureRestoresPreviousChannelAndToasts() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val configRepository = ConfigRepository(files)
        val toasts = mutableListOf<String>()
        val controller = createController(
            files = files,
            configRepository = configRepository,
            toasts = toasts,
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()
        files.failWrites = true

        controller.setUpdateChannel(UpdateChannel.BETA)
        yield()

        assertEquals(UpdateChannel.STABLE, controller.state.value.updateChannel)
        assertTrue(controller.state.value.updateChannelVisible)
        assertEquals(1, toasts.size)
        assertTrue(toasts.single().contains("Failed to update channel"))
    }

    @Test
    fun targetToggleAndPackageSettingsPersistThroughConfigRepository() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val configRepository = ConfigRepository(files)
        val controller = createController(
            files = files,
            configRepository = configRepository,
            scope = CoroutineScope(coroutineContext),
        )
        controller.load()
        yield()

        controller.toggleTargetPackage("com.example.app", true)
        yield()
        assertEquals(listOf("com.example.app"), controller.state.value.config.targetPackages)
        assertEquals(listOf("com.example.app"), configRepository.load().targetPackages)

        val settings = PackageSettings(logLevel = "WARN", logTag = "Sample")
        assertTrue(controller.savePackageSettings("com.example.app", PackageSettings(), settings))
        assertEquals(settings, controller.state.value.config.packageSettings["com.example.app"])
        assertEquals(settings, configRepository.load().packageSettings["com.example.app"])
    }

    private suspend fun withTwoClients(
        scope: CoroutineScope,
        check: suspend (ModuleController, ModuleController, ConfigRepository) -> Unit,
    ) {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to moduleProp))
        val disk = ConfigRepository(files)
        val first = createController(files, ConfigRepository(files), scope = scope)
        val second = createController(files, ConfigRepository(files), scope = scope)
        first.load()
        second.load()
        yield()
        assertTrue(first.state.value.configReady && second.state.value.configReady)
        check(first, second, disk)
    }

    @Test
    fun twoClientsPreserveGlobalSwitchWhenChangingTheme() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            a.setEnabled(false)
            yield()
            assertFalse(disk.load().enabled)
            b.setEnableBlur(false)
            yield()
            assertFalse(disk.load().enableBlur)
            assertFalse(disk.load().enabled, "Closing blur must keep the global switch disabled")
        }
    }

    @Test
    fun twoClientsPreserveBothTargetSelections() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            a.toggleTargetPackage("com.test.one", true)
            yield()
            assertEquals(listOf("com.test.one"), disk.load().targetPackages)
            b.toggleTargetPackage("com.test.two", true)
            yield()
            assertEquals(setOf("com.test.one", "com.test.two"), disk.load().targetPackages.toSet())
        }
    }

    @Test
    fun twoClientsPreserveSiblingFieldsEvenWhenAStaleFormIsSubmittedAfterReload() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            val form = b.packageSettings("com.test.one")
            a.changePackageSettings("com.test.one") { copy(logLevel = "WARN") }
            yield()
            b.load()
            yield()
            assertEquals("WARN", b.packageSettings("com.test.one").logLevel)
            assertTrue(b.savePackageSettings("com.test.one", form, form.copy(logTag = "Sample")))
            val profile = disk.load().packageSettings.getValue("com.test.one")
            assertEquals("Sample", profile.logTag)
            assertEquals("WARN", profile.logLevel)
        }
    }

    @Test
    fun twoClientsKeepNewestLogTagWhenRefreshingHomeBeforeSaving() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            a.savePackageSettings("com.test.one", PackageSettings(), PackageSettings(logTag = "keep-me"))
            assertEquals("keep-me", disk.load().packageSettings["com.test.one"]?.logTag)
            b.refreshRoot()
            yield()
            b.setNavigationBadgeEnabled(false)
            yield()
            assertFalse(disk.load().enableNavigationBadge)
            assertEquals("keep-me", disk.load().packageSettings["com.test.one"]?.logTag)
        }
    }

    @Test
    fun twoClientsFullReloadControl() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            a.setEnabled(false)
            yield()
            assertFalse(disk.load().enabled)
            b.load()
            yield()
            assertFalse(b.state.value.config.enabled)
            b.setEnableBlur(false)
            yield()
            assertFalse(disk.load().enableBlur)
            assertFalse(disk.load().enabled)
        }
    }

    @Test
    fun twoClientsRejectWholeEditIfOneRequestedFieldConflicts() = runBlocking {
        withTwoClients(this) { first, second, disk ->
            first.savePackageSettings("com.test.one", PackageSettings(), PackageSettings(logTag = "remote"))
            val requested = PackageSettings(logTag = "local", logLevel = "WARN")
            assertFalse(second.savePackageSettings("com.test.one", PackageSettings(), requested))
            val stored = disk.load()
            assertEquals(PackageSettings(logTag = "remote"), stored.packageSettings["com.test.one"])
            assertEquals(stored, second.state.value.config)
        }
    }

    @Test
    fun twoClientsAgreeingOnSameValueSucceedsWithFreshState() = runBlocking {
        withTwoClients(this) { first, second, disk ->
            first.setEnabled(false)
            first.setEnableBlur(false)
            second.setEnabled(false)
            val stored = disk.load()
            assertFalse(stored.enabled)
            assertFalse(stored.enableBlur)
            assertEquals(stored, second.state.value.config)
        }
    }

    @Test
    fun draftMatchingDiskSucceedsEvenIfTheLocalPreviewWouldConflict() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            val original = b.packageSettings("com.test.one")
            val intermediate = original.copy(logTag = "First")
            val desired = original.copy(logTag = "Final")
            assertTrue(a.savePackageSettings("com.test.one", original, intermediate))
            b.load()
            yield()
            assertEquals(intermediate, b.packageSettings("com.test.one"))
            assertTrue(a.savePackageSettings("com.test.one", intermediate, desired))
            assertTrue(b.savePackageSettings("com.test.one", original, desired))
            assertEquals(desired, b.packageSettings("com.test.one"))
            assertEquals(disk.load(), b.state.value.config)
        }
    }

    @Test
    fun queuedScaleChangesKeepTheLastSelection() = runBlocking {
        val saved = saveWhileBusy {
            setPageScale(1.1f)
            setPageScale(1f)
        }
        assertEquals(1f, saved.pageScale)
    }

    @Test
    fun queuedScaleCanReturnToItsOriginalValue() = runBlocking {
        val saved = saveWhileBusy {
            setPageScale(1.1f)
            setPageScale(0.9f)
        }
        assertEquals(0.9f, saved.pageScale)
    }

    @Test
    fun queuedProfileChangesKeepTheLastLevelAndSiblingFields() = runBlocking {
        val name = "com.test.one"
        val saved = saveWhileBusy {
            changePackageSettings(name) { copy(logLevel = "DEBUG") }
            changePackageSettings(name) { copy(logTag = "Sample") }
            changePackageSettings(name) { copy(logLevel = "WARN") }
        }
        assertEquals(PackageSettings(logLevel = "WARN", logTag = "Sample"), saved.packageSettings[name])
    }

    private suspend fun saveWhileBusy(edit: ModuleController.() -> Unit): ModuleConfig {
        val gate = CompletableDeferred<Unit>()
        val files = FakeFileStore(
            mutableMapOf(
                ModuleInfo.MODULE_PROP_PATH to moduleProp,
                ModuleInfo.CONFIG_PATH to """{"pageScale":0.9}""",
            ),
            writeGate = gate,
        )
        val disk = ConfigRepository(files)
        val toasts = mutableListOf<String>()
        val controller = coroutineScope {
            val client = createController(files, disk, toasts = toasts, scope = this)
            client.load()
            assertTrue(client.state.value.configReady)
            client.setNavigationBadgeEnabled(false)
            client.edit()
            gate.complete(Unit)
            client
        }
        val saved = disk.load()
        assertFalse(saved.enableNavigationBadge)
        assertEquals(saved, controller.state.value.config)
        assertTrue(toasts.isEmpty(), toasts.toString())
        return saved
    }

    private fun createController(
        files: FakeFileStore,
        configRepository: ConfigRepository,
        environment: RootEnvironment = RootEnvironment(),
        toasts: MutableList<String> = mutableListOf(),
        scope: CoroutineScope,
    ): ModuleController = ModuleController(
        configRepository = configRepository,
        moduleRepository = ModuleRepository(files),
        rootEnvironment = { environment },
        toast = toasts::add,
        scope = scope,
    )
}
