package io.github.nku100.webui.app

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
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
    ) : TestConfigFileStore() {
        override suspend fun exists(path: String): Boolean = path in files

        override suspend fun read(path: String): String =
            files[path] ?: error("Missing file: $path")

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

        val settings = PackageSettings(logLevel = "WARN", logTag = "Sample", dumpStackTrace = true, note = "note")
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
            a.savePackageSettings("com.test.one", PackageSettings(), PackageSettings(logTag = "keep-me"))
            b.load()
            yield()
            assertEquals("keep-me", b.packageSettings("com.test.one").logTag)
            b.savePackageSettings("com.test.one", form, form.copy(note = "new note"))
            val profile = disk.load().packageSettings.getValue("com.test.one")
            assertEquals("new note", profile.note)
            assertEquals("keep-me", profile.logTag)
        }
    }

    @Test
    fun twoClientsKeepNewestNoteWhenRefreshingHomeBeforeSaving() = runBlocking {
        withTwoClients(this) { a, b, disk ->
            a.savePackageSettings("com.test.one", PackageSettings(), PackageSettings(note = "keep-me"))
            assertEquals("keep-me", disk.load().packageSettings["com.test.one"]?.note)
            b.refreshRoot()
            yield()
            b.setNavigationBadgeEnabled(false)
            yield()
            assertFalse(disk.load().enableNavigationBadge)
            assertEquals("keep-me", disk.load().packageSettings["com.test.one"]?.note)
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
            first.savePackageSettings("com.test.one", PackageSettings(), PackageSettings(note = "remote"))
            val requested = PackageSettings(note = "local", dumpStackTrace = true)
            assertFalse(second.savePackageSettings("com.test.one", PackageSettings(), requested))
            val stored = disk.load()
            assertEquals(PackageSettings(note = "remote"), stored.packageSettings["com.test.one"])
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
            val intermediate = original.copy(note = "first edit")
            val desired = original.copy(note = "final value")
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
            changePackageSettings(name) { copy(dumpStackTrace = true) }
            changePackageSettings(name) { copy(logLevel = "WARN") }
        }
        assertEquals(PackageSettings(logLevel = "WARN", dumpStackTrace = true), saved.packageSettings[name])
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
