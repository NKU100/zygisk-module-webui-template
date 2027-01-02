package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ModuleDescriptionTest {
    private val script = "sh '/data/adb/modules/${ModuleInfo.MODULE_ID}/description.sh'"

    @Test
    fun rendersTranslatedTextAsOneLiteralShellArgument() {
        assertEquals(
            "$script set '[✅已启用，目标应用：2] User'\\''s $(date) & Zygisk.'",
            descriptionCommand("[✅已启用，目标应用：2] User's $(date) & Zygisk.", configError = false),
        )
    }

    @Test
    fun readErrorsUseOnlyTheTemporaryOverride() {
        assertEquals("$script error 'Read error'", descriptionCommand("Read error", configError = true))
    }

    @Test
    fun rejectsEmptyAndMultilineDescriptions() {
        for (text in listOf("", " ", "A\rB", "A\nB", "A\u0000B")) {
            assertFailsWith<IllegalArgumentException> { descriptionCommand(text, configError = false) }
        }
    }
}
