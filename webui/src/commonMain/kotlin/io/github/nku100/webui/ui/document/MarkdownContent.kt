package io.github.nku100.webui.ui.document

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.compose.LocalMarkdownA11yLabels
import com.mikepenz.markdown.compose.LocalMarkdownComponents
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.LocalTableRowIndex
import com.mikepenz.markdown.compose.elements.MarkdownAlert
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.compose.elements.MarkdownTable
import com.mikepenz.markdown.compose.elements.MarkdownTableBasicText
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.MarkdownAlertType
import com.mikepenz.markdown.model.MarkdownState
import com.mikepenz.markdown.model.NoOpImageTransformerImpl
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.markdownAlertDimens
import com.mikepenz.markdown.model.markdownAlertPadding
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.markdownPadding
import com.mikepenz.markdown.model.rememberMarkdownState
import com.mikepenz.markdown.utils.findAlertType
import com.mikepenz.markdown.utils.resolveImageAlt
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.document_alert_caution
import io.github.nku100.webui.generated.resources.document_alert_important
import io.github.nku100.webui.generated.resources.document_alert_note
import io.github.nku100.webui.generated.resources.document_alert_tip
import io.github.nku100.webui.generated.resources.document_alert_warning
import io.github.nku100.webui.generated.resources.document_details
import org.intellij.markdown.MarkdownElementTypes.IMAGE
import org.intellij.markdown.MarkdownTokenTypes.Companion.EOL
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes.HEADER
import org.intellij.markdown.flavours.gfm.GFMTokenTypes.CELL
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

