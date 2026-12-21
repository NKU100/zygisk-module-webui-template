package io.github.nku100.webui.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KernelSuProtocolTest {
    @Test
    fun packageNamesPreserveOrderAndRemoveDuplicates() {
        assertEquals(
            listOf("a.pkg", "b.pkg"),
            parseKsuPackageNames("""["a.pkg","b.pkg","a.pkg"]"""),
        )
        assertEquals(emptyList(), parseKsuPackageNames("[]"))
        assertFailsWith<Exception> { parseKsuPackageNames("not-json") }
    }

    @Test
    fun metadataNormalizesErrorsMissingPairsAndMultipleUsers() {
        val names = listOf(
            "com.example",
            "work.only",
            "error.app",
            "blank.label",
            "missing.app",
            "com.example",
        )
        val raw = """
            [
              {"packageName":"com.example","appLabel":"Example Work","isSystem":false,"userId":10,"uid":1010000},
              {"packageName":"com.example","appLabel":"Example Main","isSystem":false,"userId":0,"uid":10000},
              {"packageName":"work.only","appLabel":"Work 11","isSystem":true,"userId":11,"uid":1100001},
              {"packageName":"work.only","appLabel":"Work 10","isSystem":true,"userId":10,"uid":1010001},
              {"packageName":"error.app","error":"Package not found"},
              {"packageName":"blank.label","appLabel":" ","isSystem":null,"userId":0,"uid":null}
            ]
        """.trimIndent()

        val packages = normalizeKsuPackageMetadata(names, raw)

        assertEquals(
            listOf("com.example", "work.only", "error.app", "blank.label", "missing.app"),
            packages.map { it.packageName },
        )
        assertEquals("Example Main", packages[0].label)
        assertFalse(packages[0].isSystemApp)
        assertEquals("ksu://icon/com.example", packages[0].iconModel)
        assertEquals("Work 10", packages[1].label)
        assertTrue(packages[1].isSystemApp)
        assertEquals("error.app", packages[2].label)
        assertFalse(packages[2].isSystemApp)
        assertEquals("ksu://icon/error.app", packages[2].iconModel)
        assertEquals("blank.label", packages[3].label)
        assertFalse(packages[3].isSystemApp)
        assertEquals("missing.app", packages[4].label)
        assertEquals("ksu://icon/missing.app", packages[4].iconModel)
    }

    @Test
    fun invalidMetadataPayloadFailsInsteadOfReturningSilentEmptyData() {
        assertFailsWith<Exception> {
            normalizeKsuPackageMetadata(listOf("a.pkg"), "{")
        }
    }
}
