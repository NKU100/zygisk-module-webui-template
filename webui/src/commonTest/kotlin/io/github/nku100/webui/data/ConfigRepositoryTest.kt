package io.github.nku100.webui.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class ConfigRepositoryTest {
    @Test
    fun duplicateTargetPackagesAreNormalizedWhenDecoded() {
        val content = """
            {
              "targetPackages": [
                "de.saschawillems.vulkancapsviewer",
                "com.futuremark.dmandroid.application",
                "flar2.devcheck",
                "flar2.devcheck",
                "flar2.devcheck",
                "flar2.devcheck"
              ],
              "enabled": false,
              "packageSettings": {
                "flar2.devcheck": {"note": "keep"}
              }
            }
        """.trimIndent()

        val config = ConfigRepository.decode(content)

        assertEquals(
            listOf(
                "de.saschawillems.vulkancapsviewer",
                "com.futuremark.dmandroid.application",
                "flar2.devcheck",
            ),
            config.targetPackages,
        )
        assertFalse(config.enabled)
        assertEquals("keep", config.packageSettings.getValue("flar2.devcheck").note)
    }

    @Test
    fun encodingWritesNormalizedTargetPackages() {
        val encoded = ConfigRepository.encode(
            ModuleConfig(targetPackages = listOf("example.first", "example.second", "example.first")),
        )

        assertEquals(
            ModuleConfig(targetPackages = listOf("example.first", "example.second")),
            ConfigRepository.decode(encoded),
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
