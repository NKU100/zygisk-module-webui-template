package io.github.nku100.webui.data

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.random.Random

private fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"

private const val STALE_SNAPSHOT = 73

// Lock a stable sibling, never the inode replaced by mv. Every command runs in a separate shell.
internal suspend fun publishUnderLock(path: String, commands: CommandRunner, body: String): Boolean {
    val result = commands.exec(
        """
        (
          set -e
          umask 077
          {
            flock 9
            $body
          } 9>${quote("$path.lock")}
        )
        """.trimIndent(),
    )
    if (result.errno == STALE_SNAPSHOT) return false
    check(result.errno == 0) { result.stderr.ifBlank { "Configuration write failed (${result.errno})" } }
    return true
}

internal suspend fun replaceConfigFile(
    path: String,
    expected: String?,
    content: String,
    files: FileStore,
    commands: CommandRunner,
): Boolean {
    val prefix = "$path.tmp-${Random.nextLong().toULong().toString(16)}-${Random.nextLong().toULong().toString(16)}"
    val target = quote(path)
    val original = quote("$prefix.before")
    val pending = quote("$prefix.next")
    val cleanup = "rm -f $original $pending"
    var completed = false
    try {
        val verify = if (expected == null) {
            "[ ! -e $target ] || exit $STALE_SNAPSHOT"
        } else {
            files.write("$prefix.before", expected)
            """
            [ -e $target ] || exit $STALE_SNAPSHOT
            [ -f $target ] || exit 1
            cmp -s $original $target || { [ "$?" = 1 ] && exit $STALE_SNAPSHOT; exit 1; }
            """.trimIndent()
        }
        files.write("$prefix.next", content)
        val committed = publishUnderLock(
            path, commands,
            """
            trap ${quote(cleanup)} EXIT
            [ ! -L $target ] || exit 1
            $verify
            chmod 600 $pending
            mv -T $pending $target
            """.trimIndent(),
        )
        completed = true
        return committed
    } finally {
        if (!completed) withContext(NonCancellable) { runCatching { commands.exec(cleanup) } }
    }
}
