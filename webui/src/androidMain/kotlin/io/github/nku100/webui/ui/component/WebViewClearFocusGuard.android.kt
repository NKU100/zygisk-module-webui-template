package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun WebViewClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier,
) = Unit
