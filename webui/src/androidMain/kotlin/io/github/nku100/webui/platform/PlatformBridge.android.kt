package io.github.nku100.webui.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

actual val isAndroidPlatform: Boolean = true

actual val platformKind: PlatformKind = PlatformKind.ANDROID

actual fun preparePlatformHost(): HostSupport = HostSupport.Supported

actual fun openUrl(url: String) {
    val context = PlatformBridge.appContext ?: return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

actual object PlatformBridge {
    // Set by the Activity on creation
    var appContext: Context? = null
    var toastCallback: ((String) -> Unit)? = null

    /** Escape a value for safe use as a shell argument (wraps in single quotes). */
    private fun shellEscape(arg: String): String =
        "'${arg.replace("'", "'\\''")}'"

    actual suspend fun exec(command: String): ShellResult = executeRootCommand(command, 60)

    private suspend fun executeRootCommand(
        command: String,
        timeoutSeconds: Long,
        input: String? = null,
    ): ShellResult = withContext(Dispatchers.IO) {
        try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            try {
                coroutineScope {
                    val stdout = async(Dispatchers.IO) { process.inputStream.bufferedReader().use { it.readText() } }
                    val stderr = async(Dispatchers.IO) { process.errorStream.bufferedReader().use { it.readText() } }
                    val stdin = input?.let { text ->
                        async(Dispatchers.IO) {
                            process.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                        }
                    }
                    if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                        ShellResult(-1, stdout.await(), "Root command timed out: ${stderr.await()}")
                    } else {
                        stdin?.await()
                        ShellResult(process.exitValue(), stdout.await(), stderr.await())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ShellResult(-1, "", e.message ?: "Unknown error")
            } finally {
                process.destroy()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ShellResult(-1, "", e.message ?: "Failed to execute su")
        }
    }

    actual fun toast(message: String) {
        toastCallback?.invoke(message)
    }

    actual suspend fun listPackages(): List<PackageInfo> = withContext(Dispatchers.IO) {
        val packages = RootAccess.packages(userId = android.os.Process.myUid() / 100000)
        val pm = appContext?.packageManager ?: return@withContext packages
        packages.map { pkg ->
            try {
                val info = pm.getApplicationInfo(pkg.packageName, 0)
                pkg.copy(label = info.loadLabel(pm).toString(), iconModel = info)
            } catch (_: Exception) {
                pkg
            }
        }.sortedBy { it.label.lowercase() }
    }

    actual suspend fun readFile(path: String): String = withContext(Dispatchers.IO) {
        val result = exec("cat ${shellEscape(path)}")
        if (result.errno != 0) {
            throw IllegalStateException(
                "Failed to read $path: ${result.stderr.ifBlank { "errno=${result.errno}" }}"
            )
        }
        result.stdout
    }

    actual suspend fun readFileTail(path: String, maxLines: Int): String =
        tailLinesText(readFile(path), maxLines)

    actual suspend fun fileExists(path: String): Boolean {
        // su can return 1 before running the shell, just like a negative test -e.
        val result = exec("if test -e ${shellEscape(path)}; then echo exists; else echo missing; fi")
        return RootAccess.parseFileExists(result)
    }

    actual suspend fun listDirectory(path: String): List<String> = withContext(Dispatchers.IO) {
        val result = exec("ls -1 ${shellEscape(path)}")
        if (result.errno != 0) {
            if (!fileExists(path)) return@withContext emptyList()
            throw IllegalStateException(
                "Failed to list $path: ${result.stderr.ifBlank { "errno=${result.errno}" }}"
            )
        }
        result.stdout.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    }

    actual suspend fun writeFile(path: String, content: String) {
        // A large profile list exceeds the single-argument limit of su -c.
        val result = executeRootCommand("umask 077; cat > ${shellEscape(path)}", 60, content)
        check(result.errno == 0) {
            "Failed to write $path: ${result.stderr.ifBlank { "errno=${result.errno}" }}"
        }
    }

    actual suspend fun clearFile(path: String) {
        writeFile(path, "")
    }

    actual suspend fun deleteFile(path: String) {
        withContext(Dispatchers.IO) {
            val result = exec("rm -f ${shellEscape(path)}")
            if (result.errno != 0) {
                throw IllegalStateException(
                    "Failed to delete $path: ${result.stderr.ifBlank { "errno=${result.errno}" }}"
                )
            }
        }
    }
}
