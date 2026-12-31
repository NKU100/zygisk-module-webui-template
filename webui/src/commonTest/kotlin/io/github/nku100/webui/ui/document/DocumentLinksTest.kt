package io.github.nku100.webui.ui.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DocumentLinksTest {
    @Test
    fun resolvesNoticeLinksOnlyToPackagedDocuments() {
        assertEquals(
            DocumentLink.Local("LICENSE"),
            resolveDocumentLink("THIRD_PARTY_NOTICES.md", "LICENSE"),
        )
        assertEquals(
            DocumentLink.Local("LICENSES/Apache-2.0.txt"),
            resolveDocumentLink("THIRD_PARTY_NOTICES.md", "LICENSES/Apache-2.0.txt"),
        )
        assertEquals(
            DocumentLink.External("https://example.org/license"),
            resolveDocumentLink("THIRD_PARTY_NOTICES.md", "https://example.org/license"),
        )
    }

    @Test
    fun rejectsUnsafeAndUnbundledTargets() {
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "javascript:alert(1)"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "file:///etc/passwd"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "//evil.example/path"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "https:///missing-host"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "http://?missing-host"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "../../outside.txt"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "missing.md"))
        assertNull(resolveDocumentLink("THIRD_PARTY_NOTICES.md", "LICENSE%2f..%2fsecret"))
    }

    @Test
    fun normalizesRelativeLinksWithoutEscapingAllowlist() {
        assertEquals(
            DocumentLink.Local("LICENSES/MIT.txt"),
            resolveDocumentLink("LICENSES/Apache-2.0.txt", "./MIT.txt"),
        )
        assertEquals(
            DocumentLink.Local("LICENSE"),
            resolveDocumentLink("LICENSES/Apache-2.0.txt", "../LICENSE"),
        )
    }

    @Test
    fun keepsMarkdownAndCollapsibleSectionsInReadingOrder() {
        assertEquals(
            listOf(
                OfflineDocumentBlock.Markdown("Intro"),
                OfflineDocumentBlock.Details("More", "Body"),
                OfflineDocumentBlock.Markdown("End"),
            ),
            parseOfflineDocument("Intro\n<details><summary><b>More</b></summary>Body</details>\nEnd"),
        )
        assertEquals(
            listOf(OfflineDocumentBlock.Markdown("<details>unclosed")),
            parseOfflineDocument("<details>unclosed"),
        )
        assertEquals("Body", removeLeadingDocumentHeading("\n# Page title\n\nBody"))
        assertEquals("Body", removeLeadingDocumentHeading("Body"))
    }

    @Test
    fun rejectsMalformedWebOriginsAndSelfNavigation() {
        val source = "THIRD_PARTY_NOTICES.md"
        for (url in listOf(
            "https://user@host.example", "http://example.org:port", "https://example.org:99999/",
            "https://example..org", "https://-example.org", "https://example.org:0", "./$source",
        )) assertNull(resolveDocumentLink(source, url), url)
        assertEquals(DocumentLink.External("https://example.org:8443/read"), resolveDocumentLink(source, "https://example.org:8443/read"))
    }

    @Test
    fun preservesCodeExamplesThatContainDetailsMarkup() {
        val example = "<details><summary>Example</summary>Literal</details>"
        for (literal in listOf("`$example`", "```html\n$example\n```", "~~~html\n$example\n~~~")) {
            assertEquals(listOf(OfflineDocumentBlock.Markdown(literal)), parseOfflineDocument(literal))
        }
        assertEquals(
            listOf(OfflineDocumentBlock.Details("Example", "~~~\n</details>\n~~~")),
            parseOfflineDocument("<details><summary>Example</summary>\n~~~\n</details>\n~~~\n</details>"),
        )
    }

    @Test
    fun localResourcesTakePriorityOverARepositoryGuideFallback() {
        val source = "docs/guide.md"
        val repo = "https://github.com/owner/example"
        assertEquals(DocumentLink.Local("LICENSE"), resolveDocumentLink(source, "../LICENSE", repo))
        assertEquals(
            DocumentLink.External("$repo/blob/HEAD/docs/development.md#build"),
            resolveDocumentLink(source, "development.md#build", repo),
        )
        assertNull(resolveDocumentLink(source, "development.md"))
        assertNull(resolveDocumentLink(source, "../../README.md", repo))
        assertNull(resolveDocumentLink(source, "%2e%2e/README.md", repo))
        assertNull(resolveDocumentLink(source, "../local.properties", repo))
    }
}
