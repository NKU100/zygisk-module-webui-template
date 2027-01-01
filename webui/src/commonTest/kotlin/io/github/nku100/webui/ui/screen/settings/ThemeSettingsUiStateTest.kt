package io.github.nku100.webui.ui.screen.settings

import io.github.nku100.webui.data.ModuleConfig
import io.github.nku100.webui.ui.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThemeSettingsUiStateTest {
    @Test
    fun percentInputClampsToSliderBoundsAndRejectsInvalidText() {
        assertEquals(0.8f, pageScaleFromPercent("70"))
        assertEquals(0.97f, pageScaleFromPercent("97"))
        assertEquals(1.1f, pageScaleFromPercent("130"))
        for (invalid in listOf("", "0.9", "90%", "-10", "1000000000000000")) {
            assertNull(pageScaleFromPercent(invalid))
        }
    }

    @Test
    fun sliderTapMapsTrackPositionToPageScale() {
        assertEquals(0.8f, pageScaleForTap(10f, 100, 20), 0.0001f)
        assertEquals(0.95f, pageScaleForTap(50f, 100, 20), 0.0001f)
        assertEquals(1f, pageScaleForTap(63.5f, 100, 20), 0.0001f)
        assertEquals(1.1f, pageScaleForTap(90f, 100, 20), 0.0001f)
    }

    @Test
    fun fromConfigMapsAndNormalizesThemeSettings() {
        val state = ThemeSettingsUiState.fromConfig(
            ModuleConfig(
                themeMode = "DARK",
                enableMonet = false,
                pageScale = 1.2f,
                enableNavigationBadge = false,
                enableBlur = false,
                enableFloatingBottomBar = true,
            ),
        )

        assertEquals(ThemeMode.DARK, state.themeMode)
        assertEquals(false, state.enableMonet)
        assertEquals(1.1f, state.pageScale)
        assertEquals(false, state.enableNavigationBadge)
        assertEquals(false, state.enableBlur)
        assertEquals(true, state.enableFloatingBottomBar)
    }
}
