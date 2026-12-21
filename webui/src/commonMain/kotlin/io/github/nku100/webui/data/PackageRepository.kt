package io.github.nku100.webui.data

import io.github.nku100.webui.platform.PackageInfo

class PackageRepository(
    private val inventory: PackageInventory,
) {
    suspend fun listPackages(): List<PackageInfo> {
        val packages = inventory.listPackages()
        check(packages.isNotEmpty()) { "Application inventory is empty" }
        return packages.distinctBy { it.packageName }
    }
}
