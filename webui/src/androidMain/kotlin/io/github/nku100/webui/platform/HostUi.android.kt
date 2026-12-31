package io.github.nku100.webui.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal actual suspend fun readDeviceInfo() = DeviceInfo(
    model = Build.MODEL.orEmpty(),
    release = Build.VERSION.RELEASE.orEmpty(),
    api = Build.VERSION.SDK_INT,
)

internal actual suspend fun copyText(text: String): Boolean {
    val clipboard = PlatformBridge.appContext?.getSystemService(ClipboardManager::class.java) ?: return false
    return runCatching { clipboard.setPrimaryClip(ClipData.newPlainText(null, text)) }.isSuccess
}

@Composable
internal actual fun HostVisibilityEffect(onChange: (Boolean) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val report by rememberUpdatedState(onChange)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> report(false)
                Lifecycle.Event.ON_START -> report(true)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}
