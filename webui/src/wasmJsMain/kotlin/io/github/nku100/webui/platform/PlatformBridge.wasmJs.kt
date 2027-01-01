package io.github.nku100.webui.platform

import kotlinx.coroutines.await
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlin.js.Promise

private var ksuBridge: JsAny? = null

private fun requireKsuBridge(): JsAny {
    ksuBridge?.let { return it }
    return retainKsuBridgeJs()?.also { ksuBridge = it }
        ?: error("KernelSU bridge is not initialized")
}

/**
 * Keeps the KernelSU bridge's Java singleton wrappers alive for the lifetime of the page.
 *
 * WebView's JavaBridge can return `undefined` when the JS wrapper for a repeatedly returned
 * Java singleton has been collected but its weak bridge entry has not been cleaned up yet.
 * KernelSU's io(), pm(), and stream accessors return singletons, so holding them prevents
 * later calls from hitting that stale entry.
 */
@JsFun("""
() => {
    const ksu = typeof window !== 'undefined' ? window.ksu : undefined;
    if (!ksu || typeof ksu.io !== 'function' || typeof ksu.pm !== 'function') {
        return null;
    }
    const io = ksu.io();
    const pm = ksu.pm();
    if (!io || !pm) {
        return null;
    }
    const bridge = { ksu: ksu, io: io, pm: pm };
    try { bridge.fileInputStream = io.FileInputStream(); } catch (_) {}
    try { bridge.fileOutputStream = io.FileOutputStream(); } catch (_) {}
    try { bridge.randomAccessFile = io.RandomAccessFile(); } catch (_) {}
    return bridge;
}
""")
private external fun retainKsuBridgeJs(): JsAny?

@JsFun("""
() => {
    const ksu = typeof window !== 'undefined' ? window.ksu : undefined;
    return !!ksu &&
        typeof ksu.exec === 'function' &&
        typeof ksu.toast === 'function' &&
        (typeof ksu.enableEdgeToEdge === 'function' || typeof ksu.enableInsets === 'function') &&
        typeof ksu.io === 'function' &&
        typeof ksu.pm === 'function';
}
""")
private external fun hasKernelSuV1EntryPointsJs(): Boolean

internal fun hasKernelSuV1EntryPoints(): Boolean = hasKernelSuV1EntryPointsJs()

@JsFun("""
(bridge, command, options) => {
    return new Promise((resolve, reject) => {
        const callbackName = '__ksu_exec_' + Date.now() + '_' + Math.random().toString(36).slice(2);
        window[callbackName] = (errno, stdout, stderr) => {
            delete window[callbackName];
            resolve({ errno: errno, stdout: stdout, stderr: stderr });
        };
        try {
            bridge.ksu.exec(command, JSON.stringify(options), callbackName);
        } catch (e) {
            delete window[callbackName];
            reject(e);
        }
    });
}
""")
private external fun ksuExecJs(bridge: JsAny, command: String, options: JsAny): Promise<JsAny>

@JsFun("() => ({})")
private external fun emptyJsObject(): JsAny

@JsFun("(bridge, msg) => bridge.ksu.toast(msg)")
private external fun ksuToastJs(bridge: JsAny, message: String)

@JsFun("(bridge, v) => bridge.ksu.enableEdgeToEdge(v)")
private external fun ksuEnableEdgeToEdgeJs(bridge: JsAny, enable: Boolean)

@JsFun("""
(bridge) => {
    const ksu = bridge && bridge.ksu;
    if (!ksu) {
        return JSON.stringify({
            hasExec: false,
            hasToast: false,
            hasEnableEdgeToEdge: false,
            hasEnableInsets: false,
            pmVersion: 0,
            ioVersion: 0
        });
    }
    let pmVersion = 0;
    let ioVersion = 0;
    try {
        if (bridge.pm && typeof bridge.pm.version === 'function') {
            pmVersion = Number(bridge.pm.version()) || 0;
        }
    } catch (_) {}
    try {
        if (bridge.io && typeof bridge.io.version === 'function') {
            ioVersion = Number(bridge.io.version()) || 0;
        }
    } catch (_) {}
    return JSON.stringify({
        hasExec: typeof ksu.exec === 'function',
        hasToast: typeof ksu.toast === 'function',
        hasEnableEdgeToEdge: typeof ksu.enableEdgeToEdge === 'function',
        hasEnableInsets: typeof ksu.enableInsets === 'function',
        pmVersion: pmVersion,
        ioVersion: ioVersion
    });
}
""")
private external fun readHostCapabilitySnapshotJs(bridge: JsAny): String

@JsFun("(bridge, type) => bridge.pm.listPackages(type)")
private external fun ksuPmListPackagesJs(bridge: JsAny, type: String): String

