package io.github.nku100.webui.ui.screen.home

import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.RootImplementation

internal fun ModuleMetadata.forDisplay(fallbackName: String): ModuleMetadata =
    if (name.isBlank()) copy(name = fallbackName) else this

internal fun RootEnvironment.description(unknown: String): String {
    val name = when (implementation) {
        RootImplementation.KERNEL_SU -> "KernelSU"
        RootImplementation.MAGISK -> "Magisk"
        RootImplementation.APATCH -> "APatch"
        RootImplementation.UNKNOWN -> return unknown
    }
    // su -v commonly returns a version followed by a provider suffix, e.g. 3.3.2:KernelSU.
    val label = version.substringBefore(':').trim()
    return when {
        label.isBlank() -> name
        label.startsWith(name, ignoreCase = true) -> label
        else -> "$name $label"
    }
}
