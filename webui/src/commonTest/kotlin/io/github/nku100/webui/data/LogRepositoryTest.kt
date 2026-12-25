package io.github.nku100.webui.data

import io.github.nku100.webui.platform.tailLinesText
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LogRepositoryTest {
    private class FakeLogFileStore(
        val names: List<String>,
        val contents: MutableMap<String, String> = mutableMapOf(),
    ) : LogFileStore {
        val cleared = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        override suspend fun list(path: String): List<String> = names

        override suspend fun readTail(path: String, maxLines: Int): String =
            tailLinesText(contents[path].orEmpty(), maxLines)

        override suspend fun clear(path: String) {
            cleared += path
            contents[path] = ""
        }

        override suspend fun delete(path: String) {
            deleted += path
            contents.remove(path)
        }
    }

    @Test
    fun parsesDateAndRotationFromFileNames() {
        val base = parseLogPageFileName("2026-12-25.log")
        val rotated = parseLogPageFileName("2026-12-25-2.log")

        assertNotNull(base)
        assertEquals("2026-12-25", base.date)
        assertEquals(0, base.rotation)
        assertEquals("2026-12-25", base.displayName)
        assertNotNull(rotated)
        assertEquals(2, rotated.rotation)
        assertEquals("2026-12-25-2", rotated.displayName)
    }

    @Test
    fun rejectsInvalidDatesAndUnrelatedNames() {
        assertNull(parseLogPageFileName("2026-02-30.log"))
        assertNull(parseLogPageFileName("2026-13-01.log"))
        assertNull(parseLogPageFileName("module.log"))
        assertNull(parseLogPageFileName(".lock"))
        assertNull(parseLogPageFileName("2026-12-25.log.bak"))
        assertNull(parseLogPageFileName("2026-12-25-.log"))
    }

    @Test
    fun listsPagesNewestDateAndHighestRotationFirst() = runBlocking {
        val files = FakeLogFileStore(
            names = listOf(
                "2026-12-24-1.log",
                "2026-12-25.log",
                "2026-12-25-2.log",
                "2026-12-25-10.log",
                "2026-12-23.log",
                "not-a-log.txt",
            ),
        )
        val pages = LogRepository(files).listPages()

        assertEquals(
            listOf(
                "2026-12-25-10",
                "2026-12-25-2",
                "2026-12-25",
                "2026-12-24-1",
                "2026-12-23",
            ),
            pages.map { it.displayName },
        )
    }

    @Test
    fun readPageReturnsOnlyTailLinesAndClearDeleteForward() = runBlocking {
        val name = "2026-12-25.log"
        val path = "${LogRepository.DEFAULT_LOG_DIR}/$name"
        val content = (1..1005).joinToString("\n") { "line $it" }
        val files = FakeLogFileStore(
            names = listOf(name),
            contents = mutableMapOf(path to content),
        )
        val repository = LogRepository(files)
        val page = repository.listPages().single()

        val tail = repository.readPage(page)
        assertEquals(1000, tail.lines().size)
        assertEquals("line 6", tail.lines().first())
        assertEquals("line 1005", tail.lines().last())

        repository.clearPage(page)
        assertEquals(listOf(path), files.cleared)
        repository.deletePage(page)
        assertEquals(listOf(path), files.deleted)
    }
}
