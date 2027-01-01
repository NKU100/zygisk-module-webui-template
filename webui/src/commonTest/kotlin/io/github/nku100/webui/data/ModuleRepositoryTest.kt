package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.ui.screen.settings.UpdateChannel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleRepositoryTest {
    private class FakeFileStore(
        val files: MutableMap<String, String> = mutableMapOf(),
        var failWrites: Boolean = false,
    ) : FileStore {
        var writeCount = 0

        override suspend fun exists(path: String): Boolean = path in files

        override suspend fun read(path: String): String =
            files[path] ?: error("Missing file: $path")

        override suspend fun write(path: String, content: String) {
            writeCount++
            if (failWrites) error("write failed")
            files[path] = content
        }
    }

    private val stableProp = """
        id=sample
        name=Sample Module
        version=v1.2.3
        versionCode=123
        author=Sample Author
        updateJson=https://github.com/example/sample/releases/latest/download/update.json
    """.trimIndent()

    @Test
    fun parsesMetadataAndStableChannelVisibility() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to stableProp))
        val metadata = ModuleRepository(files).read()

        assertEquals("Sample Module", metadata.name)
        assertEquals("v1.2.3", metadata.version)
        assertEquals("Sample Author", metadata.author)
        assertEquals(UpdateChannel.STABLE, metadata.updateChannel)
        assertTrue(metadata.updateChannelVisible)
    }

    @Test
    fun bothBetaFeedsCanSwitchToStableButOnlyPagesIsWritten() = runBlocking {
        val stable = "https://github.com/Example-Org/Driver_Kit.2/releases/latest/download/update.json"
        val legacy = "https://github.com/Example-Org/Driver_Kit.2/releases/download/ci/update.json"
        val pages = "https://Example-Org.github.io/Driver_Kit.2/ci.json"
        fun prop(url: String) = "description=$legacy\r\nupdateJson=$url\r\nname=Sample\r\n"
        for (url in listOf(legacy, pages)) {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to prop(url)))
            val repository = ModuleRepository(files)
            assertEquals(UpdateChannel.BETA, repository.read().updateChannel)
            repository.setUpdateChannel(UpdateChannel.STABLE)
            assertEquals(prop(stable), files.files[ModuleInfo.MODULE_PROP_PATH])
            repository.setUpdateChannel(UpdateChannel.BETA)
            assertEquals(prop(pages), files.files[ModuleInfo.MODULE_PROP_PATH])
            repository.setUpdateChannel(UpdateChannel.BETA)
            assertEquals(2, files.writeCount)
        }
    }

    @Test
    fun rewritesChannelBothDirectionsAndPreservesOtherLines() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to stableProp))
        val repository = ModuleRepository(files)

        repository.setUpdateChannel(UpdateChannel.BETA)
        val betaContent = files.files.getValue(ModuleInfo.MODULE_PROP_PATH)
        assertEquals("https://example.github.io/sample/ci.json", repository.read().updateJson)
        assertTrue(betaContent.contains("name=Sample Module"))
        assertEquals(UpdateChannel.BETA, repository.read().updateChannel)

        repository.setUpdateChannel(UpdateChannel.STABLE)
        val stableContent = files.files.getValue(ModuleInfo.MODULE_PROP_PATH)
        assertEquals(stableProp, stableContent)
        assertEquals(UpdateChannel.STABLE, repository.read().updateChannel)
        assertEquals(2, files.writeCount)
    }

    @Test
    fun missingOrUnknownUpdateJsonLeavesFileUnchangedWithoutWriting() = runBlocking {
        for (content in listOf(
            "name=Sample\nversion=v1\n",
            "name=Sample\nupdateJson=https://example.com/custom.json\n",
            "updateJson=https://mirror.example.org/org/app/releases/latest/download/update.json\n",
            "updateJson=https://github.com/org/app/releases/latest/download/other.json\n",
            "updateJson=https://org.github.io/app/ci.json?private=1\n",
            "updateJson=https://org.github.io.example.org/app/ci.json\n",
            "updateJson=https://org.github.io/app/nested/ci.json\n",
        )) {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to content))
            val repository = ModuleRepository(files)
            assertNull(repository.read().updateChannel)
            assertFalse(repository.read().updateChannelVisible)
            repository.setUpdateChannel(UpdateChannel.BETA)
            repository.setUpdateChannel(UpdateChannel.STABLE)
            assertEquals(content, files.files.getValue(ModuleInfo.MODULE_PROP_PATH))
            assertEquals(0, files.writeCount)
        }
    }

    @Test
    fun channelWriteFailurePropagates() {
        runBlocking {
            val files = FakeFileStore(
                mutableMapOf(ModuleInfo.MODULE_PROP_PATH to stableProp),
                failWrites = true,
            )
            assertFailsWith<IllegalStateException> {
                ModuleRepository(files).setUpdateChannel(UpdateChannel.BETA)
            }
        }
    }
}
