package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.ui.screen.settings.UpdateChannel

data class ModuleMetadata(
    val name: String = "",
    val version: String = "",
    val author: String = "",
    val updateJson: String = "",
    val updateChannel: UpdateChannel? = null,
) {
    val updateChannelVisible: Boolean
        get() = updateChannel != null
}

class ModuleRepository(
    private val files: FileStore,
    private val modulePropPath: String = ModuleInfo.MODULE_PROP_PATH,
) {
    internal suspend fun exists(): Boolean = files.exists(modulePropPath)

    suspend fun read(): ModuleMetadata = parseModuleProp(files.read(modulePropPath))

    suspend fun setUpdateChannel(channel: UpdateChannel) {
        val content = files.read(modulePropPath)
        val updated = rewriteUpdateChannel(content, channel) ?: return
        files.write(modulePropPath, updated)
    }
}

internal fun parseModuleProp(content: String): ModuleMetadata {
    val values = content.lineSequence()
        .filter { '=' in it }
        .associate { line ->
            line.substringBefore('=').trim() to line.substringAfter('=').trim()
        }
    val updateJson = values["updateJson"].orEmpty()
    return ModuleMetadata(
        name = values["name"].orEmpty(),
        version = values["version"].orEmpty(),
        author = values["author"].orEmpty(),
        updateJson = updateJson,
        updateChannel = resolveUpdateChannel(updateJson),
    )
}

internal fun rewriteUpdateChannel(
    content: String,
    channel: UpdateChannel,
): String? {
    if (content.isBlank()) return null
    val (from, to) = when (channel) {
        UpdateChannel.STABLE -> BETA_PATH to STABLE_PATH
        UpdateChannel.BETA -> STABLE_PATH to BETA_PATH
    }
    var changed = false
    val updated = content.split('\n').joinToString("\n") { originalLine ->
        val suffix = if (originalLine.endsWith('\r')) "\r" else ""
        val line = originalLine.removeSuffix("\r")
        if (line.startsWith("updateJson=") && from in line) {
            changed = true
            line.replace(from, to) + suffix
        } else {
            originalLine
        }
    }
    return updated.takeIf { changed }
}

private fun resolveUpdateChannel(updateJson: String): UpdateChannel? = when {
    updateJson.isBlank() -> null
    STABLE_PATH in updateJson -> UpdateChannel.STABLE
    BETA_PATH in updateJson -> UpdateChannel.BETA
    else -> null
}

private const val STABLE_PATH = "/releases/latest/download/"
private const val BETA_PATH = "/releases/download/ci/"
