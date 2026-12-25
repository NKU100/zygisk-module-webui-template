package io.github.nku100.webui.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun SearchClearFocusGuard(
    active: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
)

/**
 * Focuses a non-interactive DOM input so Android WebView opens the IME before the Compose field
 * takes over. Keeping it out of hit testing avoids stealing taps from adjacent toolbar buttons.
 */
internal expect fun primeSearchImeFocus()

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
