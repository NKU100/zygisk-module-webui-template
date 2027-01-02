@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nku100.webui.app.AppViewModel
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.allStringResources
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
import org.jetbrains.compose.resources.LocalResourceReader
import org.jetbrains.compose.resources.MissingResourceException
import org.jetbrains.compose.resources.ResourceReader
import org.jetbrains.compose.resources.awaitPendingResourceStateLoads
import org.jetbrains.compose.resources.stringResource
import org.w3c.dom.HTMLElement

// Compose Resources' web output layout under webroot/composeResources/<package>/.
private const val RESOURCE_PREFIX = "composeResources/io.github.nku100.webui.generated.resources/"
private const val CJK_FONT_RES_PATH = RESOURCE_PREFIX + "font/noto_sans_sc_regular.woff2"

// Compose Resources loads strings asynchronously on web with an empty default, and Miuix
// OverlayDialog captures its title on first composition. Preloading every string before
// App renders lets stringResource resolve synchronously on first composition, so the
// standard OverlayDialog title renders immediately instead of staying empty.
private const val STRINGS_DEFAULT_RES_PATH = RESOURCE_PREFIX + "values/strings.commonMain.cvr"
private const val STRINGS_ZH_RES_PATH = RESOURCE_PREFIX + "values-zh/strings.commonMain.cvr"

@JsFun("""(url) => fetch(url)
    .then((response) => response.ok ? response.arrayBuffer() : new ArrayBuffer(0))
    .catch(() => new ArrayBuffer(0))""")
private external fun fetchResourceBytes(url: String): Promise<JsAny>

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

// Android WebView can send touchcancel without pointercancel when a gesture is interrupted.
// Compose listens for the latter on its canvas inside the viewport's shadow root.
@JsFun("""root => {
    const active = new Map();
    const options = { capture: true, passive: true };
    root.addEventListener('pointerdown', event => {
        if (event.pointerType !== 'touch') return;
        const target = event.composedPath()[0];
        if (target instanceof HTMLCanvasElement) active.set(event.pointerId, target);
    }, options);

    const finish = event => active.delete(event.pointerId);
    root.addEventListener('pointerup', finish, options);
    root.addEventListener('pointercancel', finish, options);
    root.addEventListener('touchcancel', event => {
        if (event.targetTouches.length) return;
        const target = event.composedPath()[0];
        for (const [pointerId, canvas] of active) {
            if (canvas !== target) continue;
            canvas.dispatchEvent(new PointerEvent('pointercancel', {
                pointerId, pointerType: 'touch', bubbles: true, composed: true
            }));
        }
    }, options);
}""")
private external fun installCanvasTouchCancelFallback(root: HTMLElement)

private const val MAX_HOST_PREPARE_ATTEMPTS = 12
private const val HOST_PREPARE_RETRY_DELAY_MS = 50

@OptIn(UnsafeWasmMemoryApi::class, ExperimentalWasmInterop::class)
private fun arrayBufferToByteArray(buffer: JsAny): ByteArray {
    // Copying via Wasm linear memory avoids Base64 encoding the payload between JS and Kotlin.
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

/**
 * Serves the fetched string bundles from memory so the preload pass does not perform
 * one asynchronous Cache API lookup per string.
 */
private class PreloadedStringReader(
    private val files: Map<String, ByteArray>,
) : ResourceReader {
    override suspend fun read(path: String): ByteArray =
        files[path] ?: throw MissingResourceException(path)

    override suspend fun readPart(path: String, offset: Long, size: Long): ByteArray {
        val bytes = files[path] ?: throw MissingResourceException(path)
        val start = offset.toInt()
        val end = start + size.toInt()
        if (start < 0 || end > bytes.size) throw MissingResourceException(path)
        return bytes.copyOfRange(start, end)
    }

    override fun getUri(path: String): String = "./$path"
}

/**
 * Warms Compose Resources' shared string cache using the already-fetched bundles.
 */
@Composable
private fun PreloadStrings(reader: ResourceReader, onReady: () -> Unit) {
    CompositionLocalProvider(LocalResourceReader provides reader) {
        for (resource in Res.allStringResources.values) {
            key(resource) {
                stringResource(resource)
            }
        }
        LaunchedEffect(Unit) {
            awaitPendingResourceStateLoads()
            onReady()
        }
    }
}

fun main() {
    val body = document.body ?: return
    installCanvasTouchCancelFallback(body)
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

    val supported = hostSupport == HostSupport.Supported

    // Start all asset requests before ComposeViewport so they overlap with startup.
    val fontBuffer = if (supported) fetchResourceBytes(CJK_FONT_RES_PATH) else null
    val stringsDefaultBuffer = if (supported) fetchResourceBytes(STRINGS_DEFAULT_RES_PATH) else null
    val stringsZhBuffer = if (supported) fetchResourceBytes(STRINGS_ZH_RES_PATH) else null

    ComposeViewport(body) {
        val appViewModel = if (supported) {
            viewModel { AppViewModel() }
        } else {
            null
        }
        val fontFamilyResolver = LocalFontFamilyResolver.current
        var fontReady by remember { mutableStateOf(!supported) }
        var stringsReader by remember { mutableStateOf<ResourceReader?>(null) }
        var stringsReady by remember { mutableStateOf(!supported) }

        // Register the bundled CJK font with Skia as a fallback before App renders without
        // a glyph flash, matching the startup font loading approach.
        LaunchedEffect(Unit) {
            if (!supported) return@LaunchedEffect
            try {
                val buffer = fontBuffer?.await<JsAny>()
                val bytes = if (buffer == null) ByteArray(0) else arrayBufferToByteArray(buffer)
                if (bytes.isNotEmpty()) {
                    fontFamilyResolver.preload(FontFamily(Font("NotoSansSC", bytes)))
                }
            } catch (_: Throwable) {
                // Fall back to the built-in Latin font when the bundled font cannot be loaded.
            }
            fontReady = true
        }

        LaunchedEffect(Unit) {
            if (!supported) return@LaunchedEffect
            try {
                val defaultBytes = stringsDefaultBuffer?.await<JsAny>()?.let(::arrayBufferToByteArray)
                val zhBytes = stringsZhBuffer?.await<JsAny>()?.let(::arrayBufferToByteArray)
                val files = buildMap {
                    if (defaultBytes != null && defaultBytes.isNotEmpty()) {
                        put(STRINGS_DEFAULT_RES_PATH, defaultBytes)
                    }
                    if (zhBytes != null && zhBytes.isNotEmpty()) {
                        put(STRINGS_ZH_RES_PATH, zhBytes)
                    }
                }
                stringsReader = PreloadedStringReader(files)
            } catch (_: Throwable) {
                // App still renders and falls back to Compose Resources' lazy string loading.
                stringsReader = PreloadedStringReader(emptyMap())
            }
        }

        if (!stringsReady) {
            stringsReader?.let { reader ->
                PreloadStrings(reader) {
                    stringsReader = null
                    stringsReady = true
                }
            }
        }

        if (fontReady && stringsReady) {
            when (hostSupport) {
                HostSupport.Supported -> App(appViewModel!!)
                HostSupport.Unsupported -> UnsupportedHostScreen()
            }
        }
    }
}
