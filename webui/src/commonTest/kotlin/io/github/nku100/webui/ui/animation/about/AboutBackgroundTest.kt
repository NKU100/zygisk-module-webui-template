package io.github.nku100.webui.ui.animation.about

import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AboutBackgroundTest {
    @Test
    fun animationRequiresVisibilityAndNonzeroAlpha() {
        assertTrue(shouldAnimateAboutBackground(visible = true, alpha = 0.01f))
        assertFalse(shouldAnimateAboutBackground(visible = false, alpha = 1f))
        assertFalse(shouldAnimateAboutBackground(visible = true, alpha = 0f))
    }

    @Test
    fun frameDeadlinesCapBackgroundAtThirtyHertz() {
        assertEquals(33_333_333L, aboutFrameDeadlineNanos(1))
        assertEquals(66_666_666L, aboutFrameDeadlineNanos(2))
        assertEquals(1_000_000_000L, aboutFrameDeadlineNanos(30))
    }

    @Test
    fun halfSizeCoversTheLastPixelAndKeepsTinySurfacesValid() {
        assertEquals(IntSize(720, 1600), aboutRenderSize(1440, 3200))
        assertEquals(IntSize(541, 1171), aboutRenderSize(1081, 2341))
        assertEquals(IntSize(1, 1), aboutRenderSize(1, 1))
    }

    @Test
    fun colorsHoldThenFollowTheThemeSpring() {
        val light = AboutColors.LIGHT
        assertEquals(0f, light.stage(2.5f))
        assertTrue(light.stage(2.8f) in 0.1f..0.95f)
        assertEquals(1f, light.stage(4f))
        assertEquals(0f, AboutColors.DARK.stage(4f))
    }
}
