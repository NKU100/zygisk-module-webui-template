package io.github.nku100.webui.ui.screen.home

import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.platform.DeviceInfo
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.RootImplementation
import io.github.nku100.webui.ui.util.projectUrl
import io.github.nku100.webui.ui.shell.navigationBadgeLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomePresentationTest {
    @Test
    fun metadataFallsBackPerFieldWithoutInventingVersionOrAuthor() {
        assertEquals(ModuleMetadata(name = "Downstream"), ModuleMetadata(name = " ").forDisplay("Downstream"))
        val metadata = ModuleMetadata(name = "Installed", version = "v21", author = "Publisher")
        assertEquals(metadata, metadata.forDisplay("Build name"))
        assertEquals("v21", metadata.copy(name = "").forDisplay("Build name").version)
    }

    @Test
    fun rootNameIsNotRepeatedWhenSuIncludesItInItsVersion() {
        assertEquals("KernelSU 3.3.2", RootEnvironment(true, RootImplementation.KERNEL_SU, "KernelSU 3.3.2").description("?"))
        assertEquals("KernelSU 3.3.2", RootEnvironment(true, RootImplementation.KERNEL_SU, "3.3.2").description("?"))
        assertEquals("KernelSU 3.3.2", RootEnvironment(true, RootImplementation.KERNEL_SU, "3.3.2:KernelSU").description("?"))
        assertEquals("Magisk", RootEnvironment(true, RootImplementation.MAGISK).description("?"))
        assertEquals("Unknown", RootEnvironment(available = true).description("Unknown"))
    }

    @Test
    fun incompleteDevicePropertiesDoNotShiftFieldsOrInventApiLevels() {
        assertEquals(DeviceInfo("Redmi K70 Pro", "17", 37),
            DeviceInfo.fromProperties("Redmi K70 Pro\n23117RK66C\n17\n37\n"))
        assertEquals(DeviceInfo("Pixel", "12", 31), DeviceInfo.fromProperties("\nPixel\n12\n31"))
        assertEquals(DeviceInfo("Model"), DeviceInfo.fromProperties("  \nModel\n\nnot-an-int"))
        assertEquals(DeviceInfo(), DeviceInfo.fromProperties(""))
    }

    @Test
    fun badgeOmitsUnknownAndEmptyCountsAndCapsLargeCounts() {
        assertNull(navigationBadgeLabel(null))
        assertNull(navigationBadgeLabel(0))
        assertEquals("1", navigationBadgeLabel(1))
        assertEquals("99", navigationBadgeLabel(99))
        assertEquals("99+", navigationBadgeLabel(100))
    }

    @Test
    fun skipUnusableProjectLinks() {
        assertEquals("https://github.com/example/project", projectUrl("https://github.com/example/project/"))
        assertNull(projectUrl(""))
        assertNull(projectUrl("git@host:project"))
        assertNull(projectUrl("file:///project"))
        assertNull(projectUrl("https://"))
        assertNull(projectUrl("https://example.com\ninvalid"))
    }
}
