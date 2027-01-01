package io.github.nku100.webui.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.nku100.webui.platform.isAndroidPlatform
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassTextField

/**
 * Covers a collapsed search trigger with a non-focusable DOM surface so Android WebView receives
 * native focus before the Compose search field requests the IME. A plain element avoids
 * Chromium's touch adjustment retargeting nearby canvas controls to an editable input overlay.
 */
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

/**
 * Focuses a non-interactive DOM input so Android WebView opens the IME before the Compose field
 * takes over. Keeping it out of hit testing avoids stealing taps from adjacent toolbar buttons.
 */
internal expect fun primeSearchImeFocus()

@Composable
internal fun EditableInputField(
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean,
    enabled: Boolean,
    modifier: Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            maxLines = if (singleLine) 1 else 4,
            readOnly = !isAndroidPlatform,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().editableInputOverlay(value, enabled, singleLine),
        )
    }
}

private val DigitsOnly = InputTransformation {
    if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
}

@Composable
internal fun EditableNumberField(
    state: TextFieldState,
    enabled: Boolean,
    modifier: Modifier,
    trailingIcon: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        GlassTextField(
            // In WebView the DOM input paints the digits over the glass background.
            state = if (isAndroidPlatform) state else remember { TextFieldState() },
            enabled = enabled,
            readOnly = !isAndroidPlatform,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            inputTransformation = DigitsOnly,
            modifier = Modifier.editableInputOverlay(state.text.toString(), enabled, singleLine = true, numeric = true),
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
internal expect fun Modifier.editableInputOverlay(
    value: String,
    enabled: Boolean,
    singleLine: Boolean,
    numeric: Boolean = false,
): Modifier

internal expect fun readEditableInputValue(fallback: String): String

internal expect fun hideEditableInput()
