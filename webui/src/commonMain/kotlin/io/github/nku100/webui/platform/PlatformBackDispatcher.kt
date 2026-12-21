package io.github.nku100.webui.platform

import androidx.compose.runtime.Composable

/**
 * Receives system/browser back requests whenever [enabled] is true.
 * [backDepth] is the number of pending in-app back actions available at the current UI state.
 * Platform implementations must not dispatch requests they would exit on.
 */
@Composable
expect fun PlatformBackDispatcher(
    enabled: Boolean,
    backDepth: Int,
    onBack: () -> Unit,
)
