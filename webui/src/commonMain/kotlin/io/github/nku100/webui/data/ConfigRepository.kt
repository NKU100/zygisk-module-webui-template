package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The caller must ask the user to review the affected fields before trying again. */
internal class ConfigConflict(val contended: Boolean = false) : IllegalStateException("Configuration changed elsewhere")

internal fun <T> mergeField(before: T, requested: T, current: T): T = when {
    before == requested -> current
    current == before || current == requested -> requested
    else -> throw ConfigConflict()
}

class ConfigRepository(
    private val files: ConfigFileStore,
    private val configPath: String = ModuleInfo.CONFIG_PATH,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private val configKeys = ModuleConfig.serializer().descriptor.elementNames.toSet()
    private val profileKeys = PackageSettings.serializer().descriptor.elementNames.toSet()

    private suspend fun read(): String? = if (files.exists(configPath)) files.read(configPath) else null

    private fun parse(content: String?): JsonObject =
        if (content.isNullOrBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(content).jsonObject

    private fun decode(raw: JsonObject) =
        json.decodeFromJsonElement(ModuleConfig.serializer(), raw).withNormalizedTargetPackages()

    // A newer client can own fields absent from this build. Keep those, but never
    // resurrect a known setting that was deliberately reset to its default.
    private fun encode(raw: JsonObject, config: ModuleConfig): String {
        val next = json.encodeToJsonElement(ModuleConfig.serializer(), config).jsonObject.toMutableMap()
        next.putAll(raw.filterKeys { it !in configKeys })
        val profiles = next["packageSettings"]?.jsonObject.orEmpty().toMutableMap()
        raw["packageSettings"]?.jsonObject?.forEach { (name, profile) ->
            val extra = profile.jsonObject.filterKeys { it !in profileKeys }
            if (extra.isNotEmpty()) profiles[name] = JsonObject(extra + profiles[name]?.jsonObject.orEmpty())
        }
        if (profiles.isNotEmpty()) next["packageSettings"] = JsonObject(profiles)
        return json.encodeToString(JsonObject.serializer(), JsonObject(next))
    }

    suspend fun load(): ModuleConfig = decode(parse(read()))

    /** Replays a pure edit on a fresh snapshot if another writer wins the race to publish. */
    suspend fun update(edit: (ModuleConfig) -> ModuleConfig): ModuleConfig {
        repeat(3) {
            val snapshot = read()
            val raw = parse(snapshot)
            val current = decode(raw)
            val next = edit(current).withNormalizedTargetPackages()
            if (current == next) return current
            val encoded = encode(raw, next)
            if (files.replaceIfUnchanged(configPath, snapshot, encoded)) return next
        }
        throw ConfigConflict(contended = true)
    }
}
