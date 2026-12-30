package io.github.nku100.webui.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

abstract class TestConfigFileStore : ConfigFileStore {
    private val lock = Mutex()

    override suspend fun replaceIfUnchanged(path: String, expected: String?, content: String): Boolean =
        lock.withLock {
            val current = if (exists(path)) read(path) else null
            if (current != expected) return@withLock false
            write(path, content)
            true
        }
}
