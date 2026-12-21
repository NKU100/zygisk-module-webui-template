package io.github.nku100.webui.platform

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class FileTransferException(message: String) : Exception(message)

interface RawFileInput {
    fun open(path: String): String
    fun read(id: String, maxBytes: Int): String
    fun close(id: String): Boolean
}

interface RawFileOutput {
    fun open(path: String, append: Boolean): String
    fun write(id: String, base64: String): Boolean
    fun flush(id: String): Boolean
    fun close(id: String): Boolean
}

private const val DEFAULT_CHUNK_SIZE = 65_536

@OptIn(ExperimentalEncodingApi::class)
suspend fun readBytesChunked(
    input: RawFileInput,
    path: String,
    chunkSize: Int = DEFAULT_CHUNK_SIZE,
    afterChunk: suspend () -> Unit = {},
): ByteArray {
    require(chunkSize > 0) { "chunkSize must be positive" }
    val id = input.open(path)
    if (id.isEmpty()) {
        throw FileTransferException("Failed to open file for reading: $path")
    }

    val chunks = mutableListOf<ByteArray>()
    var totalSize = 0
    withStreamClose(
        openId = id,
        close = { input.close(id) },
        failureMessage = "Failed to close input stream: $path",
    ) {
        while (true) {
            val encoded = input.read(id, chunkSize)
            if (encoded.isEmpty()) break
            val decoded = Base64.Default.decode(encoded)
            if (decoded.isNotEmpty()) {
                chunks += decoded
                totalSize += decoded.size
            }
            afterChunk()
        }
    }

    if (chunks.size == 1) return chunks[0]
    return ByteArray(totalSize).also { result ->
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
suspend fun writeBytesChunked(
    output: RawFileOutput,
    path: String,
    bytes: ByteArray,
    chunkSize: Int = DEFAULT_CHUNK_SIZE,
    afterChunk: suspend () -> Unit = {},
) {
    require(chunkSize > 0) { "chunkSize must be positive" }
    val id = output.open(path, false)
    if (id.isEmpty()) {
        throw FileTransferException("Failed to open file for writing: $path")
    }

    withStreamClose(
        openId = id,
        close = { output.close(id) },
        failureMessage = "Failed to close output stream: $path",
    ) {
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + chunkSize, bytes.size)
            val encoded = Base64.Default.encode(bytes.copyOfRange(offset, end))
            if (!output.write(id, encoded)) {
                throw FileTransferException("Failed to write file: $path")
            }
            offset = end
            afterChunk()
        }
        if (!output.flush(id)) {
            throw FileTransferException("Failed to flush file: $path")
        }
    }
}

private inline fun <T> withStreamClose(
    openId: String,
    close: () -> Boolean,
    failureMessage: String,
    block: () -> T,
): T {
    var primaryFailure: Throwable? = null
    try {
        return block()
    } catch (error: Throwable) {
        primaryFailure = error
        throw error
    } finally {
        var closeFailure: Throwable? = null
        try {
            if (!close()) {
                closeFailure = FileTransferException(failureMessage)
            }
        } catch (error: Throwable) {
            closeFailure = error
        }
        if (closeFailure != null) {
            val primary = primaryFailure
            if (primary != null) {
                primary.addSuppressed(closeFailure)
            } else {
                throw closeFailure
            }
        }
    }
}
