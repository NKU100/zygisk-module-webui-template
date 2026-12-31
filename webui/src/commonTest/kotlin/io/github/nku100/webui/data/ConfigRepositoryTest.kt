package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ConfigRepositoryTest {
    private class FakeFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failWrites: Boolean = false,
    ) : TestConfigFileStore() {
        var writeCount = 0
        var beforeReplace: () -> Unit = {}

        override suspend fun replaceIfUnchanged(path: String, expected: String?, content: String): Boolean {
            beforeReplace()
            return super.replaceIfUnchanged(path, expected, content)
        }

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
    fun legacyNotesAndStackFlagsDoNotCountAsProfileSettings() = runBlocking {
        val raw = """
            {
              "targetPackages": ["example.note"],
              "packageSettings": {
                "example.note": {"note": "keep"},
                "example.stack": {"dumpStackTrace": true},
                "example.tag": {"logTag": "Sample", "note": "old"},
                "example.level": {"logLevel": "WARN", "dumpStackTrace": true}
              }
            }
        """.trimIndent()
        val files = FakeFileStore(mutableMapOf(ModuleInfo.CONFIG_PATH to raw))
        val repository = ConfigRepository(files)
        val loaded = repository.load()

        assertEquals(setOf("example.tag", "example.level"), loaded.configuredPackages())
        assertEquals(listOf("example.note"), loaded.targetPackages)
        assertEquals(0, files.writeCount)

        repository.update { it.copy(packageSettings = emptyMap()) }
        val saved = Json.parseToJsonElement(files.files.getValue(ModuleInfo.CONFIG_PATH)).jsonObject
        val profiles = saved.getValue("packageSettings").jsonObject
        assertEquals(Json.parseToJsonElement("""{"note":"old"}"""), profiles["example.tag"])
        assertEquals(Json.parseToJsonElement("""{"dumpStackTrace":true}"""), profiles["example.level"])
        assertTrue(repository.load().configuredPackages().isEmpty())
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

        ConfigRepository(files).update { config }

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
                ConfigRepository(files).update { ModuleConfig(enabled = false) }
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
                        "example.first": {"logTag": "Sample"}
                      }
                    }
                """.trimIndent(),
            ),
        )

        val config = ConfigRepository(files).load()

        assertEquals(listOf("example.first", "example.second"), config.targetPackages)
        assertFalse(config.enabled)
        assertEquals("Sample", config.packageSettings.getValue("example.first").logTag)
    }

    @Test
    fun saveWritesNormalizedTargetPackages() = runBlocking {
        val files = FakeFileStore()

        ConfigRepository(files).update {
            ModuleConfig(targetPackages = listOf("example.first", "example.second", "example.first"))
        }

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

    @Test
    fun racingCreateReplaysOnlyTheRequestedChange() = runBlocking {
        val files = FakeFileStore()
        files.beforeReplace = {
            files.files[ModuleInfo.CONFIG_PATH] = """{"enabled":false}"""
            files.beforeReplace = {}
        }
        val updated = ConfigRepository(files).update { it.withTargetPackageEnabled("com.example.game", true) }
        assertFalse(updated.enabled)
        assertEquals(listOf("com.example.game"), updated.targetPackages)
        assertEquals(updated, ConfigRepository(files).load())
    }

    @Test
    fun sameFieldChangedDuringPublicationRejectsAllChanges() = runBlocking {
        val files = FakeFileStore()
        files.beforeReplace = {
            files.files[ModuleInfo.CONFIG_PATH] = """{"themeMode":"DARK"}"""
            files.beforeReplace = {}
        }
        assertFailsWith<ConfigConflict> {
            ConfigRepository(files).update {
                it.copy(enabled = false, themeMode = mergeField("FOLLOW_SYSTEM", "LIGHT", it.themeMode))
            }
        }
        assertEquals(ModuleConfig(themeMode = "DARK"), ConfigRepository(files).load())
        assertEquals(0, files.writeCount)
    }

    @Test
    fun repeatedContentionStopsWithoutReplacingTheWinningFile() = runBlocking {
        val files = FakeFileStore()
        var races = 0
        files.beforeReplace = {
            files.files[ModuleInfo.CONFIG_PATH] = """{"other":${++races}}"""
        }
        assertFailsWith<ConfigConflict> { ConfigRepository(files).update { it.copy(enabled = false) } }
        assertEquals(3, races)
        assertEquals("""{"other":3}""", files.files[ModuleInfo.CONFIG_PATH])
        assertEquals(0, files.writeCount)
    }

    @Test
    fun identicalRequestedValueDoesNotRepublish() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.CONFIG_PATH to """{"enabled":false}"""))
        val saved = ConfigRepository(files).update { it.copy(enabled = false) }
        assertFalse(saved.enabled)
        assertEquals(0, files.writeCount)
    }

    @Test
    fun editRetainsUnrecognizedFieldsWrittenByAnotherVersion() = runBlocking {
        val raw = """{"enabled":false,"future":11,"packageSettings":{"app":{"logTag":"old","extra":[1]}}}"""
        val files = FakeFileStore(mutableMapOf(ModuleInfo.CONFIG_PATH to raw))
        ConfigRepository(files).update {
            it.copy(enabled = true, packageSettings = mapOf("app" to PackageSettings(logTag = "new")))
        }
        val actual = Json.parseToJsonElement(files.files.getValue(ModuleInfo.CONFIG_PATH)).jsonObject
        val expected = Json.parseToJsonElement("""{"future":11,"packageSettings":{"app":{"logTag":"new","extra":[1]}}}""")
        assertEquals(expected, actual)
    }
}
