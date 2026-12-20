package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Receives taps on the search clear button without moving focus away from Compose's editable
 * element in Android WebView.
 */
@Composable
internal expect fun WebViewClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
)
