package io.github.nku100.webui.app

import io.github.nku100.webui.platform.PackageInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class AppsRulesTest {
    private val packages = listOf(
        PackageInfo("com.system.settings", label = "Settings", isSystemApp = true),
        PackageInfo("com.system.hidden", label = "System UI", isSystemApp = true),
        PackageInfo("com.example.zeta", label = "Zeta"),
        PackageInfo("com.example.alpha", label = "alpha"),
        PackageInfo("com.example.beta", label = "Beta"),
    )

    @Test
    fun systemAppsStayHiddenUnlessTargeted() {
        val visible = filterDisplayPackages(
            packages = packages,
            showSystemApps = false,
            targetPackages = setOf("com.system.settings"),
        )

        val names = visible.map { it.packageName }
        assertEquals(true, "com.system.settings" in names)
        assertEquals(false, "com.system.hidden" in names)
    }

    @Test
    fun targetedAppsSortFirstThenByLowercaseLabel() {
        val sorted = sortPackages(
            packages,
            targetPackages = setOf("com.example.zeta", "com.example.beta"),
        )

        assertEquals(
            listOf(
                "com.example.beta",
                "com.example.zeta",
                "com.example.alpha",
                "com.system.settings",
                "com.system.hidden",
            ),
            sorted.map { it.packageName },
        )
    }

    @Test
    fun searchMatchesLabelOrPackageIgnoringCaseAndKeepsTargetOrder() {
        val byLabel = searchPackages(
            packages = packages,
            query = "ZET",
            targetPackages = setOf("com.example.zeta"),
        )
        assertEquals(listOf("com.example.zeta"), byLabel.map { it.packageName })

        val byPackage = searchPackages(
            packages = packages,
            query = "SYSTEM",
            targetPackages = setOf("com.system.settings"),
        )
        assertEquals(
            listOf("com.system.settings", "com.system.hidden"),
            byPackage.map { it.packageName },
        )
    }
}
