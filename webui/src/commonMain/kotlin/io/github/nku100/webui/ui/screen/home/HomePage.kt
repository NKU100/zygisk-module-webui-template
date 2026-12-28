package io.github.nku100.webui.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Immutable
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.platform.RootEnvironment
import io.github.nku100.webui.platform.RootImplementation
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.platform.openUrl
import org.jetbrains.compose.resources.stringResource
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import io.github.nku100.webui.generated.resources.*

@Immutable
data class HomeUiState(
    val rootEnvironment: RootEnvironment? = null,
    val moduleEnabled: Boolean = true,
    val targetPackageCount: Int? = null,
    val moduleId: String = ModuleInfo.MODULE_ID,
    val moduleName: String = "",
    val moduleVersion: String = "",
    val configPath: String = ModuleInfo.CONFIG_PATH,
)

data class HomeActions(
    val onRefreshRoot: () -> Unit = {},
    val onStatusClick: () -> Unit,
    val onTargetAppsClick: () -> Unit,
)

@Composable
fun HomePage(
    state: HomeUiState,
    actions: HomeActions,
    bottomPadding: Dp,
    enableBlur: Boolean = false,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = state.moduleName,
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
                    StatusCard(state = state, actions = actions)
                    RootCard(state.rootEnvironment, actions.onRefreshRoot)
                    InfoCard(state = state)
                    SourceCodeCard(onOpenUrl = { openUrl(ModuleInfo.MODULE_REPO) })
                }
                Spacer(Modifier.height(bottomPadding))
            }
        }
    }
}

@Composable
private fun RootCard(environment: RootEnvironment?, onRefresh: () -> Unit) {
    val implementation = when (environment?.implementation) {
        RootImplementation.MAGISK -> "Magisk"
        RootImplementation.KERNEL_SU -> "KernelSU"
        RootImplementation.APATCH -> "APatch"
        else -> stringResource(Res.string.root_unknown)
    }
    Card {
        BasicComponent(
            title = stringResource(Res.string.root_implementation),
            summary = when {
                environment == null -> stringResource(Res.string.root_unchecked)
                !environment.available -> stringResource(Res.string.root_unavailable)
                environment.version.isBlank() -> implementation
                else -> "$implementation · ${environment.version}"
            },
            onClick = onRefresh,
        )
    }
}

@Composable
private fun StatusCard(state: HomeUiState, actions: HomeActions) {
    val isDark = MiuixTheme.colorSchemeMode in setOf(ColorSchemeMode.Dark, ColorSchemeMode.MonetDark)
    val working = state.moduleEnabled && state.rootEnvironment?.available == true
    val status = when {
        state.rootEnvironment == null -> stringResource(Res.string.root_unchecked)
        !state.rootEnvironment.available -> stringResource(Res.string.root_required)
        state.moduleEnabled -> stringResource(Res.string.status_working)
        else -> stringResource(Res.string.status_disabled)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            colors = CardDefaults.defaultColors(
                color = when {
                    working && isDark -> Color(0xFF1A3825)
                    working -> Color(0xFFDFFAE4)
                    isDark -> Color(0xFF310808)
                    else -> Color(0xFFF8E2E2)
                }
            ),
            onClick = actions.onStatusClick,
            showIndication = true,
            pressFeedbackType = PressFeedbackType.Tilt
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(38.dp, 45.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Icon(
                        modifier = Modifier.size(170.dp),
                        imageVector = if (working) {
                            Icons.Rounded.CheckCircleOutline
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        tint = if (working) {
                                Color(0xFF36D167)
                            } else {
                                Color(0xFFF72727)
                            },
                        contentDescription = status
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(all = 16.dp)
                ) {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = status,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = state.moduleVersion,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                insideMargin = PaddingValues(16.dp),
                onClick = actions.onTargetAppsClick,
                showIndication = true,
                pressFeedbackType = PressFeedbackType.Tilt
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(Res.string.target_apps),
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = state.targetPackageCount?.toString() ?: "—",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(state: HomeUiState) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            InfoText(title = stringResource(Res.string.module_id), content = state.moduleId)
            InfoText(title = stringResource(Res.string.version), content = state.moduleVersion)
            InfoText(
                title = stringResource(Res.string.config_path),
                content = state.configPath,
                bottomPadding = 0.dp,
            )
        }
    }
}

@Composable
private fun InfoText(
    title: String,
    content: String,
    bottomPadding: Dp = 24.dp,
) {
    Text(
        text = title,
        fontSize = MiuixTheme.textStyles.headline1.fontSize,
        fontWeight = FontWeight.Medium,
        color = colorScheme.onSurface
    )
    Text(
        text = content,
        fontSize = MiuixTheme.textStyles.body2.fontSize,
        color = colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(top = 2.dp, bottom = bottomPadding)
    )
}

@Composable
private fun SourceCodeCard(onOpenUrl: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(
            title = stringResource(Res.string.source_code),
            summary = stringResource(Res.string.view_on_github),
            endActions = {
                Icon(
                    imageVector = MiuixIcons.Symbol.Link.toImageVector(),
                    tint = colorScheme.onSurface,
                    contentDescription = null
                )
            },
            onClick = onOpenUrl
        )
    }
}
