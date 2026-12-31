package io.github.nku100.webui.ui.document

import io.github.nku100.webui.ui.util.projectUrl
import io.github.nku100.webui.ui.util.webUrl

internal sealed interface DocumentLink {
    data class Local(val path: String) : DocumentLink
    data class External(val url: String) : DocumentLink
}

internal fun resolveDocumentLink(source: String, link: String, repository: String = ""): DocumentLink? {
    val raw = link.trim()
    if (raw.isEmpty() || raw.length > 2048 || raw.any { it <= ' ' || it == '\\' }) return null
    webUrl(raw)?.let { return DocumentLink.External(it) }
    if (':' in raw) return null
    val path = raw.substringBefore('#').substringBefore('?')
    if (path.isEmpty() || path.startsWith('/')) return null
    val parent = source.substringBeforeLast('/', "")
    val resolved = (if (parent.isEmpty()) path else "$parent/$path")
        .split('/')
        .fold(mutableListOf<String>()) { parts, part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex) else return null
                else -> parts += part
            }
            parts
        }.joinToString("/")
    if (resolved == source) return null
    if (resolved in offlineDocumentPaths) return DocumentLink.Local(resolved)

    // A downstream guide can link to other repository pages without bundling the entire docs tree.
    if (!source.startsWith("docs/") || !resolved.endsWith(".md") ||
        !resolved.all { it.isLetterOrDigit() || it in "/.-_" }
    ) return null
    val base = projectUrl(repository) ?: return null
    return webUrl("$base/blob/HEAD/$resolved${raw.removePrefix(path)}")?.let(DocumentLink::External)
}
