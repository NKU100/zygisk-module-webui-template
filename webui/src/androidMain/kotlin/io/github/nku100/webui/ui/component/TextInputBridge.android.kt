package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun SearchImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
) = Unit

@Composable
internal actual fun SearchClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier,
) = Unit

internal actual fun primeSearchImeFocus() = Unit

@Composable
internal actual fun Modifier.editableInputOverlay(
    value: String,
    enabled: Boolean,
    singleLine: Boolean,
    numeric: Boolean,
): Modifier = this

internal actual fun readEditableInputValue(fallback: String): String = fallback

internal actual fun hideEditableInput() = Unit
