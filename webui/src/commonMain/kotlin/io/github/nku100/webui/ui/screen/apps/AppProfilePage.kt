package io.github.nku100.webui.ui.screen.apps
import org.jetbrains.compose.resources.stringResource
import io.github.nku100.webui.generated.resources.*

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.data.PackageSettings
import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.ui.component.AppIconImage
import io.github.nku100.webui.ui.component.GlassMenuButton
import io.github.nku100.webui.ui.component.TrackOverlayBackDepth
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import io.github.nku100.webui.ui.component.EditableTextPreference
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

data class AppProfileUiState(
    val packageInfo: PackageInfo,
    val settings: PackageSettings,
    val isTargeted: Boolean,
)

data class AppProfileActions(
    val onBack: () -> Unit,
    val onChangeSettings: (before: PackageSettings, requested: PackageSettings) -> Unit,
    val onSaveText: suspend (before: PackageSettings, requested: PackageSettings) -> Boolean,
    val onToggleTarget: (enabled: Boolean) -> Unit,
    val onLaunchApp: () -> Unit = {},
    val onForceStopApp: () -> Unit = {},
    val onRestartApp: () -> Unit = {},
)

@Composable
fun AppProfilePage(
    state: AppProfileUiState,
    actions: AppProfileActions,
    bottomPadding: Dp,
    enableBlur: Boolean = false,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)

    val settings = state.settings

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = state.packageInfo.label,
                contentModifier = Modifier.topBarInsetsPadding(),
                backdrop = blurBackdrop,
                bandBrush = rememberGlassTopAppBarBandBrush(blurBackdrop),
                progressiveBlur = enableBlur,
                scrollBehavior = scrollBehavior,
                defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                navigationIcon = {
                    GlassIconButton(onClick = actions.onBack) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            modifier = Modifier.size(28.dp),
                            tint = colorScheme.onSurface,
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                },
                actions = {
                    GlassMenuButton(
                        icon = MiuixIcons.Symbol.More.toImageVector(),
                        contentDescription = stringResource(Res.string.more_options),
                        backdrop = blurBackdrop,
                    ) { dismiss ->
                        GlassPopupItem(
                            text = stringResource(Res.string.launch_app),
                            onClick = {
                                dismiss()
                                actions.onLaunchApp()
                            },
                        )
                        GlassPopupItem(
                            text = stringResource(Res.string.force_stop),
                            onClick = {
                                dismiss()
                                actions.onForceStopApp()
                            },
                        )
                        GlassPopupItem(
                            text = stringResource(Res.string.restart_app),
                            onClick = {
                                dismiss()
                                actions.onRestartApp()
                            },
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(blurBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            // App header
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // App icon
                    val pkg = state.packageInfo
                    AppIconImage(
                        iconModel = pkg.iconModel,
                        packageName = pkg.packageName,
                        contentDescription = pkg.label,
                        size = 64.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = pkg.label,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = pkg.packageName,
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            // Enable section
            item {
                SmallTitle(text = stringResource(Res.string.section_module))
            }
            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(Res.string.enable_for_this_app),
                        summary = stringResource(Res.string.enable_for_this_app_summary),
                        checked = state.isTargeted,
                        onCheckedChange = { actions.onToggleTarget(it) },
                    )
                }
            }

            // Log settings section
            item {
                SmallTitle(text = stringResource(Res.string.section_log_settings))
            }
            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    val logLevelOptions = listOf("DEBUG", "INFO", "WARN")
                    val expanded = remember { mutableStateOf(false) }
                    TrackOverlayBackDepth(expanded.value)
                    GlassDropdownPreference(
                        backdrop = blurBackdrop,
                        title = stringResource(Res.string.log_level),
                        summary = stringResource(Res.string.log_level_summary),
                        items = logLevelOptions,
                        selectedIndex = logLevelOptions.indexOf(settings.logLevel).coerceAtLeast(0),
                        onExpandedChange = { expanded.value = it },
                        onSelectedIndexChange = { idx ->
                            actions.onChangeSettings(settings, settings.copy(logLevel = logLevelOptions[idx]))
                        },
                    )
                    SwitchPreference(
                        title = stringResource(Res.string.dump_stack_trace),
                        summary = stringResource(Res.string.dump_stack_trace_summary),
                        checked = settings.dumpStackTrace,
                        onCheckedChange = { enabled ->
                            actions.onChangeSettings(settings, settings.copy(dumpStackTrace = enabled))
                        },
                    )
                }
            }

            // Log tag
            item {
                SmallTitle(text = stringResource(Res.string.section_log_tag))
            }
            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    EditableTextPreference(
                        title = stringResource(Res.string.custom_tag),
                        summary = settings.logTag.ifBlank { stringResource(Res.string.custom_tag_hint) },
                        value = settings.logTag,
                        dialogSummary = stringResource(Res.string.custom_tag_hint),
                        singleLine = true,
                        onSave = { before, value ->
                            actions.onSaveText(settings.copy(logTag = before), settings.copy(logTag = value))
                        },
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    EditableTextPreference(
                        title = stringResource(Res.string.section_note),
                        summary = settings.note.ifBlank { stringResource(Res.string.note_placeholder) },
                        value = settings.note,
                        dialogSummary = stringResource(Res.string.note_placeholder),
                        singleLine = false,
                        onSave = { before, value ->
                            actions.onSaveText(settings.copy(note = before), settings.copy(note = value))
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(bottomPadding)) }
        }
    }
}
