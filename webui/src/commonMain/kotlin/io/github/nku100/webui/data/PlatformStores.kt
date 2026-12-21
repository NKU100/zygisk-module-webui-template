package io.github.nku100.webui.data

import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.platform.PlatformBridge
import io.github.nku100.webui.platform.ShellResult

interface FileStore {
    suspend fun exists(path: String): Boolean
    suspend fun read(path: String): String
    suspend fun write(path: String, content: String)
}

interface CommandRunner {
    suspend fun exec(command: String): ShellResult
}

interface PackageInventory {
    suspend fun listPackages(): List<PackageInfo>
}

object PlatformFileStore : FileStore {
    override suspend fun exists(path: String): Boolean = PlatformBridge.fileExists(path)

    override suspend fun read(path: String): String = PlatformBridge.readFile(path)

    override suspend fun write(path: String, content: String) {
        PlatformBridge.writeFile(path, content)
    }
}

object PlatformCommandRunner : CommandRunner {
    override suspend fun exec(command: String): ShellResult = PlatformBridge.exec(command)
}

object PlatformPackageInventory : PackageInventory {
    override suspend fun listPackages(): List<PackageInfo> = PlatformBridge.listPackages()
}
