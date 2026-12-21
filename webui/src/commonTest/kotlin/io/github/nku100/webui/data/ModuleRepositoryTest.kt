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
    fun recognizesBetaChannelAndHidesUnknownOrMissingUpdateJson() = runBlocking {
        val beta = FakeFileStore(
            mutableMapOf(
                ModuleInfo.MODULE_PROP_PATH to stableProp.replace(
                    "/releases/latest/download/",
                    "/releases/download/ci/",
                ),
            ),
        )
        assertEquals(UpdateChannel.BETA, ModuleRepository(beta).read().updateChannel)

        val custom = FakeFileStore(
            mutableMapOf(
                ModuleInfo.MODULE_PROP_PATH to "name=Sample\nupdateJson=https://example.com/update.json\n",
            ),
        )
        val customMetadata = ModuleRepository(custom).read()
        assertNull(customMetadata.updateChannel)
        assertFalse(customMetadata.updateChannelVisible)

        val missing = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to "name=Sample\n"))
        assertFalse(ModuleRepository(missing).read().updateChannelVisible)
    }

    @Test
    fun rewritesChannelBothDirectionsAndPreservesOtherLines() = runBlocking {
        val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to stableProp))
        val repository = ModuleRepository(files)

        repository.setUpdateChannel(UpdateChannel.BETA)
        val betaContent = files.files.getValue(ModuleInfo.MODULE_PROP_PATH)
        assertTrue(betaContent.contains("/releases/download/ci/update.json"))
        assertTrue(betaContent.contains("name=Sample Module"))
        assertEquals(UpdateChannel.BETA, repository.read().updateChannel)

        repository.setUpdateChannel(UpdateChannel.STABLE)
        val stableContent = files.files.getValue(ModuleInfo.MODULE_PROP_PATH)
        assertTrue(stableContent.contains("/releases/latest/download/update.json"))
        assertEquals(UpdateChannel.STABLE, repository.read().updateChannel)
        assertEquals(2, files.writeCount)
    }

    @Test
    fun missingOrUnknownUpdateJsonLeavesFileUnchangedWithoutWriting() = runBlocking {
        for (content in listOf(
            "name=Sample\nversion=v1\n",
            "name=Sample\nupdateJson=https://example.com/custom.json\n",
        )) {
            val files = FakeFileStore(mutableMapOf(ModuleInfo.MODULE_PROP_PATH to content))
            ModuleRepository(files).setUpdateChannel(UpdateChannel.BETA)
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
