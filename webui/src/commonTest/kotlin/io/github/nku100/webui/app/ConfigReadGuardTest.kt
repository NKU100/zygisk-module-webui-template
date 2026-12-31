package io.github.nku100.webui.app

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.data.ModuleRepository
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.data.TestConfigFileStore
import io.github.nku100.webui.platform.RootEnvironment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfigReadGuardTest {
    private val original = ModuleConfig(targetPackages = listOf("com.example.keep"), themeMode = "DARK")

    private class Fixture(scope: CoroutineScope) : TestConfigFileStore() {
        var content: String? = null
        var beforeRead: suspend () -> Unit = {}
        var beforeWrite: suspend () -> Unit = {}
        var metadata: suspend () -> String = { "name=Sample" }
        val toasts = mutableListOf<String>()
        val repository = ConfigRepository(this)
        val controller = ModuleController(repository, ModuleRepository(this), { RootEnvironment() }, toasts::add, scope)

        override suspend fun exists(path: String): Boolean = content != null

        override suspend fun read(path: String): String {
            if (path == ModuleInfo.MODULE_PROP_PATH) return metadata()
            beforeRead()
            return checkNotNull(content)
        }

        override suspend fun write(path: String, content: String) {
            beforeWrite()
            this.content = content
        }
    }

    @Test
    fun failedReadBlocksSavingUntilRefreshLoadsTheRestoredFile() = runBlocking {
        val files = Fixture(this)
        files.repository.update { original }
        files.beforeRead = { error("permission denied") }
        val controller = files.controller
        controller.load()
        assertTrue(controller.state.value.loadError?.contains("permission denied") == true)

        files.beforeRead = {}
        controller.setEnabled(false)
        assertEquals(original, files.repository.load())
        assertTrue(controller.state.value.config.enabled)
        assertTrue(files.toasts.last().contains("Cannot save"))

        controller.refreshRoot()
        controller.setEnabled(false)
        assertEquals(original.copy(enabled = false), files.repository.load())
    }

    @Test
    fun invalidConfigCannotBeOverwrittenEvenAfterAnEarlierSuccessfulLoad() = runBlocking {
        val files = Fixture(this)
        files.repository.update { original }
        files.controller.load()
        files.content = "{invalid"
        files.controller.load()
        files.controller.savePackageSettings("com.example.app", PackageSettings(), PackageSettings(logTag = "new"))
        assertEquals("{invalid", files.content)
        assertEquals(original, files.controller.state.value.config)
    }

    @Test
    fun missingConfigCanBeCreatedEvenWhenMetadataFails() = runBlocking {
        val files = Fixture(this)
        files.metadata = { error("module.prop unavailable") }
        files.controller.load()
        files.controller.setEnabled(false)
        assertEquals(ModuleConfig(enabled = false), files.repository.load())
    }

    @Test
    fun editsWhileConfigIsLoadingAreRejectedRatherThanReplayed() = runBlocking {
        val files = Fixture(this)
        files.repository.update { original }
        val pending = CompletableDeferred<Unit>()
        files.beforeRead = { pending.await() }

        files.controller.load()
        files.controller.toggleTargetPackage("com.example.new", true)
        pending.complete(Unit)
        val loaded = files.controller.state.first { !it.isLoading }
        assertEquals(original, files.repository.load())
        assertEquals(original, loaded.config)
    }

    @Test
    fun reloadWaitsForInFlightSave() = runBlocking {
        val files = Fixture(this)
        files.controller.load()
        val pending = CompletableDeferred<Unit>()
        files.beforeWrite = { pending.await() }

        files.controller.setEnabled(false)
        files.controller.load()
        pending.complete(Unit)
        val loaded = files.controller.state.first { !it.isLoading }
        assertFalse(loaded.config.enabled)
        assertEquals(files.repository.load(), loaded.config)
    }

    @Test
    fun slowMetadataDoesNotBlockOrOverwriteEditsAfterConfigLoads() = runBlocking {
        val files = Fixture(this)
        files.repository.update { original }
        val pending = CompletableDeferred<String>()
        files.metadata = { pending.await() }

        files.controller.load()
        files.controller.toggleTargetPackage("com.example.new", true)
        val beforeMetadata = files.repository.load()
        pending.complete("name=Sample")
        val loaded = files.controller.state.first { !it.isLoading }

        val expected = original.copy(targetPackages = listOf("com.example.keep", "com.example.new"))
        assertEquals(expected, beforeMetadata)
        assertEquals(expected, loaded.config)
    }

    @Test
    fun invalidConfigDiscoveredDuringSaveIsNeverOverwritten() = runBlocking {
        val files = Fixture(this)
        files.controller.load()
        files.content = "{invalid"
        files.controller.setEnabled(false)
        assertEquals("{invalid", files.content)
        assertTrue(files.controller.state.value.config.enabled)
        assertTrue(files.toasts.isNotEmpty())
    }
}
