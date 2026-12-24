package io.github.nku100.webui.data

import io.github.nku100.webui.platform.ShellResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PackageActionsTest {
    private class FakeCommandRunner(
        var result: ShellResult = ShellResult(0, "", ""),
        var failure: Throwable? = null,
    ) : CommandRunner {
        val commands = mutableListOf<String>()

        override suspend fun exec(command: String): ShellResult {
            commands += command
            failure?.let { throw it }
            return result
        }
    }

    @Test
    fun acceptsOnlyShellSafeAndroidPackageNames() {
        assertEquals("com.example.app", validatePackageName("com.example.app"))
        assertEquals("com.example_2.app", validatePackageName("com.example_2.app"))
        for (invalid in listOf(
            "",
            " ",
            "com.example.app; reboot",
            "com.example.app'",
            "com.example.app\"",
            "com.example.app\n",
            " com.example.app",
            "com.example.app ",
            "-com.example.app",
            "com",
        )) {
            assertFailsWith<IllegalArgumentException>(invalid) {
                validatePackageName(invalid)
            }
        }
    }

    @Test
    fun commandBuildersQuotePackageNames() {
        val packageName = "com.example.app"
        assertEquals(
            "cmd package resolve-activity --brief 'com.example.app' | tail -n 1 | xargs cmd activity start-activity -n",
            launchPackageCommand(packageName),
        )
        assertEquals("am force-stop 'com.example.app'", forceStopPackageCommand(packageName))
        assertEquals(
            "am force-stop 'com.example.app' && " +
                "cmd package resolve-activity --brief 'com.example.app' | " +
                "tail -n 1 | xargs cmd activity start-activity -n",
            restartPackageCommand(packageName),
        )
    }

    @Test
    fun invalidNamesNeverReachShellAndReportToast() {
        val runner = FakeCommandRunner()
        val toasts = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob())
        val actions = PackageActions(scope, runner, toasts::add)

        actions.launch("com.example.app;reboot")
        actions.forceStop("com.example.app'")
        actions.restart("")

        assertTrue(runner.commands.isEmpty())
        assertEquals(3, toasts.size)
        scope.cancel()
    }

    @Test
    fun failedCommandReportsError() {
        val runner = FakeCommandRunner(ShellResult(1, "", "denied"))
        val toasts = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob())
        val actions = PackageActions(scope, runner, toasts::add)

        actions.forceStop("com.example.app")

        assertEquals(listOf("am force-stop 'com.example.app'"), runner.commands)
        assertEquals(1, toasts.size)
        assertTrue(toasts.single().contains("denied"))
        scope.cancel()
    }

    @Test
    fun commandThrowableReportsError() {
        val runner = FakeCommandRunner(failure = Throwable("bridge unavailable"))
        val toasts = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob())
        val actions = PackageActions(scope, runner, toasts::add)

        actions.forceStop("com.example.app")

        assertEquals(listOf("am force-stop 'com.example.app'"), runner.commands)
        assertEquals(1, toasts.size)
        assertTrue(toasts.single().contains("bridge unavailable"))
        scope.cancel()
    }
}
