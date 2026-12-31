package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.await
import kotlin.js.Promise

internal actual suspend fun readDeviceInfo(): DeviceInfo {
    val result = PlatformBridge.exec(
        """
        getprop ro.product.marketname
        getprop ro.product.model
        getprop ro.build.version.release
        getprop ro.build.version.sdk
        """.trimIndent()
    )
    return if (result.errno == 0) DeviceInfo.fromProperties(result.stdout) else DeviceInfo()
}

@JsFun("""async text => {
    try {
        await navigator.clipboard.writeText(text);
        return true;
    } catch (_) {
        return false;
    }
}""")
private external fun writeClipboard(text: String): Promise<JsBoolean>

internal actual suspend fun copyText(text: String) = writeClipboard(text).await<JsBoolean>().toBoolean()

@JsFun("""report => {
    const handler = () => report(!document.hidden);
    document.addEventListener('visibilitychange', handler);
    handler();
    return handler;
}""")
private external fun observeVisibility(report: (Boolean) -> Unit): JsAny

@JsFun("handler => document.removeEventListener('visibilitychange', handler)")
private external fun removeVisibilityObserver(handler: JsAny)

@Composable
internal actual fun HostVisibilityEffect(onChange: (Boolean) -> Unit) {
    val report by rememberUpdatedState(onChange)
    DisposableEffect(Unit) {
        val handler = observeVisibility { report(it) }
        onDispose { removeVisibilityObserver(handler) }
    }
}
