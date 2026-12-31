package io.github.nku100.webui.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.cancel
import io.github.nku100.webui.generated.resources.config_conflicting_value
import io.github.nku100.webui.generated.resources.save
import io.github.nku100.webui.ui.util.dialogInsetsPadding
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
fun EditableTextPreference(
    backdrop: LayerBackdrop?,
    title: String,
    summary: String,
    value: String,
    dialogSummary: String,
    singleLine: Boolean,
    onSave: suspend (before: String, requested: String) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var original by rememberSaveable { mutableStateOf(value) }
    var showDialog by rememberSaveable { mutableStateOf(false) }
    // A previous save can roll back while a new draft is open. Reset only on open.
    var draft by rememberSaveable { mutableStateOf(value) }

    fun dismissInput() {
        if (saving) return
        hideEditableInput()
        showDialog = false
    }

    ArrowPreference(
        title = title,
        summary = summary,
        onClick = {
            hideEditableInput()
            failed = false
            original = value
            draft = value
            showDialog = true
        },
    )

    OverlayBackHandler(enabled = showDialog) { dismissInput() }
    GlassDialog(
        show = showDialog,
        backdrop = backdrop,
        modifier = Modifier.dialogInsetsPadding(),
        title = title,
        summary = if (failed && original != value) {
            stringResource(Res.string.config_conflicting_value, value)
        } else dialogSummary,
        onDismissRequest = { dismissInput() },
    ) {
        Column {
            EditableInputField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = singleLine,
                enabled = showDialog && !saving,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                GlassDialogButton(
                    enabled = !saving,
                    onClick = { dismissInput() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(Res.string.cancel))
                }
                GlassDialogButton(
                    role = GlassDialogButtonRole.Primary,
                    enabled = !saving,
                    onClick = {
                        if (showDialog && !saving) {
                            val before = if (failed) value else original
                            draft = readEditableInputValue(draft)
                            hideEditableInput()
                            saving = true
                            scope.launch {
                                try {
                                    failed = !onSave(before, draft)
                                    if (!failed) showDialog = false
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(Res.string.save))
                }
            }
        }
    }
}
