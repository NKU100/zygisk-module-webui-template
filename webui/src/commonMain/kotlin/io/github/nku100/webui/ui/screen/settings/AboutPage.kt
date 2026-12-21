package io.github.nku100.webui.ui.screen.settings
import org.jetbrains.compose.resources.stringResource
import io.github.nku100.webui.generated.resources.*

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.platform.openUrl
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun AboutPage(
    bottomPadding: Dp,
    onBack: () -> Unit,
    moduleAuthor: String = "",
    enableBlur: Boolean = false,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = stringResource(Res.string.about),
                contentModifier = Modifier.topBarInsetsPadding(),
                backdrop = blurBackdrop,
                bandBrush = rememberGlassTopAppBarBandBrush(blurBackdrop),
                progressiveBlur = enableBlur,
                scrollBehavior = scrollBehavior,
                defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = stringResource(Res.string.back),
                            modifier = Modifier.size(28.dp),
                            tint = colorScheme.onBackground
                        )
                    }
                }
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(blurBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            // Module Info
            item {
                Card(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    BasicComponent(
                        title = stringResource(Res.string.module_id),
                        summary = ModuleInfo.MODULE_ID,
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Info.toImageVector(),
                                modifier = Modifier.padding(end = 6.dp),
                                contentDescription = stringResource(Res.string.module_id),
                                tint = colorScheme.onBackground
                            )
                        },
                    )
                }
            }

            // Author
            item {
                Card(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    BasicComponent(
                        title = stringResource(Res.string.author),
                        summary = moduleAuthor,
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Profile.toImageVector(),
                                modifier = Modifier.padding(end = 6.dp),
                                contentDescription = stringResource(Res.string.author),
                                tint = colorScheme.onBackground
                            )
                        },
                    )
                }
            }

            // Source Code
            item {
                Card(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth(),
                ) {
                    ArrowPreference(
                        title = stringResource(Res.string.source_code),
                        summary = ModuleInfo.MODULE_REPO.removePrefix("https://"),
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Link.toImageVector(),
                                modifier = Modifier.padding(end = 6.dp),
                                contentDescription = stringResource(Res.string.source_code),
                                tint = colorScheme.onBackground
                            )
                        },
                        onClick = { openUrl(ModuleInfo.MODULE_REPO) },
                    )
                }
            }

            // License
            item {
                Card(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .fillMaxWidth(),
                ) {
                    BasicComponent(
                        title = stringResource(Res.string.license),
                        summary = stringResource(Res.string.license_value),
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Document.toImageVector(),
                                modifier = Modifier.padding(end = 6.dp),
                                contentDescription = stringResource(Res.string.license),
                                tint = colorScheme.onBackground
                            )
                        },
                    )
                }
                Spacer(Modifier.height(bottomPadding))
            }
        }
    }
}
