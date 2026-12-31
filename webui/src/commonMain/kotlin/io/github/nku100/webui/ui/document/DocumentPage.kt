package io.github.nku100.webui.ui.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.back
import io.github.nku100.webui.generated.resources.document_license_text_title
import io.github.nku100.webui.generated.resources.document_license_title
import io.github.nku100.webui.generated.resources.document_load_failed
import io.github.nku100.webui.generated.resources.document_loading
import io.github.nku100.webui.generated.resources.open_source_notices
import io.github.nku100.webui.platform.openUrl
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun DocumentPage(
    path: String,
    bottomPadding: Dp,
    onOpenDocument: (String) -> Unit,
    onBack: () -> Unit,
    enableBlur: Boolean,
) {
    val allowedPath = path.takeIf { it in offlineDocumentPaths }
    val scrollState = rememberSaveable(allowedPath, saver = ScrollState.Saver) { ScrollState(0) }
    var loadState by remember(allowedPath) { mutableStateOf<DocumentLoadState>(DocumentLoadState.Loading) }
    LaunchedEffect(allowedPath) {
        loadState = try {
            if (allowedPath == null) DocumentLoadState.Failed
            else DocumentLoadState.Loaded(Res.readBytes("files/$allowedPath").decodeToString())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DocumentLoadState.Failed
        }
    }
    val blur = rememberDefaultBlurBackdrop(enableBlur)
    val title = when (allowedPath) {
        "THIRD_PARTY_NOTICES.md" -> stringResource(Res.string.open_source_notices)
        "LICENSE" -> stringResource(Res.string.document_license_title)
        else -> stringResource(Res.string.document_license_text_title)
    }
    val onOpenLink: (String) -> Unit = remember(path, onOpenDocument) {
        { uri ->
            when (val target = resolveDocumentLink(path, uri, ModuleInfo.MODULE_REPO)) {
                is DocumentLink.Local -> onOpenDocument(target.path)
                is DocumentLink.External -> openUrl(target.url)
                null -> Unit
            }
        }
    }
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
        topBar = {
            GlassTopAppBar(
                title = title,
                contentModifier = Modifier.topBarInsetsPadding(),
                backdrop = blur,
                bandBrush = rememberGlassTopAppBarBandBrush(blur),
                progressiveBlur = enableBlur,
                scrollBehavior = scrollBehavior,
                defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.ChevronBackward.toImageVector(), stringResource(Res.string.back))
                    }
                },
            )
        },
    ) { insets ->
        when (val state = loadState) {
            DocumentLoadState.Loading -> Text(stringResource(Res.string.document_loading), Modifier.padding(insets).padding(16.dp))
            DocumentLoadState.Failed -> Text(stringResource(Res.string.document_load_failed), Modifier.padding(insets).padding(16.dp))
            is DocumentLoadState.Loaded -> {
                val contentModifier = Modifier.fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .then(blur?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                    .padding(insets)
                    .verticalScroll(scrollState)
                    .padding(bottom = bottomPadding)
                if (path.endsWith(".md")) {
                    val body = remember(state.text) { removeLeadingDocumentHeading(state.text) }
                    val restoring = remember(scrollState) { scrollState.value > 0 }
                    MarkdownContent(body, onOpenLink, contentModifier, restoring)
                } else {
                    SelectionContainer {
                        Text(
                            state.text,
                            contentModifier.padding(16.dp),
                            fontFamily = FontFamily.Monospace,
                            color = colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

private sealed interface DocumentLoadState {
    data object Loading : DocumentLoadState
    data class Loaded(val text: String) : DocumentLoadState
    data object Failed : DocumentLoadState
}
