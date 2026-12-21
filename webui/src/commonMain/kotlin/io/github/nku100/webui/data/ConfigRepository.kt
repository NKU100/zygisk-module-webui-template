package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import kotlinx.serialization.json.Json

/**
 * Reads and writes module configuration JSON through an injected file store.
 */
class ConfigRepository(
    private val files: FileStore,
    private val configPath: String = ModuleInfo.CONFIG_PATH,
) {
    internal fun decode(content: String): ModuleConfig =
        (if (content.isBlank()) {
            ModuleConfig()
        } else {
            json.decodeFromString(ModuleConfig.serializer(), content)
        }).withNormalizedTargetPackages()

    internal fun encode(config: ModuleConfig): String =
        json.encodeToString(ModuleConfig.serializer(), config.withNormalizedTargetPackages())

    suspend fun load(): ModuleConfig {
        if (!files.exists(configPath)) return ModuleConfig()
        val content = files.read(configPath)
        return decode(content)
    }

    suspend fun save(config: ModuleConfig) {
        val content = encode(config)
        files.write(configPath, content)
    }

    companion object {
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    }
}