@JsFun("(bridge, namesJson) => bridge.pm.getPackagesInfo(namesJson)")
private external fun ksuPmGetPackagesInfoJs(bridge: JsAny, namesJson: String): String

@JsFun("(bridge, path) => bridge.io.File(path).exists()")
private external fun ksuFileExistsJs(bridge: JsAny, path: String): Boolean

@JsFun("(bridge, path) => bridge.io.File(path).list()")
private external fun ksuListDirectoryJs(bridge: JsAny, path: String): String

@JsFun("(bridge, path) => bridge.io.File(path).clear()")
private external fun ksuClearFileJs(bridge: JsAny, path: String): Boolean

@JsFun("(bridge, path) => bridge.io.File(path).delete()")
private external fun ksuDeleteFileJs(bridge: JsAny, path: String): Boolean

@JsFun("""
(bridge, path, maxLines) => {
    const reader = bridge.randomAccessFile || (bridge.randomAccessFile = bridge.io.RandomAccessFile());
    const id = reader.open(path, 'r');
    if (!id) {
        throw new Error('Failed to open log file: ' + path);
    }
    try {
        const length = Number(reader.length(id));
        if (!Number.isFinite(length) || length <= 0) return '';
        const limit = Math.max(1, maxLines | 0);
        const chunks = [];
        let position = length;
        let newlines = 0;
        while (position > 0 && newlines <= limit) {
            const size = Math.min(65536, position);
            position -= size;
            if (!reader.seek(id, position)) break;
            const encoded = reader.readBytes(id, size);
            if (!encoded) break;
            const binary = atob(encoded);
            const bytes = new Uint8Array(binary.length);
            for (let i = 0; i < binary.length; i++) {
                bytes[i] = binary.charCodeAt(i);
            }
            for (let i = bytes.length - 1; i >= 0; i--) {
                if (bytes[i] === 10) newlines++;
            }
            chunks.push(bytes);
        }
        chunks.reverse();
        let total = 0;
        for (const chunk of chunks) total += chunk.length;
        const combined = new Uint8Array(total);
        let offset = 0;
        for (const chunk of chunks) {
            combined.set(chunk, offset);
            offset += chunk.length;
        }
        return new TextDecoder('utf-8').decode(combined);
    } finally {
        reader.close(id);
    }
}
""")
private external fun ksuReadFileTailJs(bridge: JsAny, path: String, maxLines: Int): String

@JsFun("""
(bridge, path) => {
    const input = bridge.fileInputStream || (bridge.fileInputStream = bridge.io.FileInputStream());
    return input.open(path);
}
""")
private external fun ksuInputStreamOpenJs(bridge: JsAny, path: String): String

@JsFun("""
(bridge, id, maxBytes) => {
    const input = bridge.fileInputStream || (bridge.fileInputStream = bridge.io.FileInputStream());
    return input.read(id, maxBytes);
}
""")
private external fun ksuInputStreamReadJs(bridge: JsAny, id: String, maxBytes: Int): String

@JsFun("""
(bridge, id) => {
    const input = bridge.fileInputStream || (bridge.fileInputStream = bridge.io.FileInputStream());
    return input.close(id);
}
""")
private external fun ksuInputStreamCloseJs(bridge: JsAny, id: String): Boolean

@JsFun("""
(bridge, path, append) => {
    const output = bridge.fileOutputStream || (bridge.fileOutputStream = bridge.io.FileOutputStream());
    return output.open(path, append);
}
""")
private external fun ksuOutputStreamOpenJs(bridge: JsAny, path: String, append: Boolean): String

@JsFun("""
(bridge, id, data) => {
    const output = bridge.fileOutputStream || (bridge.fileOutputStream = bridge.io.FileOutputStream());
    return output.write(id, data);
}
""")
private external fun ksuOutputStreamWriteJs(bridge: JsAny, id: String, data: String): Boolean

@JsFun("""
(bridge, id) => {
    const output = bridge.fileOutputStream || (bridge.fileOutputStream = bridge.io.FileOutputStream());
    return output.flush(id);
}
""")
private external fun ksuOutputStreamFlushJs(bridge: JsAny, id: String): Boolean

@JsFun("""
(bridge, id) => {
    const output = bridge.fileOutputStream || (bridge.fileOutputStream = bridge.io.FileOutputStream());
    return output.close(id);
}
""")
private external fun ksuOutputStreamCloseJs(bridge: JsAny, id: String): Boolean

@JsFun("(result) => result.errno")
private external fun getErrno(result: JsAny): Int

@JsFun("(result) => result.stdout")
private external fun getStdout(result: JsAny): String

@JsFun("(result) => result.stderr")
private external fun getStderr(result: JsAny): String

