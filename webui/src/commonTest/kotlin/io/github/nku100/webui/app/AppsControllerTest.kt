package io.github.nku100.webui.app

import io.github.nku100.webui.data.PackageInventory
import io.github.nku100.webui.data.PackageRepository
import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.ui.component.SearchResultStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppsControllerTest {
    private class FakeInventory : PackageInventory {
        var packages: List<PackageInfo> = emptyList()
        var failure: Throwable? = null

        override suspend fun listPackages(): List<PackageInfo> {
            failure?.let { throw it }
            return packages
        }
    }

    private val inventory = listOf(
        PackageInfo("com.example.zeta", label = "Zeta"),
        PackageInfo("com.example.alpha", label = "Alpha"),
        PackageInfo("com.system.settings", label = "Settings", isSystemApp = true),
        PackageInfo("com.system.keep", label = "Keep", isSystemApp = true),
    )

    @Test
    fun installedTargetCountUsesOnlyInstalledTargetsRegardlessOfFilters() = runBlocking {
        val fake = FakeInventory().apply { packages = inventory + inventory.first() }
        val controller = createController(fake, this)
        controller.updateProfilePackages(
            targetPackages = listOf("com.system.keep", "com.example.zeta", "com.example.zeta", "com.missing"),
            configuredPackages = listOf("com.example.alpha"),
        )
        controller.load()
        yield()
        assertEquals(2, controller.state.value.installedTargetCount)

        controller.toggleShowSystemApps()
        controller.onQueryChanged("alpha")
        assertEquals(listOf("com.example.alpha"), controller.state.value.searchResults.map { it.packageName })
        assertEquals(2, controller.state.value.installedTargetCount)

        controller.updateTargetPackages(listOf("com.missing"))
        assertEquals(0, controller.state.value.installedTargetCount)
    }

    @Test
    fun installedTargetCountTracksSuccessfulRefreshesWithoutDroppingSavedTargets() = runBlocking {
        val fake = FakeInventory()
        val controller = createController(fake, this)
        controller.updateTargetPackages(listOf("com.example.zeta"))
        assertNull(controller.state.value.installedTargetCount)
        controller.load()
        yield()
        assertNull(controller.state.value.installedTargetCount)

        fake.packages = inventory
        controller.refresh()
        yield()
        assertEquals(1, controller.state.value.installedTargetCount)

        fake.failure = IllegalStateException("offline")
        controller.refresh()
        yield()
        assertEquals(1, controller.state.value.installedTargetCount)

        fake.failure = null
        fake.packages = inventory.filterNot { it.packageName == "com.example.zeta" }
        controller.refresh()
        yield()
        assertEquals(0, controller.state.value.installedTargetCount)
        assertEquals(setOf("com.example.zeta"), controller.state.value.targetPackages)

        fake.packages = inventory
        controller.refresh()
        yield()
        assertEquals(1, controller.state.value.installedTargetCount)
    }

    @Test
    fun emptyInventoryIsAFailureNotEmptySuccess() = runBlocking {
        val fake = FakeInventory()
        val controller = createController(fake, this)

        controller.load()
        yield()

        val state = controller.state.value
        assertTrue(state.packageListFailed)
        assertTrue(state.hasLoaded)
        assertFalse(state.loading)
        assertTrue(state.packages.isEmpty())
    }

    @Test
    fun throwableInventoryFailureFinishesLoading() = runBlocking {
        val fake = FakeInventory().apply { failure = Throwable("listPackages unavailable") }
        val controller = createController(fake, this)

        controller.load()
        yield()

        val state = controller.state.value
        assertTrue(state.packageListFailed)
        assertFalse(state.loading)
        assertTrue(state.hasLoaded)
    }

    @Test
    fun refreshFailureRetainsPreviousPackagesAndFlagsRetry() = runBlocking {
        val fake = FakeInventory().apply { packages = inventory }
        val controller = createController(fake, this)
        controller.load()
        yield()

        fake.failure = IllegalStateException("offline")
        controller.refresh()
        yield()

        val state = controller.state.value
        assertEquals(inventory.map { it.packageName }.toSet(), state.packages.map { it.packageName }.toSet())
        assertTrue(state.packageListFailed)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun queryUpdatesImmediatelyAndClearResetsDefault() = runBlocking {
        val fake = FakeInventory().apply { packages = inventory }
        val controller = createController(fake, this)
        controller.load()
        yield()

        controller.onQueryChanged("tele")
        assertEquals("tele", controller.state.value.search.query)
        assertEquals(SearchResultStatus.Empty, controller.state.value.search.resultStatus)

        controller.onQueryChanged("zeta")
        assertEquals(listOf("com.example.zeta"), controller.state.value.searchResults.map { it.packageName })
        assertEquals(SearchResultStatus.Results, controller.state.value.search.resultStatus)

        controller.clearSearch()
        assertEquals("", controller.state.value.search.query)
        assertEquals(SearchResultStatus.Default, controller.state.value.search.resultStatus)
        assertTrue(controller.state.value.searchResults.isEmpty())
    }

    @Test
    fun targetUpdatesRefilterAndResortPackages() = runBlocking {
        val fake = FakeInventory().apply { packages = inventory }
        val controller = createController(fake, this)
        controller.load()
        yield()

        controller.updateTargetPackages(setOf("com.system.keep", "com.example.zeta"))

        val state = controller.state.value
        assertEquals(setOf("com.system.keep", "com.example.zeta"), state.targetPackages)
        assertEquals(
            listOf("com.system.keep", "com.example.zeta", "com.example.alpha"),
            state.visiblePackages.map { it.packageName },
        )
        assertFalse("com.system.settings" in state.visiblePackages.map { it.packageName })

        controller.toggleShowSystemApps()
        assertEquals(4, controller.state.value.visiblePackages.size)
    }

    @Test
    fun configuredAppsStayVisibleAndSortAfterTargets() = runBlocking {
        val fake = FakeInventory().apply { packages = inventory }
        val controller = createController(fake, this)
        controller.load()
        yield()

        controller.updateProfilePackages(
            targetPackages = setOf("com.example.zeta"),
            configuredPackages = setOf("com.system.keep", "com.example.alpha"),
        )

        val state = controller.state.value
        assertEquals(setOf("com.example.zeta"), state.targetPackages)
        assertEquals(setOf("com.system.keep", "com.example.alpha"), state.configuredPackages)
        assertEquals(
            listOf("com.example.zeta", "com.example.alpha", "com.system.keep"),
            state.visiblePackages.map { it.packageName },
        )
        assertFalse("com.system.settings" in state.visiblePackages.map { it.packageName })

        controller.toggleShowSystemApps()
        assertEquals(
            listOf("com.example.zeta", "com.example.alpha", "com.system.keep", "com.system.settings"),
            controller.state.value.visiblePackages.map { it.packageName },
        )

        controller.onQueryChanged("keep")
        assertEquals(
            listOf("com.system.keep"),
            controller.state.value.searchResults.map { it.packageName },
        )

        controller.updateConfiguredPackages(emptyList())
        assertEquals(setOf("com.example.zeta"), controller.state.value.targetPackages)
        assertTrue(controller.state.value.configuredPackages.isEmpty())
    }

    @Test
    fun updateSortConfigReordersVisiblePackages() = runBlocking {
        val fake = FakeInventory().apply {
            packages = listOf(
                PackageInfo("com.example.zeta", label = "Alpha"),
                PackageInfo("com.example.alpha", label = "Zeta"),
                PackageInfo("com.example.middle", label = "Middle"),
            )
        }
        val controller = createController(fake, this)
        controller.load()
        yield()

        assertEquals(
            listOf("com.example.zeta", "com.example.middle", "com.example.alpha"),
            controller.state.value.visiblePackages.map { it.packageName },
        )

        controller.updateSortConfig(AppSortConfig(sortType = AppSortType.PACKAGE_NAME))
        assertEquals(
            listOf("com.example.alpha", "com.example.middle", "com.example.zeta"),
            controller.state.value.visiblePackages.map { it.packageName },
        )

        controller.updateSortConfig(
            AppSortConfig(sortType = AppSortType.PACKAGE_NAME, reversed = true)
        )
        controller.updateTargetPackages(setOf("com.example.middle"))
        assertEquals(
            listOf("com.example.middle", "com.example.zeta", "com.example.alpha"),
            controller.state.value.visiblePackages.map { it.packageName },
        )
    }

    private fun createController(
        inventory: FakeInventory,
        scope: CoroutineScope,
    ): AppsController =
        AppsController(
            packages = PackageRepository(inventory),
            scope = scope,
        )
}
