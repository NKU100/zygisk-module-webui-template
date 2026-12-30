package io.github.nku100.webui.data

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

/**
 * Module configuration stored as JSON.
 * Extensible: add new fields as needed for your module.
 */
@Stable
@Serializable
data class ModuleConfig(
    /** Package names that this module should target. */
    val targetPackages: List<String> = emptyList(),
    /** Whether the module is enabled. */
    val enabled: Boolean = true,
    /** Per-package settings. Key is packageName. */
    val packageSettings: Map<String, PackageSettings> = emptyMap(),
    /** Theme mode: FOLLOW_SYSTEM, LIGHT, DARK */
    val themeMode: String = "FOLLOW_SYSTEM",
    /** Use system dynamic colors instead of the default Miuix palette. */
    val enableMonet: Boolean = false,
    /** Scale all Miuix UI dimensions and text, from 80% to 110%. */
    val pageScale: Float = 1f,
    /** Show the selected target app count on the Apps tab. */
    val enableNavigationBadge: Boolean = true,
    /** Enable blur effects */
    val enableBlur: Boolean = true,
    /** Enable floating bottom bar */
    val enableFloatingBottomBar: Boolean = true,
    /** Enable glass effect on floating bottom bar */
    val enableFloatingBottomBarBlur: Boolean = true,
)

fun ModuleConfig.withNormalizedTargetPackages(): ModuleConfig {
    val uniqueTargetPackages = targetPackages.distinct()
    return if (uniqueTargetPackages == targetPackages) this else copy(targetPackages = uniqueTargetPackages)
}

fun ModuleConfig.withTargetPackageEnabled(packageName: String, enabled: Boolean): ModuleConfig {
    val normalized = withNormalizedTargetPackages()
    val targetPackages = normalized.targetPackages
    val updatedTargetPackages = when {
        enabled && packageName in targetPackages -> targetPackages
        enabled -> targetPackages + packageName
        else -> targetPackages - packageName
    }
    return if (updatedTargetPackages == targetPackages) normalized else normalized.copy(targetPackages = updatedTargetPackages)
}

/**
 * Per-package settings. Extend with module-specific fields.
 */
@Serializable
data class PackageSettings(
    /** Log level: DEBUG, INFO, WARN */
    val logLevel: String = "INFO",
    /** Custom log tag. Defaults to the app's short package name. */
    val logTag: String = "",
    /** Whether to dump the call stack trace in log output. */
    val dumpStackTrace: Boolean = false,
    /** Optional note/description for this package. */
    val note: String = "",
)

internal fun PackageSettings.mergeEdits(before: PackageSettings, requested: PackageSettings) = copy(
    logLevel = mergeField(before.logLevel, requested.logLevel, logLevel),
    logTag = mergeField(before.logTag, requested.logTag, logTag),
    dumpStackTrace = mergeField(before.dumpStackTrace, requested.dumpStackTrace, dumpStackTrace),
    note = mergeField(before.note, requested.note, note),
)

/** Package names with at least one non-default per-package setting. */
fun ModuleConfig.configuredPackages(): Set<String> =
    packageSettings.filterValues { it != PackageSettings() }.keys.toSet()