private val BodyStyle = TextStyle(fontSize = 15.sp, lineHeight = 23.sp)
private val SummaryStyle = BodyStyle.copy(
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
private val BlockSpacing = 12.dp

@Composable
internal fun MarkdownContent(
    text: String,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    restoring: Boolean = false,
) {
    val blocks = remember(text) { parseOfflineDocument(text) }
    var expanded by rememberSaveable(text) { mutableStateOf(emptyList<Int>()) }
    val states = blocks.mapIndexed { index, block ->
        key(index) {
            when (block) {
                is OfflineDocumentBlock.Markdown -> rememberMarkdownState(block.text)
                is OfflineDocumentBlock.Details -> if (index in expanded) rememberMarkdownState(block.body) else null
            }
        }
    }
    // Measuring a loading placeholder would clamp a restored scroll offset to zero.
    var waiting by remember(text, restoring) { mutableStateOf(restoring) }
    if (waiting) {
        if (states.filterNotNull().any { it.state.collectAsState().value is State.Loading }) return
        SideEffect { waiting = false }
    }
    val handler = remember(onOpenLink) {
        object : UriHandler {
            override fun openUri(uri: String) = onOpenLink(uri)
        }
    }
    CompositionLocalProvider(LocalUriHandler provides handler) {
        SelectionContainer {
            Column(
                modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(BlockSpacing),
            ) {
                blocks.forEachIndexed { index, block ->
                    val state = states[index]
                    if (block is OfflineDocumentBlock.Details) {
                        SectionRow(
                            block.summary.ifBlank { stringResource(Res.string.document_details) },
                            open = state != null,
                        ) {
                            expanded = if (state == null) expanded + index else expanded - index
                        }
                        if (state != null) {
                            val lineColor = colorScheme.onSurface.copy(alpha = .13f)
                            Column(
                                Modifier.fillMaxWidth().drawBehind {
                                    val x = 6.dp.toPx()
                                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                                }.padding(start = 22.dp),
                            ) { MarkdownBlock(block.body, state, restoring) }
                        }
                    } else if (block is OfflineDocumentBlock.Markdown) {
                        MarkdownBlock(block.text, checkNotNull(state), restoring)
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownBlock(text: String, markdownState: MarkdownState, restoring: Boolean) {
    val c = colorScheme
    val body = BodyStyle.copy(color = c.onSurface)
    fun heading(size: Int) = body.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.SemiBold)
    val mono = body.copy(fontFamily = FontFamily.Monospace)
    val typography = DefaultMarkdownTypography(
        h1 = heading(29), h2 = heading(24), h3 = heading(20), h4 = heading(18), h5 = heading(16), h6 = heading(15),
        text = body, paragraph = body, code = mono.copy(fontSize = 13.sp, lineHeight = 20.sp), inlineCode = mono,
        quote = body, ordered = body, bullet = body, list = body,
        textLink = TextLinkStyles(style = SpanStyle(color = c.primary)), table = body,
        alertTitle = body.copy(fontWeight = FontWeight.SemiBold),
    )
    val colors = DefaultMarkdownColors(
        text = c.onSurface, codeBackground = c.surfaceVariant, inlineCodeBackground = c.surfaceVariant,
        dividerColor = c.outline.copy(alpha = .5f), tableBackground = c.surface,
        highlightText = c.onSurface, highlightBackground = c.primary.copy(alpha = .18f),
    )
    val codeBlock: @Composable (String, String?, TextStyle) -> Unit = { code, language, style ->
        MarkdownCodeBackground(colors.codeBackground, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), language = language) {
            BasicText(code, Modifier.horizontalScroll(rememberScrollState()).padding(16.dp), style)
        }
    }
    val components = markdownComponents(
        codeFence = { MarkdownCodeFence(it.content, it.node, block = codeBlock) },
        codeBlock = { MarkdownCodeBlock(it.content, it.node, block = codeBlock) },
        blockQuote = { quote ->
            val label = LocalMarkdownA11yLabels.current.blockquote
            MarkdownBlocks(
                quote.content, quote.node.children, spacing = 8.dp,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.drawBehind {
                    val width = 3.dp.toPx()
                    val x = if (layoutDirection == LayoutDirection.Ltr) width / 2 else size.width - width / 2
                    drawLine(colors.dividerColor, Offset(x, 0f), Offset(x, size.height), width)
                }.padding(start = 14.dp),
            )
        },
        table = { table ->
            MarkdownTable(
                content = table.content, node = table.node, style = table.typography.table, columnWidth = null,
                headerBlock = { values, row, _, style -> TableRow(values, row, style) },
                rowBlock = { values, row, _, style -> TableRow(values, row, style) },
            )
        },
        image = { image -> Text(image.node.resolveImageAlt(image.content).orEmpty(), style = image.typography.text) },
        inlineImage = { image -> Text(image.node.resolveImageAlt(image.content).orEmpty(), style = image.typography.text) },
        alert = { alert ->
            val type = alert.node.findAlertType(alert.content) ?: MarkdownAlertType.NOTE
            val title = when (type) {
                MarkdownAlertType.NOTE -> stringResource(Res.string.document_alert_note)
                MarkdownAlertType.TIP -> stringResource(Res.string.document_alert_tip)
                MarkdownAlertType.IMPORTANT -> stringResource(Res.string.document_alert_important)
                MarkdownAlertType.WARNING -> stringResource(Res.string.document_alert_warning)
                MarkdownAlertType.CAUTION -> stringResource(Res.string.document_alert_caution)
            }
            MarkdownAlert(alert.content, alert.node, type, title = title, style = alert.typography.alertTitle)
        },
    )
    val imageAltAnnotator = remember {
        markdownAnnotator { content, node ->
            if (node.type == IMAGE) {
                append(node.resolveImageAlt(content).orEmpty())
                true
            } else false
        }
    }

    @Composable
    fun RenderMarkdown(state: State.Success, modifier: Modifier) {
        val nodes = remember(state) { state.node.children }
        val complex = !restoring && (nodes.size > 28 || state.content.length > 10_000)
        val initialLimit = remember(nodes, complex) {
            if (!complex) nodes.size else {
                val first = nodes.indexOfFirst { it.type != EOL }
                if (first < 0) nodes.size else (first + 1..nodes.size).firstOrNull { limit -> limit >= nodes.size || nodes[limit].type != EOL } ?: nodes.size
            }
        }
        var visibleLimit by remember(state) { mutableIntStateOf(initialLimit) }
        LaunchedEffect(state, nodes, complex) {
            if (complex) {
                var cursor = visibleLimit
                while (cursor < nodes.size) {
                    withFrameNanos { }
                    var added = 0
                    while (cursor < nodes.size && added < 8) {
                        if (nodes[cursor].type != EOL) added++
                        cursor++
                    }
                    while (cursor < nodes.size && nodes[cursor].type == EOL) cursor++
                    visibleLimit = cursor
                }
            }
        }
        MarkdownBlocks(state.content, nodes.take(visibleLimit), spacing = BlockSpacing, modifier = modifier)
    }

    Markdown(
        markdownState = markdownState,
        colors = colors,
        typography = typography,
        padding = markdownPadding(
            list = 0.dp, listItemTop = 2.dp, listItemBottom = 2.dp,
            alert = markdownAlertPadding(
                container = PaddingValues(start = 14.dp), content = PaddingValues(0.dp),
                bar = PaddingValues.Absolute(left = 1.5.dp), titleSpacing = 8.dp,
            ),
        ),
        dimens = markdownDimens(tableCellPadding = 8.dp, alert = markdownAlertDimens(barThickness = 3.dp)),
        components = components,
        annotator = imageAltAnnotator,
        imageTransformer = NoOpImageTransformerImpl(),
        loading = { Text("…", modifier = it) },
        error = { Text(text, modifier = it, color = c.onSurface) },
        success = { state, _, modifier -> RenderMarkdown(state, modifier) },
    )
}

@Composable
private fun MarkdownBlocks(content: String, nodes: List<ASTNode>, spacing: Dp, modifier: Modifier) {
    val components = LocalMarkdownComponents.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        nodes.forEach { node ->
            if (node.type != EOL) {
                key(node.startOffset, node.type) { MarkdownElement(node, components, content, includeSpacer = false) }
            }
        }
    }
}

// The renderer exposes one padding value for both axes. Keep its table scrolling and inline text rendering.
@Composable
private fun TableRow(content: String, row: ASTNode, style: TextStyle) {
    val header = row.type == HEADER
    val rowIndex = if (header) 0 else LocalTableRowIndex.current
    val cellStyle = if (header) style.copy(fontWeight = FontWeight.SemiBold) else style
    Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        row.children.filter { it.type == CELL }.forEachIndexed { index, cell ->
            Box(
                Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp).semantics {
                    if (header) heading()
                    collectionItemInfo = CollectionItemInfo(rowIndex, 1, index, 1)
                },
            ) {
                MarkdownTableBasicText(content, cell, cellStyle, maxLines = Int.MAX_VALUE)
            }
        }
    }
}

@Composable
private fun SectionRow(summary: String, open: Boolean, onClick: () -> Unit) {
    val c = colorScheme
    val angle by animateFloatAsState(if (open) 90f else 0f, tween(170))
    val label = buildAnnotatedString {
        val emphasis = Regex("\\*\\*(.+?)\\*\\*").find(summary)
        val title = SpanStyle(color = c.onSurface, fontWeight = FontWeight.SemiBold)
        if (emphasis != null) {
            append(summary.substring(0, emphasis.range.first))
            withStyle(title) { append(emphasis.groupValues[1]) }
            append(summary.substring(emphasis.range.last + 1))
        } else {
            val first = summary.substringBefore(':')
            withStyle(title) { append(first) }
            append(summary.removePrefix(first))
        }
    }
    val firstLineHeight = with(LocalDensity.current) { SummaryStyle.lineHeight.toDp() }
    // Keep Compose's minimum touch target from extending into the paragraph gap or the expanded text.
    val parent = LocalViewConfiguration.current
    val titleConfig = remember(parent) {
        object : ViewConfiguration by parent {
            override val minimumTouchTargetSize = parent.minimumTouchTargetSize.copy(height = 0.dp)
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides titleConfig) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Box(Modifier.height(firstLineHeight), contentAlignment = Alignment.Center) {
                Icon(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(14.dp).rotate(angle), tint = c.onSurfaceVariantSummary)
            }
            Text(label, Modifier.padding(start = 10.dp), color = c.onSurfaceVariantSummary, style = SummaryStyle)
        }
    }
}
