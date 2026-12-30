package io.github.nku100.webui.data

import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.platform.PlatformBridge
import io.github.nku100.webui.platform.ShellResult

interface FileStore {
    suspend fun exists(path: String): Boolean
    suspend fun read(path: String): String
    suspend fun write(path: String, content: String)
}

interface ConfigFileStore : FileStore {
    /** A null expectation requires the file to be absent. Only a stale snapshot returns false. */
    suspend fun replaceIfUnchanged(path: String, expected: String?, content: String): Boolean
}

interface LogFileStore {
    suspend fun list(path: String): List<String>
    suspend fun readTail(path: String, maxLines: Int): String
    suspend fun clear(path: String)
    suspend fun delete(path: String)
}

interface CommandRunner {
    suspend fun exec(command: String): ShellResult
}

interface PackageInventory {
    suspend fun listPackages(): List<PackageInfo>
}

object PlatformFileStore : ConfigFileStore {
    override suspend fun exists(path: String): Boolean = PlatformBridge.fileExists(path)

    override suspend fun read(path: String): String = PlatformBridge.readFile(path)

    override suspend fun write(path: String, content: String) {
        PlatformBridge.writeFile(path, content)
    }

    override suspend fun replaceIfUnchanged(path: String, expected: String?, content: String): Boolean =
        replaceConfigFile(path, expected, content, this, PlatformCommandRunner)
}

object PlatformLogFileStore : LogFileStore {
    override suspend fun list(path: String): List<String> = PlatformBridge.listDirectory(path)

    override suspend fun readTail(path: String, maxLines: Int): String =
        PlatformBridge.readFileTail(path, maxLines)

    override suspend fun clear(path: String) {
        PlatformBridge.clearFile(path)
    }

    override suspend fun delete(path: String) {
        PlatformBridge.deleteFile(path)
    }
}

object PlatformCommandRunner : CommandRunner {
    override suspend fun exec(command: String): ShellResult = PlatformBridge.exec(command)
}

object PlatformPackageInventory : PackageInventory {
    override suspend fun listPackages(): List<PackageInfo> = PlatformBridge.listPackages()
}
