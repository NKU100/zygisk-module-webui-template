package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

private class RegisteredBackHandler(val onBack: () -> Unit)

private val registeredBackHandlers = mutableListOf<RegisteredBackHandler>()

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}

        val handler = RegisteredBackHandler { currentOnBack() }
        registeredBackHandlers += handler
        onDispose { registeredBackHandlers.remove(handler) }
    }
}

internal fun dispatchPlatformBackHandler(): Boolean {
    val handler = registeredBackHandlers.lastOrNull() ?: return false
    handler.onBack()
    return true
}
