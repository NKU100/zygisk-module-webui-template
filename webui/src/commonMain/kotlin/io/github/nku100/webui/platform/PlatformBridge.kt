package io.github.nku100.webui.platform

import androidx.compose.runtime.Stable

/**
 * Result of executing a shell command.
 */
data class ShellResult(val errno: Int, val stdout: String, val stderr: String)

/**
 * Represents a package (app) on the device.
 * [iconModel] is platform-specific: a URI string on wasmJs, a Bitmap/Drawable on Android.
 */
@Stable
data class PackageInfo(
    val packageName: String,
    val label: String = packageName,
    val iconModel: Any? = null,
    val isSystemApp: Boolean = false,
)

/**
 * Whether the current platform is the Android APK rather than the KernelSU WebView.
 */
expect val isAndroidPlatform: Boolean

enum class PlatformKind {
    ANDROID,
    KERNELSU_WEBVIEW,
}

expect val platformKind: PlatformKind

/**
 * Validates the host and performs pre-viewport setup such as enabling edge-to-edge.
 */
expect fun preparePlatformHost(): HostSupport

/**
 * Open a URL in the platform's default browser/handler.
 * - Android: uses Intent.ACTION_VIEW
 * - wasmJs: invokes Android activity start through ksu.exec
 */
expect fun openUrl(url: String)

/**
 * Platform abstraction for KernelSU / Root operations.
 * - wasmJs: bridges to window.ksu via JS interop
 * - Android: executes commands via root shell
 */
expect object PlatformBridge {
    /** Execute a shell command with root privileges. */
    suspend fun exec(command: String): ShellResult

    /** Show a toast message. */
    fun toast(message: String)

    /** List installed packages on the device. */
    suspend fun listPackages(): List<PackageInfo>

    /** Read text content from a file path. */
    suspend fun readFile(path: String): String

    /** Read the last [maxLines] lines of a text file. */
    suspend fun readFileTail(path: String, maxLines: Int): String

    /** Whether a file or directory exists at the supplied path. */
    suspend fun fileExists(path: String): Boolean

    /** List entry names in a directory. */
    suspend fun listDirectory(path: String): List<String>

    /** Write text content to a file path. */
    suspend fun writeFile(path: String, content: String)

    /** Truncate a file to empty. */
    suspend fun clearFile(path: String)

    /** Delete a file path. */
    suspend fun deleteFile(path: String)
}
