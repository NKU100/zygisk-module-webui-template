package io.github.nku100.webui.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.app.ModuleState
import io.github.nku100.webui.app.ModuleStatus
import io.github.nku100.webui.generated.resources.*
import io.github.nku100.webui.platform.DeviceInfo
import io.github.nku100.webui.platform.openUrl
import io.github.nku100.webui.ui.util.projectUrl
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BookCourseSchedule
import top.yukonga.miuix.kmp.icon.symbol.PhoneBackupRestore
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun HomePage(
    moduleState: ModuleState,
    deviceInfo: DeviceInfo,
    onRefresh: () -> Unit,
    bottomPadding: Dp,
    enableBlur: Boolean,
) {
    val module = moduleState.moduleMetadata.forDisplay(ModuleInfo.MODULE_NAME)
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = module.name,
                contentModifier = Modifier.topBarInsetsPadding(),
                backdrop = blurBackdrop,
                bandBrush = rememberGlassTopAppBarBandBrush(blurBackdrop),
                progressiveBlur = enableBlur,
                scrollBehavior = scrollBehavior,
                defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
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
                .then(blurBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatusCard(moduleState, onRefresh)
                    DeviceCard(deviceInfo)
                    ProjectLinks()
                }
                Spacer(Modifier.height(bottomPadding))
            }
        }
    }
}

@Composable
private fun StatusCard(state: ModuleState, onRefresh: () -> Unit) {
    val status = state.status
    val dark = MiuixTheme.colorSchemeMode in setOf(ColorSchemeMode.Dark, ColorSchemeMode.MonetDark)
    val background = when (status) {
        ModuleStatus.Checking, ModuleStatus.Disabled -> colorScheme.surfaceContainer
        ModuleStatus.Enabled -> when {
            state.config.enableMonet -> colorScheme.secondaryContainerVariant
            dark -> Color(0xFF1A3825)
            else -> Color(0xFFDFFAE4)
        }
        ModuleStatus.RootRequired, ModuleStatus.ConfigError -> colorScheme.errorContainer
    }
    val foreground = when {
        status == ModuleStatus.RootRequired || status == ModuleStatus.ConfigError -> colorScheme.onErrorContainer
        status == ModuleStatus.Enabled && state.config.enableMonet -> colorScheme.onSecondaryContainerVariant
        else -> colorScheme.onSurfaceContainer
    }
    val title = when (status) {
        ModuleStatus.Checking -> Res.string.status_checking
        ModuleStatus.RootRequired -> Res.string.root_required
        ModuleStatus.ConfigError -> Res.string.config_read_error
        ModuleStatus.Enabled -> Res.string.status_enabled
        ModuleStatus.Disabled -> Res.string.status_disabled
    }
    val detail = when (status) {
        ModuleStatus.Checking -> null
        ModuleStatus.RootRequired, ModuleStatus.ConfigError -> stringResource(Res.string.retry_status)
        ModuleStatus.Enabled, ModuleStatus.Disabled ->
            state.rootEnvironment?.description(stringResource(Res.string.root_unknown))
    }
    val refreshLabel = stringResource(Res.string.refresh_status)

    Card(
        modifier = Modifier.fillMaxWidth().semantics { onClick(label = refreshLabel, action = null) },
        colors = CardDefaults.defaultColors(color = background, contentColor = foreground),
        onClick = onRefresh,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)) {
            val icon = when (status) {
                ModuleStatus.Checking -> null
                ModuleStatus.Disabled -> Icons.Rounded.PauseCircleOutline
                ModuleStatus.Enabled -> Icons.Rounded.CheckCircleOutline
                ModuleStatus.RootRequired, ModuleStatus.ConfigError -> Icons.Rounded.ErrorOutline
            }
            if (icon != null) {
                Icon(
                    modifier = Modifier.align(Alignment.BottomEnd).offset(27.dp, 31.dp).size(110.dp),
                    imageVector = icon,
                    tint = when (status) {
                        ModuleStatus.Enabled -> if (state.config.enableMonet) {
                            colorScheme.primary.copy(alpha = 0.8f)
                        } else Color(0xFF36D167)
                        ModuleStatus.Disabled -> colorScheme.onSurfaceVariantSummary
                        else -> colorScheme.error
                    },
                    contentDescription = null,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = stringResource(title),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = foreground,
                    )
                    val version = state.moduleMetadata.version
                    if (version.isNotBlank()) {
                        Text(
                            text = stringResource(Res.string.module_version, version),
                            modifier = Modifier.padding(top = 1.dp, end = 60.dp),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = foreground,
                        )
                    }
                }
                if (detail != null) {
                    Text(
                        text = detail,
                        modifier = Modifier.padding(top = 10.dp, end = 72.dp),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = foreground,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(device: DeviceInfo) {
    val androidVersion = when {
        device.release.isNotBlank() && device.api != null -> "Android ${device.release} (API ${device.api})"
        device.release.isNotBlank() -> "Android ${device.release}"
        device.api != null -> "API ${device.api}"
        else -> ""
    }
    if (device.model.isBlank() && androidVersion.isBlank()) return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (device.model.isNotBlank()) {
                DeviceRow(
                    MiuixIcons.Symbol.PhoneBackupRestore.toImageVector(weight = SymbolWeights.Medium),
                    stringResource(Res.string.device_model),
                    device.model,
                )
            }
            if (androidVersion.isNotBlank()) {
                DeviceRow(
                    MiuixIcons.Symbol.Tags.toImageVector(weight = SymbolWeights.Medium),
                    stringResource(Res.string.android_version),
                    androidVersion,
                )
            }
        }
    }
}

@Composable
private fun DeviceRow(icon: ImageVector, title: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.padding(end = 12.dp).size(24.dp),
            tint = colorScheme.onSurface,
        )
        Column {
            Text(
                text = title,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            Text(
                text = value,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ProjectLinks() {
    val repo = projectUrl(ModuleInfo.MODULE_REPO) ?: return
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(Res.string.project_intro),
            summary = stringResource(Res.string.project_intro_summary),
            startAction = {
                Icon(
                    imageVector = MiuixIcons.Symbol.BookCourseSchedule.toImageVector(weight = SymbolWeights.Medium),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                    tint = colorScheme.onBackground,
                )
            },
            onClick = { openUrl("$repo#readme") },
        )
    }
}