@JsFun("""(bridge, url) => {
    bridge.ksu.toast('Redirecting to ' + url);
    setTimeout(function() {
        var cb = '__open_url_' + Date.now() + '_' + Math.random().toString(36).slice(2);
        window[cb] = function(errno, stdout, stderr) {
            delete window[cb];
            if (errno !== 0) {
                bridge.ksu.toast('Failed to open URL: ' + (stderr || ('errno=' + errno)));
            }
        };
        try {
            var escaped = url.replace(/'/g, "'\\\\''");
            bridge.ksu.exec("am start -a android.intent.action.VIEW -d '" + escaped + "'", '{}', cb);
        } catch (e) {
            delete window[cb];
            bridge.ksu.toast('Failed to open URL: ' + e);
        }
    }, 100);
}""")
private external fun openUrlJs(bridge: JsAny, url: String)

private object WebViewFileInput : RawFileInput {
    override fun open(path: String): String = ksuInputStreamOpenJs(requireKsuBridge(), path)
    override fun read(id: String, maxBytes: Int): String =
        ksuInputStreamReadJs(requireKsuBridge(), id, maxBytes)
    override fun close(id: String): Boolean = ksuInputStreamCloseJs(requireKsuBridge(), id)
}

private object WebViewFileOutput : RawFileOutput {
    override fun open(path: String, append: Boolean): String =
        ksuOutputStreamOpenJs(requireKsuBridge(), path, append)
    override fun write(id: String, base64: String): Boolean =
        ksuOutputStreamWriteJs(requireKsuBridge(), id, base64)
    override fun flush(id: String): Boolean = ksuOutputStreamFlushJs(requireKsuBridge(), id)
    override fun close(id: String): Boolean = ksuOutputStreamCloseJs(requireKsuBridge(), id)
}

actual val isAndroidPlatform: Boolean = false

actual val platformKind: PlatformKind = PlatformKind.KERNELSU_WEBVIEW

actual fun preparePlatformHost(): HostSupport {
    val bridge = try {
        requireKsuBridge()
    } catch (_: Throwable) {
        return HostSupport.Unsupported
    }
    val snapshot = try {
        parseHostCapabilitySnapshot(readHostCapabilitySnapshotJs(bridge))
    } catch (_: Throwable) {
        return HostSupport.Unsupported
    }
    val support = evaluateHostSupport(snapshot)
    if (support == HostSupport.Supported) {
        try {
            if (snapshot.hasEnableEdgeToEdge) {
                ksuEnableEdgeToEdgeJs(bridge, true)
            } else {
                loadAPatchInsets()
            }
        } catch (_: Throwable) {
            return HostSupport.Unsupported
        }
    }
    return support
}

actual fun openUrl(url: String) = openUrlJs(requireKsuBridge(), url)

actual object PlatformBridge {
    actual suspend fun exec(command: String): ShellResult {
        val result = ksuExecJs(requireKsuBridge(), command, emptyJsObject()).await<JsAny>()
        return ShellResult(
            errno = getErrno(result),
            stdout = getStdout(result),
            stderr = getStderr(result),
        )
    }

    actual fun toast(message: String) {
        ksuToastJs(requireKsuBridge(), message)
    }

    actual suspend fun listPackages(): List<PackageInfo> {
        val bridge = requireKsuBridge()
        val names = parseKsuPackageNames(ksuPmListPackagesJs(bridge, "all"))
        check(names.isNotEmpty()) { "KernelSU package inventory is empty" }
        val rawMetadata = ksuPmGetPackagesInfoJs(bridge, Json.encodeToString(names))
        return normalizeKsuPackageMetadata(names, rawMetadata)
    }

    actual suspend fun readFile(path: String): String =
        readBytesChunked(WebViewFileInput, path) { yield() }.decodeToString()

    actual suspend fun readFileTail(path: String, maxLines: Int): String =
        tailLinesText(ksuReadFileTailJs(requireKsuBridge(), path, maxLines), maxLines)

    actual suspend fun fileExists(path: String): Boolean =
        ksuFileExistsJs(requireKsuBridge(), path)

    actual suspend fun listDirectory(path: String): List<String> =
        Json.decodeFromString(ksuListDirectoryJs(requireKsuBridge(), path))

    actual suspend fun writeFile(path: String, content: String) {
        writeBytesChunked(WebViewFileOutput, path, content.encodeToByteArray()) { yield() }
    }

    actual suspend fun clearFile(path: String) {
        if (!ksuClearFileJs(requireKsuBridge(), path)) {
            throw IllegalStateException("Failed to clear $path")
        }
    }

    actual suspend fun deleteFile(path: String) {
        if (!ksuDeleteFileJs(requireKsuBridge(), path)) {
            throw IllegalStateException("Failed to delete $path")
        }
    }
}
