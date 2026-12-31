package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable

data class DeviceInfo(
    val model: String = "",
    val release: String = "",
    val api: Int? = null,
) {
    companion object {
        internal fun fromProperties(stdout: String): DeviceInfo {
            // Each property owns one line, including the empty ones.
            val lines = stdout.lines()
            fun field(index: Int) = lines.getOrNull(index)?.trim().orEmpty()
            return DeviceInfo(
                model = field(0).ifBlank { field(1) },
                release = field(2),
                api = field(3).toIntOrNull()?.takeIf { it > 0 },
            )
        }
    }
}

internal expect suspend fun readDeviceInfo(): DeviceInfo

internal expect suspend fun copyText(text: String): Boolean

@Composable
internal expect fun HostVisibilityEffect(onChange: (Boolean) -> Unit)
