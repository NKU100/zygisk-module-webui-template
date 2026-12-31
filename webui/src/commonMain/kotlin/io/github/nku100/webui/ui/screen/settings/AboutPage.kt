package io.github.nku100.webui.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.data.ModuleMetadata
import io.github.nku100.webui.generated.resources.*
import io.github.nku100.webui.platform.PlatformBridge
import io.github.nku100.webui.platform.copyText
import io.github.nku100.webui.platform.openUrl
import io.github.nku100.webui.ui.util.projectUrl
import io.github.nku100.webui.ui.animation.about.AboutBackground
import io.github.nku100.webui.ui.animation.about.AboutBackgroundPainter
import io.github.nku100.webui.ui.animation.about.isAboutShaderSupported
import io.github.nku100.webui.ui.screen.home.forDisplay
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.OuterScreenApps
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun AboutPage(
    metadata: ModuleMetadata,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    enableBlur: Boolean,
    visible: Boolean,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val list = rememberLazyListState()
    var headerHeight by remember { mutableIntStateOf(0) }
    val progress by remember {
        derivedStateOf {
            when {
                list.firstVisibleItemIndex > 0 -> 1f
                headerHeight == 0 -> 0f
                else -> (list.firstVisibleItemScrollOffset.toFloat() / headerHeight).coerceIn(0f, 1f)
            }
        }
    }
    val barBackdrop = rememberDefaultBlurBackdrop(enableBlur)
    val supported = enableBlur && isAboutShaderSupported()
    var failed by remember(supported) { mutableStateOf(false) }
    val painter = remember(supported, failed) {
        if (supported && !failed) runCatching { AboutBackgroundPainter() }.getOrNull() else null
    }
    val background = if (painter != null) rememberLayerBackdrop(backgroundColor = colorScheme.surface) else null
    Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = barBackdrop,
                expandable = false,
                title = stringResource(Res.string.about),
                contentModifier = Modifier.topBarInsetsPadding(),
                defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                scrollBehavior = scrollBehavior,
                progressiveBlur = enableBlur,
                titleAlpha = { ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                backgroundAlpha = { if (progress == 1f) 1f else 0f },
                isContentScrolled = list.canScrollBackward,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        val direction = LocalLayoutDirection.current
                        Icon(
                            modifier = Modifier.size(28.dp).graphicsLayer {
                                if (direction == LayoutDirection.Rtl) scaleX = -1f
                            },
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = stringResource(Res.string.back),
                            tint = colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().then(barBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier),
        ) {
            val viewport = (maxHeight - innerPadding.calculateTopPadding() - innerPadding.calculateBottomPadding())
                .coerceAtLeast(0.dp)
            val available = with(LocalDensity.current) { (viewport - bottomPadding).roundToPx().coerceAtLeast(0) }
            if (painter != null && background != null) {
                AboutBackground(
                    painter = painter,
                    onFailure = { failed = true },
                    visible = visible,
                    alpha = { 1f - progress },
                    modifier = Modifier.fillMaxSize().layerBackdrop(background),
                )
            }
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().overScrollVertical().nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item(key = "header") {
                    AboutHeader(
                        metadata = metadata.forDisplay(ModuleInfo.MODULE_NAME),
                        background = background,
                        offset = {
                            val scroll = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else headerHeight
                            pinnedHeaderOffset(scroll, headerHeight, available)
                        },
                        modifier = Modifier.fillMaxWidth().onSizeChanged { headerHeight = it.height },
                    )
                }
                item(key = "info") {
                    Column(
                        modifier = Modifier.heightIn(min = viewport).padding(horizontal = 12.dp)
                            .padding(bottom = bottomPadding + 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ModuleCards(metadata.author, onOpenNotices)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutHeader(
    metadata: ModuleMetadata,
    background: LayerBackdrop?,
    offset: () -> Int,
    modifier: Modifier,
) {
    val gap = 64.dp
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    var nameHeight by remember { mutableIntStateOf(0) }
    var versionHeight by remember(metadata.version) { mutableIntStateOf(0) }
    val stages = AboutHeaderStages(gapPx, nameHeight, versionHeight)

    // Keep the header fixed as cards approach it. The real list item owns the hit area and
    // its measured height, so reflowing a long module name also updates the fade thresholds.
    Column(
        modifier = modifier.graphicsLayer { translationY = offset().toFloat() }
            .padding(start = 20.dp, end = 20.dp, top = 92.dp, bottom = gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(88.dp)
                .fadeHeader { stages.icon(offset()) }
                .background(colorScheme.primary, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = moduleLogo(),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = Color.White,
            )
        }
        Text(
            text = metadata.name,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = colorScheme.onBackground,
            modifier = Modifier.onSizeChanged { nameHeight = it.height }
                .padding(top = 12.dp, bottom = 5.dp)
                .fadeHeader { stages.name(offset()) }
                .titleColors(background),
        )
        if (metadata.version.isNotBlank()) {
            Text(
                text = metadata.version,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().onSizeChanged { versionHeight = it.height }
                    .fadeHeader { stages.version(offset()) }
                    .copyOnLongPress(metadata.version),
            )
        }
    }
}

private fun moduleLogo() = MiuixIcons.Symbol.OuterScreenApps.toImageVector(weight = SymbolWeights.Max)

private fun Modifier.fadeHeader(progress: () -> Float) = graphicsLayer {
    val fraction = progress()
    alpha = 1f - fraction
    scaleX = 1f - 0.05f * fraction
    scaleY = scaleX
}

@Composable
private fun Modifier.titleColors(background: LayerBackdrop?): Modifier {
    if (background == null) return this
    val dark = colorScheme.surface.luminance() < 0.5f
    val colors = remember(dark) {
        val blend = if (dark) {
            listOf(
                BlendColorEntry(Color(0xe6a1a1a1), BlurBlendMode.ColorDodge),
                BlendColorEntry(Color(0x4de6e6e6), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xff1af500), BlurBlendMode.Lab),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0xcc4a4a4a), BlurBlendMode.ColorBurn),
                BlendColorEntry(Color(0xff4f4f4f), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xff1af200), BlurBlendMode.Lab),
            )
        }
        BlurColors(blendColors = blend)
    }
    return textureBlur(
        backdrop = background,
        shape = RoundedCornerShape(0.dp),
        blurRadius = 150f,
        colors = colors,
        contentBlendMode = BlendMode.DstIn,
    )
}

@Composable
private fun ModuleCards(author: String, onOpenNotices: () -> Unit) {
    val colors = GlassCardDefaults.colors(color = GlassCardDefaults.color())
    GlassCard(modifier = Modifier.fillMaxWidth(), colors = colors) {
        if (author.isNotBlank()) {
            BasicComponent(title = stringResource(Res.string.author), summary = author)
        }
        BasicComponent(
            title = stringResource(Res.string.module_id),
            summary = ModuleInfo.MODULE_ID,
            modifier = Modifier.copyOnLongPress(ModuleInfo.MODULE_ID),
        )
        BasicComponent(
            title = stringResource(Res.string.config_path),
            summary = ModuleInfo.CONFIG_PATH,
            modifier = Modifier.copyOnLongPress(ModuleInfo.CONFIG_PATH),
        )
    }
    GlassCard(modifier = Modifier.fillMaxWidth(), colors = colors) {
        projectUrl(ModuleInfo.MODULE_REPO)?.let { repo ->
            ArrowPreference(title = stringResource(Res.string.source_code), onClick = { openUrl(repo) })
        }
        ArrowPreference(title = stringResource(Res.string.open_source_notices), onClick = onOpenNotices)
    }
}

@Composable
private fun Modifier.copyOnLongPress(value: String): Modifier {
    val label = stringResource(Res.string.copy_value)
    val success = stringResource(Res.string.copied_value)
    val failure = stringResource(Res.string.copy_failed)
    val scope = rememberCoroutineScope()
    fun copy() {
        scope.launch {
            PlatformBridge.toast(if (copyText(value)) success else failure)
        }
    }
    return semantics { onLongClick(label) { copy(); true } }
        .pointerInput(value, success, failure) { detectTapGestures(onLongPress = { copy() }) }
}
