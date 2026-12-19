package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable

/**
 * Cross-platform BackHandler for the active screen. On Android, intercepts the system
 * back gesture/button. On wasmJs, registers with BrowserHistorySync so WebView back
 * consumes handlers in reverse registration order before falling back to tabs.
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
