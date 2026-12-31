package io.github.nku100.webui.ui.util

internal fun projectUrl(repository: String): String? =
    webUrl(repository.trimEnd('/'))?.takeUnless { '?' in it || '#' in it }

internal fun webUrl(url: String): String? {
    val value = url.trim()
    if (value.length > 2048 || value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
    val match = Regex("(?i)^(https?)://([^/?#]+)(?:[/?#].*)?$").matchEntire(value) ?: return null
    val authority = match.groupValues[2]
    if ('@' in authority || authority.startsWith('.') || authority.endsWith('.')) return null
    val ipv6 = Regex("^\\[([A-Fa-f0-9:.]+)](?::([0-9]{1,5}))?$").matchEntire(authority)
    val hostAndPort = ipv6 ?: Regex("^([A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?)(?::([0-9]{1,5}))?$").matchEntire(authority) ?: return null
    val host = hostAndPort.groupValues[1]
    if (ipv6 == null && (host.contains("..") || host.split('.').any { it.startsWith('-') || it.endsWith('-') })) return null
    hostAndPort.groupValues[2].takeIf(String::isNotEmpty)?.toIntOrNull()?.let { if (it !in 1..65535) return null }
    return value.replace("'", "%27")
}
