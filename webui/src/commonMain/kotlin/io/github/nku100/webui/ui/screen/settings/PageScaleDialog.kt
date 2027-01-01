package io.github.nku100.webui.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.cancel
import io.github.nku100.webui.generated.resources.ok
import io.github.nku100.webui.generated.resources.page_scale
import io.github.nku100.webui.ui.component.EditableNumberField
import io.github.nku100.webui.ui.component.OverlayBackHandler
import io.github.nku100.webui.ui.component.hideEditableInput
import io.github.nku100.webui.ui.component.readEditableInputValue
import io.github.nku100.webui.ui.theme.normalizePageScale
import io.github.nku100.webui.ui.util.dialogInsetsPadding
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun pageScaleFromPercent(text: String): Float? {
    if (!text.all(Char::isDigit)) return null
    val percent = text.toIntOrNull() ?: return null
    return normalizePageScale(percent / 100f)
}

@Composable
internal fun PageScaleDialog(
    show: Boolean,
    scale: Float,
    backdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
    onScaleChange: (Float) -> Unit,
) {
    if (show) {
        DisposableEffect(Unit) { onDispose { hideEditableInput() } }
    }
    OverlayBackHandler(enabled = show, onBack = onDismiss)
    GlassDialog(
        show = show,
        backdrop = backdrop,
        modifier = Modifier.dialogInsetsPadding(),
        title = stringResource(Res.string.page_scale),
        summary = "80% - 110%",
        onDismissRequest = onDismiss,
    ) {
        val field = remember(show) { TextFieldState((scale * 100).roundToInt().toString()) }
        EditableNumberField(
            modifier = Modifier.padding(bottom = 16.dp),
            state = field,
            enabled = show,
            trailingIcon = {
                Text(
                    text = "%",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            GlassDialogButton(modifier = Modifier.weight(1f), onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
            GlassDialogButton(
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
                onClick = {
                    val value = pageScaleFromPercent(readEditableInputValue(field.text.toString()))
                    onDismiss()
                    if (value != null && value != scale) onScaleChange(value)
                },
            ) {
                Text(stringResource(Res.string.ok))
            }
        }
    }
}
