package io.github.nku100.webui.data

import io.github.nku100.webui.platform.ShellResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ConfigPublicationTest {
    private class Staging : FileStore, CommandRunner {
        val staged = mutableMapOf<String, String>()
        val commands = mutableListOf<String>()
        var failWrite: Throwable? = null
        var publishError = 0

        override suspend fun exists(path: String) = path in staged
        override suspend fun read(path: String) = staged.getValue(path)

        override suspend fun write(path: String, content: String) {
            staged[path] = content
            if (path.endsWith(".next")) failWrite?.let { throw it }
        }

        override suspend fun exec(command: String): ShellResult {
            commands += command
            return ShellResult(publishError, "", "")
        }
    }

    @Test
    fun cancelledStagingOnlyCleansUpPrivateFiles() = runBlocking {
        val staging = Staging().apply { failWrite = CancellationException("cancelled") }
        assertFailsWith<CancellationException> {
            replaceConfigFile("config.json", "original", "candidate", staging, staging)
        }
        assertEquals(listOf("original", "candidate"), staging.staged.values.toList())
        assertTrue(staging.staged.keys.all { it.startsWith("config.json.tmp-") })
        val cleanup = staging.commands.single()
        assertTrue(cleanup.startsWith("rm -f "))
        assertTrue(staging.staged.keys.all { it in cleanup })
    }

    @Test
    fun commandErrorDoesNotMasqueradeAsAStaleSnapshot() = runBlocking {
        val staging = Staging().apply { publishError = 1 }
        assertFailsWith<IllegalStateException> {
            replaceConfigFile("config.json", null, "candidate", staging, staging)
        }
        assertEquals(listOf("candidate"), staging.staged.values.toList())
        assertTrue(staging.commands.last().startsWith("rm -f "))
    }
}
