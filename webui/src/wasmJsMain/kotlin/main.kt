import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nku100.webui.app.AppViewModel
import io.github.nku100.webui.platform.HostSupport
import io.github.nku100.webui.platform.hasKernelSuV1EntryPoints
import io.github.nku100.webui.platform.preparePlatformHost
import io.github.nku100.webui.ui.App
import io.github.nku100.webui.ui.UnsupportedHostScreen
import kotlin.wasm.ExperimentalWasmInterop
import kotlin.wasm.unsafe.UnsafeWasmMemoryApi
import kotlin.wasm.unsafe.WebAssembly
import kotlin.wasm.unsafe.wasmMemory
import kotlin.wasm.unsafe.withScopedMemoryAllocator
import kotlinx.browser.document
import kotlinx.coroutines.await
import kotlin.js.Promise
import org.w3c.dom.HTMLElement

/**
 * CJK font bundled via Compose Resources (composeResources/font/).
 * We read the raw bytes and register via Font(identity, bytes) so that
 * Skia/CanvasKit picks it up as a fallback for CJK glyphs.
 */
// Compose Resources' web URI does not resolve correctly in KernelSU's WebView asset loader.
private const val CJK_FONT_RES_PATH =
    "composeResources/io.github.nku100.webui.generated.resources/font/noto_sans_sc_regular.woff2"

@JsFun("""(url) => fetch(url)
    .then((response) => response.ok ? response.arrayBuffer() : new ArrayBuffer(0))
    .catch(() => new ArrayBuffer(0))""")
private external fun fetchCjkFont(url: String): Promise<JsAny>

@JsFun("(buffer) => buffer.byteLength")
private external fun arrayBufferByteLength(buffer: JsAny): Int

@JsFun("""(buffer, memory, pointer) => {
    const source = new Uint8Array(buffer);
    new Uint8Array(memory.buffer).set(source, pointer);
}""")
private external fun copyArrayBufferToWasmMemory(
    buffer: JsAny,
    memory: WebAssembly.Memory,
    pointer: Int,
)

@JsFun("(callback, delayMs) => { setTimeout(callback, delayMs); }")
private external fun scheduleHostRetry(callback: () -> Unit, delayMs: Int)

private const val MAX_HOST_PREPARE_ATTEMPTS = 12
private const val HOST_PREPARE_RETRY_DELAY_MS = 50

@OptIn(UnsafeWasmMemoryApi::class, ExperimentalWasmInterop::class)
private fun arrayBufferToByteArray(buffer: JsAny): ByteArray {
    // Copying via Wasm linear memory avoids Base64 encoding the font between JS and Kotlin.
    val length = arrayBufferByteLength(buffer)
    if (length <= 0) return ByteArray(0)
    return withScopedMemoryAllocator { allocator ->
        val pointer = allocator.allocate(length)
        copyArrayBufferToWasmMemory(buffer, wasmMemory, pointer.address.toInt())
        val bytes = ByteArray(length)
        var offset = 0
        val intCount = length / 4
        var index = 0
        while (index < intCount) {
            val value = (pointer + offset).loadInt()
            bytes[offset] = value.toByte()
            bytes[offset + 1] = (value shr 8).toByte()
            bytes[offset + 2] = (value shr 16).toByte()
            bytes[offset + 3] = (value shr 24).toByte()
            offset += 4
            index++
        }
        while (offset < length) {
            bytes[offset] = (pointer + offset).loadByte()
            offset++
        }
        bytes
    }
}

fun main() {
    val body = document.body ?: return
    prepareHostAndStart(body, attempt = 1)
}

private fun prepareHostAndStart(body: HTMLElement, attempt: Int) {
    // Validate the host and enable edge-to-edge before creating the viewport.
    val hostSupport = preparePlatformHost()
    if (hostSupport == HostSupport.Unsupported &&
        hasKernelSuV1EntryPoints() &&
        attempt < MAX_HOST_PREPARE_ATTEMPTS
    ) {
        scheduleHostRetry({ prepareHostAndStart(body, attempt + 1) }, HOST_PREPARE_RETRY_DELAY_MS)
        return
    }
    val fontBuffer = if (hostSupport == HostSupport.Supported) {
        fetchCjkFont(CJK_FONT_RES_PATH)
    } else {
        null
    }

    ComposeViewport(body) {
        val appViewModel = if (hostSupport == HostSupport.Supported) {
            viewModel { AppViewModel() }
        } else {
            null
        }
        val fontFamilyResolver = LocalFontFamilyResolver.current
        var fontsReady by remember { mutableStateOf(false) }

        // Load CJK font bytes from Compose Resources, register with Skia
        // via platform Font so it serves as a CJK fallback. App renders
        // only after the font is ready, avoiding tofu glyph flash.
        LaunchedEffect(Unit) {
            try {
                val buffer = fontBuffer?.await<JsAny>()
                val bytes = if (buffer == null) ByteArray(0) else arrayBufferToByteArray(buffer)
                if (bytes.isNotEmpty()) {
                    val fontFamily = FontFamily(Font("NotoSansSC", bytes))
                    fontFamilyResolver.preload(fontFamily)
                }
            } catch (_: Throwable) {
                // Font loading failed; fall back to built-in Latin font.
            }
            fontsReady = true
        }

        if (fontsReady) {
            when (hostSupport) {
                HostSupport.Supported -> App(appViewModel!!)
                HostSupport.Unsupported -> UnsupportedHostScreen()
            }
        }
    }
}
