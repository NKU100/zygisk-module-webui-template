package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ConfigRepositoryTest {
    private class FakeFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failWrites: Boolean = false,
    ) : FileStore {
        var writeCount = 0

        override suspend fun exists(path: String): Boolean = path in files

        override suspend fun read(path: String): String =
            files[path] ?: error("Missing file: $path")

        override suspend fun write(path: String, content: String) {
            writeCount++
            if (failWrites) error("write failed")
            files[path] = content
        }
    }

    @Test
    fun missingAndBlankConfigReturnDefaults() = runBlocking {
        val files = FakeFileStore()
        val repository = ConfigRepository(files)
        assertEquals(ModuleConfig(), repository.load())

        files.files[ModuleInfo.CONFIG_PATH] = "  \n"
        assertEquals(ModuleConfig(), repository.load())
    }

    @Test
    fun validJsonLoadsConfiguredValues() = runBlocking {
        val files = FakeFileStore(
            mutableMapOf(
                ModuleInfo.CONFIG_PATH to """
                    {
                      "targetPackages": ["com.example.app"],
                      "enabled": false,
                      "themeMode": "DARK",
                      "unknownField": "ignored"
                    }
                """.trimIndent(),
            ),
        )
        val loaded = ConfigRepository(files).load()

        assertEquals(listOf("com.example.app"), loaded.targetPackages)
        assertEquals(false, loaded.enabled)
        assertEquals("DARK", loaded.themeMode)
        assertEquals(ModuleConfig().pageScale, loaded.pageScale)
    }

    @Test
    fun invalidJsonThrowsInsteadOfReturningDefaults() {
        runBlocking {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.CONFIG_PATH to "{broken"))
            assertFailsWith<Exception> {
                ConfigRepository(files).load()
            }
        }
    }

    @Test
    fun saveWritesPrettyJsonThroughFileStore() = runBlocking {
        val files = FakeFileStore()
        val config = ModuleConfig(
            targetPackages = listOf("com.example.app"),
            enabled = false,
            packageSettings = mapOf("com.example.app" to PackageSettings(logLevel = "WARN")),
        )

        ConfigRepository(files).save(config)

        val saved = files.files.getValue(ModuleInfo.CONFIG_PATH)
        assertTrue(saved.contains("\n"))
        assertTrue(saved.contains("\"enabled\": false"))
        assertEquals(config, ConfigRepository(files).load())
        assertEquals(1, files.writeCount)
    }

    @Test
    fun saveFailurePropagates() {
        runBlocking {
            val files = FakeFileStore(failWrites = true)
            assertFailsWith<IllegalStateException> {
                ConfigRepository(files).save(ModuleConfig(enabled = false))
            }
        }
    }

    @Test
    fun duplicateTargetPackagesAreNormalizedWhenLoaded() = runBlocking {
        val files = FakeFileStore(
            mutableMapOf(
                ModuleInfo.CONFIG_PATH to """
                    {
                      "targetPackages": [
                        "example.first",
                        "example.second",
                        "example.first",
                        "example.first"
                      ],
                      "enabled": false,
                      "packageSettings": {
                        "example.first": {"note": "keep"}
                      }
                    }
                """.trimIndent(),
            ),
        )

        val config = ConfigRepository(files).load()

        assertEquals(listOf("example.first", "example.second"), config.targetPackages)
        assertFalse(config.enabled)
        assertEquals("keep", config.packageSettings.getValue("example.first").note)
    }

    @Test
    fun saveWritesNormalizedTargetPackages() = runBlocking {
        val files = FakeFileStore()

        ConfigRepository(files).save(
            ModuleConfig(targetPackages = listOf("example.first", "example.second", "example.first")),
        )

        val saved = files.files.getValue(ModuleInfo.CONFIG_PATH)
        assertEquals(1, Regex("\"example.first\"").findAll(saved).count())
        assertEquals(
            listOf("example.first", "example.second"),
            ConfigRepository(files).load().targetPackages,
        )
    }

    @Test
    fun togglingTargetNormalizesExistingDuplicates() {
        val config = ModuleConfig(targetPackages = listOf("example.first", "example.second", "example.first"))

        val enabled = config.withTargetPackageEnabled("example.third", true)
        assertEquals(listOf("example.first", "example.second", "example.third"), enabled.targetPackages)

        val disabled = config.withTargetPackageEnabled("example.first", false)
        assertEquals(listOf("example.second"), disabled.targetPackages)
    }

    @Test
    fun normalizationReusesAlreadyCanonicalConfig() {
        val config = ModuleConfig(targetPackages = listOf("example.first", "example.second"))

        assertSame(config, config.withNormalizedTargetPackages())
        assertSame(config, config.withTargetPackageEnabled("example.first", true))
        assertSame(config, config.withTargetPackageEnabled("example.missing", false))
    }
}
