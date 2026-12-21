package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun SearchImeFocusPrimer(
    active: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
)

@Composable
internal expect fun SearchClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
)

@Composable
internal expect fun EditableInputField(
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean,
    enabled: Boolean,
    modifier: Modifier,
)

internal expect fun readEditableInputValue(fallback: String): String

internal expect fun hideEditableInput()
