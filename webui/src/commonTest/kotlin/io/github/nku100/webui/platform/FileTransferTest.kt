package io.github.nku100.webui.platform

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalEncodingApi::class)
class FileTransferTest {
    @Test
    fun readsLargePayloadInFixedChunksAndYieldsBetweenChunks() = runBlocking {
        val bytes = ByteArray(150_000) { (it % 251).toByte() }
        val input = FakeInput(bytes)
        var yields = 0

        val result = readBytesChunked(input, "/data/test.bin", 65_536) {
            yields++
        }

        assertContentEquals(bytes, result)
        assertEquals(listOf(65_536, 65_536, 18_928), input.decodedChunkSizes)
        assertEquals(3, yields)
        assertEquals("/data/test.bin", input.openedPath)
        assertEquals(1, input.closeCalls)
        assertTrue(input.readSizes.all { it == 65_536 })
    }

    @Test
    fun writesLargePayloadInFixedChunksAndFlushesBeforeClose() = runBlocking {
        val bytes = ByteArray(150_000) { (it % 239).toByte() }
        val output = FakeOutput()
        var yields = 0

        writeBytesChunked(output, "/data/test.bin", bytes, 65_536) {
            yields++
        }

        assertContentEquals(bytes, output.decodedBytes())
        assertEquals(listOf(65_536, 65_536, 18_928), output.writtenChunkSizes)
        assertEquals(3, yields)
        assertEquals("/data/test.bin", output.openedPath)
        assertEquals(listOf("open", "write", "write", "write", "flush", "close"), output.events)
    }

    @Test
    fun emptyStreamIdFailsWithoutFurtherCalls() = runBlocking {
        val input = FakeInput(ByteArray(1), openId = "")
        val output = FakeOutput(openId = "")

        assertFailsWith<FileTransferException> {
            readBytesChunked(input, "/missing", 65_536)
        }
        assertFailsWith<FileTransferException> {
            writeBytesChunked(output, "/missing", byteArrayOf(1), 65_536)
        }

        assertEquals(0, input.closeCalls)
        assertEquals(listOf("open"), output.events)
    }

    @Test
    fun invalidReadPayloadClosesStreamAndKeepsPrimaryFailure() = runBlocking {
        val invalid = FakeInput(ByteArray(1), rawRead = "!!!", closeResult = false)
        assertFailsWith<IllegalArgumentException> {
            readBytesChunked(invalid, "/bad", 65_536)
        }
        assertEquals(1, invalid.closeCalls)

        val failing = FakeInput(ByteArray(1), readFailure = IllegalStateException("read boom"), closeResult = false)
        val error = assertFailsWith<IllegalStateException> {
            readBytesChunked(failing, "/bad", 65_536)
        }
        assertEquals("read boom", error.message)
        assertEquals(1, failing.closeCalls)
    }

    @Test
    fun closeFailureIsReportedWhenNoEarlierFailureExists() = runBlocking {
        val input = FakeInput(ByteArray(3), closeResult = false)
        assertFailsWith<FileTransferException> {
            readBytesChunked(input, "/close-fails", 65_536)
        }
        assertEquals(1, input.closeCalls)
    }

    @Test
    fun writeFlushAndCloseFailuresAreReportedAndAlwaysAttemptClose() = runBlocking {
        val writeFail = FakeOutput(writeResult = false)
        assertFailsWith<FileTransferException> {
            writeBytesChunked(writeFail, "/write-fails", byteArrayOf(1), 65_536)
        }
        assertEquals(1, writeFail.closeCalls)

        val flushFail = FakeOutput(flushResult = false)
        assertFailsWith<FileTransferException> {
            writeBytesChunked(flushFail, "/flush-fails", byteArrayOf(1), 65_536)
        }
        assertEquals(1, flushFail.closeCalls)

        val closeFail = FakeOutput(closeResult = false)
        assertFailsWith<FileTransferException> {
            writeBytesChunked(closeFail, "/close-fails", byteArrayOf(1), 65_536)
        }
        assertEquals(1, closeFail.closeCalls)
    }

    private class FakeInput(
        bytes: ByteArray,
        private val openId: String = "stream-id",
        private val rawRead: String? = null,
        private val readFailure: Throwable? = null,
        private val closeResult: Boolean = true,
    ) : RawFileInput {
        private val payload = bytes.toList()
        private var offset = 0
        var openedPath: String? = null
        var closeCalls = 0
        val readSizes = mutableListOf<Int>()
        val decodedChunkSizes = mutableListOf<Int>()

        override fun open(path: String): String {
            openedPath = path
            return openId
        }

        override fun read(id: String, maxBytes: Int): String {
            readSizes += maxBytes
            readFailure?.let { throw it }
            rawRead?.let { return it }
            if (offset >= payload.size) return ""
            val end = minOf(offset + maxBytes, payload.size)
            val chunk = payload.subList(offset, end).toByteArray()
            offset = end
            decodedChunkSizes += chunk.size
            return Base64.Default.encode(chunk)
        }

        override fun close(id: String): Boolean {
            closeCalls++
            return closeResult
        }
    }

    private class FakeOutput(
        private val openId: String = "stream-id",
        private val writeResult: Boolean = true,
        private val flushResult: Boolean = true,
        private val closeResult: Boolean = true,
    ) : RawFileOutput {
        var openedPath: String? = null
        var closeCalls = 0
        val events = mutableListOf<String>()
        val writtenChunkSizes = mutableListOf<Int>()
        private val chunks = mutableListOf<ByteArray>()

        override fun open(path: String, append: Boolean): String {
            openedPath = path
            events += "open"
            return openId
        }

        override fun write(id: String, base64: String): Boolean {
            events += "write"
            if (!writeResult) return false
            val decoded = Base64.Default.decode(base64)
            chunks += decoded
            writtenChunkSizes += decoded.size
            return true
        }

        override fun flush(id: String): Boolean {
            events += "flush"
            return flushResult
        }

        override fun close(id: String): Boolean {
            events += "close"
            closeCalls++
            return closeResult
        }

        fun decodedBytes(): ByteArray = chunks.reduceOrNull { acc, chunk -> acc + chunk } ?: ByteArray(0)
    }
}
