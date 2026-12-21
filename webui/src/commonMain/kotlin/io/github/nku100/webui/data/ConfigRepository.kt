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
    suspend fun load(): ModuleConfig {
        if (!files.exists(configPath)) return ModuleConfig()
        val content = files.read(configPath)
        return if (content.isBlank()) {
            ModuleConfig()
        } else {
            json.decodeFromString(ModuleConfig.serializer(), content)
        }
    }

    suspend fun save(config: ModuleConfig) {
        val content = json.encodeToString(ModuleConfig.serializer(), config)
        files.write(configPath, content)
    }

    companion object {
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

        suspend fun load(): ModuleConfig = ConfigRepository(PlatformFileStore).load()

        suspend fun save(config: ModuleConfig) {
            ConfigRepository(PlatformFileStore).save(config)
        }
    }
}
