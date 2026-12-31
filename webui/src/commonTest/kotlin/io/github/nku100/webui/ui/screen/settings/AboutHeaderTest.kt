package io.github.nku100.webui.ui.screen.settings

import io.github.nku100.webui.ui.navigation.Navigator
import io.github.nku100.webui.ui.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals

class AboutHeaderTest {
    @Test
    fun tallHeaderScrollsIntoViewBeforeStartingTheFade() {
        assertEquals(40, pinnedHeaderOffset(scroll = 40, header = 300, available = 620))
        assertEquals(0, pinnedHeaderOffset(scroll = 80, header = 460, available = 300))
        assertEquals(0, pinnedHeaderOffset(scroll = 160, header = 460, available = 300))
        assertEquals(14, pinnedHeaderOffset(scroll = 174, header = 460, available = 300))
    }

    @Test
    fun measuredLinesDetermineFadeOrder() {
        val stages = AboutHeaderStages(gap = 64, nameHeight = 92, versionHeight = 24)
        assertEquals(0f, stages.version(0))
        assertEquals(0.5f, stages.version(48))
        assertEquals(1f, stages.version(64))
        assertEquals(0f, stages.name(64))
        assertEquals(0.5f, stages.name(76))
        assertEquals(1f, stages.name(88))
        assertEquals(0f, stages.icon(88))
        assertEquals(0.5f, stages.icon(134))
        assertEquals(1f, stages.icon(240))
    }

    @Test
    fun withoutVersionTheNameFadesFirst() {
        val stages = AboutHeaderStages(gap = 64, nameHeight = 40, versionHeight = 0)
        assertEquals(0f, stages.name(0))
        assertEquals(0.5f, stages.name(48))
        assertEquals(1f, stages.name(64))
        assertEquals(0.5f, stages.icon(84))
    }

    @Test
    fun documentBackStackReturnsThroughNoticesAndAbout() {
        val nav = Navigator(Route.Main)
        val notices = Route.Document("THIRD_PARTY_NOTICES.md")
        nav.push(Route.About)
        nav.push(notices)
        nav.push(Route.Document("LICENSE"))
        nav.pop()
        assertEquals(notices, nav.current())
        nav.pop()
        assertEquals(Route.About, nav.current())
        nav.pop()
        assertEquals(Route.Main, nav.current())
    }
}
