package io.github.nku100.webui.platform

import kotlinx.coroutines.await
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlin.js.Promise

@JsFun("""
(command, options) => {
    return new Promise((resolve, reject) => {
        const callbackName = '__ksu_exec_' + Date.now() + '_' + Math.random().toString(36).slice(2);
        window[callbackName] = (errno, stdout, stderr) => {
            delete window[callbackName];
            resolve({ errno: errno, stdout: stdout, stderr: stderr });
        };
        try {
            ksu.exec(command, JSON.stringify(options), callbackName);
        } catch (e) {
            delete window[callbackName];
            reject(e);
        }
    });
}
""")
private external fun ksuExecJs(command: String, options: JsAny): Promise<JsAny>

@JsFun("() => ({})")
private external fun emptyJsObject(): JsAny

@JsFun("(msg) => ksu.toast(msg)")
private external fun ksuToastJs(message: String)

@JsFun("(v) => ksu.enableEdgeToEdge(v)")
private external fun ksuEnableEdgeToEdgeJs(enable: Boolean)

@JsFun("""
() => {
    const ksu = typeof window !== 'undefined' ? window.ksu : undefined;
    if (!ksu) {
        return JSON.stringify({
            hasExec: false,
            hasToast: false,
            hasEnableEdgeToEdge: false,
            pmVersion: 0,
            ioVersion: 0
        });
    }
    let pmVersion = 0;
    let ioVersion = 0;
    try {
        if (typeof ksu.pm === 'function') pmVersion = Number(ksu.pm().version()) || 0;
    } catch (_) {}
    try {
        if (typeof ksu.io === 'function') ioVersion = Number(ksu.io().version()) || 0;
    } catch (_) {}
    return JSON.stringify({
        hasExec: typeof ksu.exec === 'function',
        hasToast: typeof ksu.toast === 'function',
        hasEnableEdgeToEdge: typeof ksu.enableEdgeToEdge === 'function',
        pmVersion: pmVersion,
        ioVersion: ioVersion
    });
}
""")
private external fun readHostCapabilitySnapshotJs(): String

@JsFun("(type) => ksu.pm().listPackages(type)")
private external fun ksuPmListPackagesJs(type: String): String

@JsFun("(namesJson) => ksu.pm().getPackagesInfo(namesJson)")
private external fun ksuPmGetPackagesInfoJs(namesJson: String): String

@JsFun("(path) => ksu.io().File(path).exists()")
private external fun ksuFileExistsJs(path: String): Boolean

@JsFun("(path) => ksu.io().FileInputStream().open(path)")
private external fun ksuInputStreamOpenJs(path: String): String

@JsFun("(id, maxBytes) => ksu.io().FileInputStream().read(id, maxBytes)")
private external fun ksuInputStreamReadJs(id: String, maxBytes: Int): String

@JsFun("(id) => ksu.io().FileInputStream().close(id)")
private external fun ksuInputStreamCloseJs(id: String): Boolean

@JsFun("(path, append) => ksu.io().FileOutputStream().open(path, append)")
private external fun ksuOutputStreamOpenJs(path: String, append: Boolean): String

@JsFun("(id, data) => ksu.io().FileOutputStream().write(id, data)")
private external fun ksuOutputStreamWriteJs(id: String, data: String): Boolean

@JsFun("(id) => ksu.io().FileOutputStream().flush(id)")
private external fun ksuOutputStreamFlushJs(id: String): Boolean

@JsFun("(id) => ksu.io().FileOutputStream().close(id)")
private external fun ksuOutputStreamCloseJs(id: String): Boolean

@JsFun("(result) => result.errno")
private external fun getErrno(result: JsAny): Int

@JsFun("(result) => result.stdout")
private external fun getStdout(result: JsAny): String

@JsFun("(result) => result.stderr")
private external fun getStderr(result: JsAny): String

@JsFun("() => typeof window !== 'undefined' && typeof window.ksu !== 'undefined' && window.ksu != null")
private external fun hasKsuApiJs(): Boolean

@JsFun("""(url) => {
    if (typeof window.ksu !== 'undefined' && window.ksu.exec) {
        if (window.ksu.toast) window.ksu.toast('Redirecting to ' + url);
        setTimeout(function() {
            var cb = '__open_url_' + Date.now() + '_' + Math.random().toString(36).slice(2);
            window[cb] = function(errno, stdout, stderr) {
                delete window[cb];
                if (errno !== 0) window.open(url, '_blank');
            };
            try {
                var escaped = url.replace(/'/g, "'\\\\''");
                window.ksu.exec("am start -a android.intent.action.VIEW -d '" + escaped + "'", '{}', cb);
            }
            catch(e) { delete window[cb]; window.open(url, '_blank'); }
        }, 100);
    } else {
        window.open(url, '_blank');
    }
}""")
private external fun openUrlJs(url: String)

private object WebViewFileInput : RawFileInput {
    override fun open(path: String): String = ksuInputStreamOpenJs(path)
    override fun read(id: String, maxBytes: Int): String = ksuInputStreamReadJs(id, maxBytes)
    override fun close(id: String): Boolean = ksuInputStreamCloseJs(id)
}

private object WebViewFileOutput : RawFileOutput {
    override fun open(path: String, append: Boolean): String = ksuOutputStreamOpenJs(path, append)
    override fun write(id: String, base64: String): Boolean = ksuOutputStreamWriteJs(id, base64)
    override fun flush(id: String): Boolean = ksuOutputStreamFlushJs(id)
    override fun close(id: String): Boolean = ksuOutputStreamCloseJs(id)
}

actual val isAndroidPlatform: Boolean = false

actual val platformKind: PlatformKind = PlatformKind.KERNELSU_WEBVIEW

actual fun preparePlatformHost(): HostSupport {
    val snapshot = try {
        parseHostCapabilitySnapshot(readHostCapabilitySnapshotJs())
    } catch (_: Exception) {
        return HostSupport.Unsupported
    }
    val support = evaluateHostSupport(snapshot)
    if (support == HostSupport.Supported) {
        try {
            ksuEnableEdgeToEdgeJs(true)
        } catch (_: Throwable) {
            return HostSupport.Unsupported
        }
    }
    return support
}

actual fun hasPlatformApi(): Boolean = hasKsuApiJs()

actual fun openUrl(url: String) = openUrlJs(url)

actual object PlatformBridge {
    actual suspend fun exec(command: String): ShellResult {
        val result = ksuExecJs(command, emptyJsObject()).await<JsAny>()
        return ShellResult(
            errno = getErrno(result),
            stdout = getStdout(result),
            stderr = getStderr(result),
        )
    }

    actual fun toast(message: String) {
        ksuToastJs(message)
    }

    actual suspend fun listPackages(): List<PackageInfo> {
        val names = parseKsuPackageNames(ksuPmListPackagesJs("all"))
        check(names.isNotEmpty()) { "KernelSU package inventory is empty" }
        val rawMetadata = ksuPmGetPackagesInfoJs(Json.encodeToString(names))
        return normalizeKsuPackageMetadata(names, rawMetadata)
    }

    actual suspend fun readFile(path: String): String =
        readBytesChunked(WebViewFileInput, path) { yield() }.decodeToString()

    actual suspend fun fileExists(path: String): Boolean = ksuFileExistsJs(path)

    actual suspend fun writeFile(path: String, content: String) {
        writeBytesChunked(WebViewFileOutput, path, content.encodeToByteArray()) { yield() }
    }
}
