package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.platform.PlatformBridge
import kotlinx.serialization.json.Json

/**
 * Repository that manages reading/writing module configuration.
 * Config is stored as JSON at the module's data directory.
 * Path is auto-generated from moduleId in module.gradle.kts.
 */
object ConfigRepository {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    var configPath: String = ModuleInfo.CONFIG_PATH

    internal fun decode(content: String): ModuleConfig =
        (if (content.isBlank()) ModuleConfig() else json.decodeFromString(content)).withNormalizedTargetPackages()

    internal fun encode(config: ModuleConfig): String =
        json.encodeToString(ModuleConfig.serializer(), config.withNormalizedTargetPackages())

    suspend fun load(): ModuleConfig {
        return try {
            decode(PlatformBridge.readFile(configPath))
        } catch (_: Exception) {
            ModuleConfig()
        }
    }

    suspend fun save(config: ModuleConfig) {
        val content = encode(config)
        val escaped = content.replace("'", "'\\''")
        val escapedPath = configPath.replace("'", "'\\''")
        val result = PlatformBridge.exec("echo '$escaped' > '$escapedPath'")
        if (result.errno != 0) {
            throw IllegalStateException("Failed to save config: ${result.stderr.ifBlank { "errno=${result.errno}" }}")
        }
    }
}
