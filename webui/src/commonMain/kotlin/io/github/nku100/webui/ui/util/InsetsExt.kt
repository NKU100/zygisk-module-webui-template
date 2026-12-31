package io.github.nku100.webui.ui.util

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.platform.navigationBarBottomPadding
import io.github.nku100.webui.platform.statusBarTopPadding

/**
 * Returns the status bar top padding that should be applied manually to the TopAppBar.
 *
 * On Android, the miuix TopAppBar handles status bar insets via WindowInsets.systemBars,
 * so this returns 0.dp.
 * On wasmJs (KernelSU WebView), WindowInsets.systemBars returns 0 because Compose for Web
 * has no native insets support. This returns the actual status bar height read from
 * the --safe-area-inset-top CSS variable injected by KernelSU after enableEdgeToEdge(true).
 */
@Composable
fun wasmStatusBarPadding(): Dp =
    if (!isAndroidPlatform) statusBarTopPadding() else 0.dp

/**
 * Whether TopAppBar should handle its own WindowInsets padding.
 * true on Android (system WindowInsets available), false on wasmJs (manually handled via [wasmStatusBarPadding]).
 */
val topBarDefaultWindowInsetsPadding: Boolean get() = isAndroidPlatform

/**
 * Applies wasmJs status bar top padding to glass top bar content.
 *
 * Android receives system bar insets through WindowInsets, while wasmJs reads KernelSU's
 * safe-area CSS variable and passes it through this modifier.
 */
@Composable
fun Modifier.topBarInsetsPadding(): Modifier {
    val statusBarPadding = wasmStatusBarPadding()
    return this.padding(top = statusBarPadding)
}

// Miuix handles navigation bars on Android. WebView only exposes the inset through KernelSU.
@Composable
internal fun Modifier.dialogInsetsPadding(): Modifier =
    if (isAndroidPlatform) this else padding(bottom = navigationBarBottomPadding())
