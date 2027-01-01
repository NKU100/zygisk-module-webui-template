package io.github.nku100.webui.ui.component

import kotlin.test.Test
import kotlin.test.assertEquals

class FloatingBottomBarTest {
    @Test
    fun dragStartNearTheLastTabSelectsTheLastTab() {
        assertEquals(
            expected = 3,
            actual = tabIndexAt(
                positionX = 366f,
                totalWidthPx = 400f,
                tabWidthPx = 98f,
                tabsCount = 4,
                horizontalPaddingPx = 4f,
                isLtr = true,
            ),
        )
    }

    @Test
    fun hitRegionsIncludeTheOuterPaddingAndMirrorInRtl() {
        fun indexAt(x: Float, ltr: Boolean) = tabIndexAt(
            positionX = x,
            totalWidthPx = 308f,
            tabWidthPx = 100f,
            tabsCount = 3,
            horizontalPaddingPx = 4f,
            isLtr = ltr,
        )

        assertEquals(0, indexAt(0f, true))
        assertEquals(1, indexAt(104f, true))
        assertEquals(2, indexAt(308f, true))
        assertEquals(2, indexAt(0f, false))
        assertEquals(1, indexAt(204f, false))
        assertEquals(0, indexAt(308f, false))
    }
}
