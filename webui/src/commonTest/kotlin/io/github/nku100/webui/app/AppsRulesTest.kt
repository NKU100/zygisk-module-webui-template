package io.github.nku100.webui.app

import io.github.nku100.webui.platform.PackageInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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
    fun packageNameAndReverseSortingKeepTargetsFirst() {
        val targets = setOf("com.example.zeta", "com.example.beta")

        val byPackage = sortPackages(
            packages = packages,
            targetPackages = targets,
            sortConfig = AppSortConfig(sortType = AppSortType.PACKAGE_NAME),
        )
        assertEquals(
            listOf(
                "com.example.beta",
                "com.example.zeta",
                "com.example.alpha",
                "com.system.hidden",
                "com.system.settings",
            ),
            byPackage.map { it.packageName },
        )

        val reversed = sortPackages(
            packages = packages,
            targetPackages = targets,
            sortConfig = AppSortConfig(sortType = AppSortType.PACKAGE_NAME, reversed = true),
        )
        assertEquals(
            listOf(
                "com.example.zeta",
                "com.example.beta",
                "com.system.settings",
                "com.system.hidden",
                "com.example.alpha",
            ),
            reversed.map { it.packageName },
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

    @Test
    fun configuredAppsStayVisibleAndSortAfterTargetedApps() {
        val targets = setOf("com.example.zeta")
        val configured = setOf("com.system.settings", "com.example.beta")

        val visible = filterDisplayPackages(
            packages = packages,
            showSystemApps = false,
            targetPackages = targets,
            configuredPackages = configured,
        ).map { it.packageName }
        assertEquals(
            setOf(
                "com.system.settings",
                "com.example.zeta",
                "com.example.alpha",
                "com.example.beta",
            ),
            visible.toSet(),
        )
        assertFalse("com.system.hidden" in visible)

        val sorted = sortPackages(
            packages = packages,
            targetPackages = targets,
            configuredPackages = configured,
        )
        assertEquals(
            listOf(
                "com.example.zeta",
                "com.example.beta",
                "com.system.settings",
                "com.example.alpha",
                "com.system.hidden",
            ),
            sorted.map { it.packageName },
        )
    }

    @Test
    fun reverseSortKeepsTargetedAndConfiguredTiers() {
        val sorted = sortPackages(
            packages = packages,
            targetPackages = setOf("com.example.zeta"),
            sortConfig = AppSortConfig(sortType = AppSortType.PACKAGE_NAME, reversed = true),
            configuredPackages = setOf("com.system.settings", "com.example.beta"),
        )

        assertEquals(
            listOf(
                "com.example.zeta",
                "com.system.settings",
                "com.example.beta",
                "com.system.hidden",
                "com.example.alpha",
            ),
            sorted.map { it.packageName },
        )
    }

    @Test
    fun searchKeepsConfiguredAppsInConfiguredTier() {
        val results = searchPackages(
            packages = packages,
            query = "sys",
            targetPackages = setOf("com.example.zeta"),
            configuredPackages = setOf("com.system.settings"),
        )

        assertEquals(
            listOf("com.system.settings", "com.system.hidden"),
            results.map { it.packageName },
        )
    }
}
