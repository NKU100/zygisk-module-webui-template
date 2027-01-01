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

    suspend fun setUpdateChannel(channel: UpdateChannel): ModuleMetadata {
        val content = files.read(modulePropPath)
        val updated = rewriteUpdateChannel(content, channel) ?: return parseModuleProp(content)
        files.write(modulePropPath, updated)
        return parseModuleProp(updated)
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
        updateChannel = parseUpdateFeed(updateJson)?.channel,
    )
}

internal fun rewriteUpdateChannel(
    content: String,
    channel: UpdateChannel,
): String? {
    var changed = false
    val updated = content.split('\n').joinToString("\n") { originalLine ->
        val suffix = if (originalLine.endsWith('\r')) "\r" else ""
        val line = originalLine.removeSuffix("\r")
        if (!line.startsWith("updateJson=")) return@joinToString originalLine
        val feed = parseUpdateFeed(line.substringAfter('=').trim())
        if (feed != null && feed.channel != channel) {
            changed = true
            "updateJson=${feed.url(channel)}$suffix"
        } else {
            originalLine
        }
    }
    return updated.takeIf { changed }
}

private data class UpdateFeed(val owner: String, val repo: String, val channel: UpdateChannel) {
    fun url(target: UpdateChannel): String = when (target) {
        UpdateChannel.STABLE -> "https://github.com/$owner/$repo/releases/latest/download/update.json"
        UpdateChannel.BETA -> "https://$owner.github.io/$repo/ci.json"
    }
}

private val releaseFeed = Regex("""https://github\.com/([a-zA-Z0-9-]+)/([a-zA-Z0-9_.-]+)/releases/(latest/download|download/ci)/update\.json""")
private val pagesFeed = Regex("""https://([a-zA-Z0-9-]+)\.github\.io/([a-zA-Z0-9_.-]+)/ci\.json""")

private fun parseUpdateFeed(url: String): UpdateFeed? {
    pagesFeed.matchEntire(url)?.destructured?.let { (owner, repo) -> return UpdateFeed(owner, repo, UpdateChannel.BETA) }
    val (owner, repo, path) = releaseFeed.matchEntire(url)?.destructured ?: return null
    // An older installed module can still be managed by a newer APK.
    val channel = if (path == "latest/download") UpdateChannel.STABLE else UpdateChannel.BETA
    return UpdateFeed(owner, repo, channel)
}
