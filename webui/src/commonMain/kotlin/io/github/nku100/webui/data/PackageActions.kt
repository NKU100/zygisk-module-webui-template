package io.github.nku100.webui.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

class PackageActions(
    private val scope: CoroutineScope,
    private val commands: CommandRunner,
    private val toast: (String) -> Unit,
) {
    fun launch(packageName: String) = runPackageCommand(packageName, ::launchPackageCommand)

    fun forceStop(packageName: String) = runPackageCommand(packageName, ::forceStopPackageCommand)

    fun restart(packageName: String) = runPackageCommand(packageName, ::restartPackageCommand)

    private fun runPackageCommand(
        packageName: String,
        commandBuilder: (String) -> String,
    ) {
        val command = try {
            commandBuilder(packageName)
        } catch (_: IllegalArgumentException) {
            toast("Invalid package name")
            return
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = commands.exec(command)
                if (result.errno != 0) {
                    toast(
                        "Package action failed: " +
                            result.stderr.ifBlank { "errno=${result.errno}" }
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                toast("Package action failed: ${error.message ?: "unknown error"}")
            }
        }
    }
}

internal fun validatePackageName(packageName: String): String {
    require(PACKAGE_NAME_PATTERN.matches(packageName)) { "Invalid package name: $packageName" }
    return packageName
}

internal fun launchPackageCommand(packageName: String): String {
    val quoted = shellQuote(validatePackageName(packageName))
    return "cmd package resolve-activity --brief $quoted | tail -n 1 | xargs cmd activity start-activity -n"
}

internal fun forceStopPackageCommand(packageName: String): String {
    val quoted = shellQuote(validatePackageName(packageName))
    return "am force-stop $quoted"
}

internal fun restartPackageCommand(packageName: String): String {
    val valid = validatePackageName(packageName)
    return "${forceStopPackageCommand(valid)} && ${launchPackageCommand(valid)}"
}

internal fun shellQuote(value: String): String = "'${value.replace("'", "'\\''")}'"

private val PACKAGE_NAME_PATTERN =
    Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")
