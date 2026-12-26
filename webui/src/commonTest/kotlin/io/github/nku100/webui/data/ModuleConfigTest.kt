package io.github.nku100.webui.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ModuleConfigTest {
    @Test
    fun configuredPackagesIgnoreDefaultEntries() {
        val config = ModuleConfig(
            packageSettings = mapOf(
                "com.example.default" to PackageSettings(),
                "com.example.note" to PackageSettings(note = "keep"),
                "com.example.warn" to PackageSettings(logLevel = "WARN"),
            ),
        )

        assertEquals(
            setOf("com.example.note", "com.example.warn"),
            config.configuredPackages(),
        )
    }
}
