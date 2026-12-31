package io.github.nku100.webui.ui.screen.logs

import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.back
import io.github.nku100.webui.generated.resources.clear_logs
import io.github.nku100.webui.generated.resources.delete_logs
import io.github.nku100.webui.generated.resources.done
import io.github.nku100.webui.generated.resources.error_prefix
import io.github.nku100.webui.generated.resources.filter
import io.github.nku100.webui.generated.resources.level_all
import io.github.nku100.webui.generated.resources.lines_count
import io.github.nku100.webui.generated.resources.loading
import io.github.nku100.webui.generated.resources.log_files
import io.github.nku100.webui.generated.resources.logs_title
import io.github.nku100.webui.generated.resources.no_logs_title
import io.github.nku100.webui.generated.resources.no_logs_yet
import io.github.nku100.webui.generated.resources.no_matching_logs
import io.github.nku100.webui.generated.resources.ok
import io.github.nku100.webui.generated.resources.pull_to_refresh
import io.github.nku100.webui.generated.resources.refreshing
import io.github.nku100.webui.generated.resources.release_to_refresh
import io.github.nku100.webui.generated.resources.search
import io.github.nku100.webui.generated.resources.search_logs
import io.github.nku100.webui.ui.component.GlassMenuButton
import io.github.nku100.webui.ui.component.SearchPanelOverlay
import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.component.SearchPanelState
import io.github.nku100.webui.ui.component.SearchTopBarAnim
import io.github.nku100.webui.ui.component.SearchTriggerButton
import io.github.nku100.webui.ui.component.StatusTag
import io.github.nku100.webui.ui.component.TrackOverlayBackDepth
import io.github.nku100.webui.ui.component.rememberSearchBarTopPadding
import io.github.nku100.webui.ui.util.dialogInsetsPadding
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Log1
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun LogsPage(
    state: LogsUiState,
    actions: LogsActions,
    searchPanel: SearchPanelState,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    onLogClick: (LogLine) -> Unit,
    enableBlur: Boolean = false,
    blurBackdrop: LayerBackdrop? = null,
) {
    val lazyListState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    var pageMenuExpanded by remember { mutableStateOf(false) }
    val pageLabels = remember(state.pages) { state.pages.map { it.displayName } }
    val selectedPageIndex = state.pages.indexOfFirst { it.path == state.selectedPage?.path }
    val isLatestPage = state.selectedPage != null &&
        state.pages.firstOrNull()?.path == state.selectedPage.path
    val shouldAutoScrollToLatest by remember {
        derivedStateOf {
            val firstVisible = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
            firstVisible <= 2
        }
    }
    LaunchedEffect(state.visibleLines) {
        if (state.visibleLines.isNotEmpty() && shouldAutoScrollToLatest) {
            lazyListState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(state.selectedPage?.path) {
        if (state.selectedPage != null) {
            lazyListState.scrollToItem(0)
        }
    }

    val newestFirstLines = remember(state.visibleLines) { state.visibleLines.asReversed() }
    val levelOptions = listOf(null) + LogLevel.entries.toList()
    val levelLabels = listOf(stringResource(Res.string.level_all)) + LogLevel.entries.map {
        it.name.lowercase().replaceFirstChar { c -> c.uppercase() }
    }
    val searchPanelCollapsed = searchPanel.phase == SearchPanelPhase.Collapsed ||
        searchPanel.phase == SearchPanelPhase.Collapsing

    Scaffold(
        topBar = {
            SearchTopBarAnim(visible = searchPanelCollapsed) {
                GlassTopAppBar(
                    title = stringResource(Res.string.logs_title),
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
                                modifier = Modifier.size(28.dp),
                                tint = colorScheme.onSurface,
                                contentDescription = stringResource(Res.string.back),
                            )
                        }
                    },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchTriggerButton(
                                label = stringResource(Res.string.search),
                                phase = searchPanel.phase,
                                onClick = searchPanel::expand,
                            )
                            GlassIconButton(
                                onClick = { if (state.selectedPage != null) actions.onClear() },
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                                    modifier = Modifier.size(28.dp),
                                    tint = colorScheme.onSurface,
                                    contentDescription = stringResource(
                                        if (state.selectedPage != null && !isLatestPage) {
                                            Res.string.delete_logs
                                        } else {
                                            Res.string.clear_logs
                                        },
                                    ),
                                )
                            }
                            GlassMenuButton(
                                icon = MiuixIcons.Symbol.Filter.toImageVector(),
                                contentDescription = stringResource(Res.string.filter),
                                backdrop = blurBackdrop,
                                tint = if (state.selectedLevel != null) {
                                    colorScheme.primary
                                } else {
                                    colorScheme.onSurface
                                },
                            ) { dismiss ->
                                levelLabels.forEachIndexed { index, label ->
                                    GlassPopupItem(
                                        text = label,
                                        selected = levelOptions[index] == state.selectedLevel,
                                        onClick = {
                                            dismiss()
                                            actions.onSelectLevel(levelOptions[index])
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 6.dp,
        )
        PullToRefresh(
            modifier = Modifier
                .then(blurBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .padding(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                ),
            isRefreshing = state.isRefreshing,
            pullToRefreshState = pullToRefreshState,
            onRefresh = actions.onRefresh,
            refreshTexts = listOf(
                stringResource(Res.string.pull_to_refresh),
                stringResource(Res.string.release_to_refresh),
                stringResource(Res.string.refreshing),
                stringResource(Res.string.done),
            ),
            contentPadding = contentPadding,
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
                overscrollEffect = null,
            ) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        TrackOverlayBackDepth(pageMenuExpanded)
                        GlassDropdownPreference(
                            backdrop = blurBackdrop,
                            title = stringResource(Res.string.log_files),
                            items = pageLabels,
                            enabled = state.pages.isNotEmpty(),
                            selectedIndex = selectedPageIndex,
                            onExpandedChange = { pageMenuExpanded = it },
                            onSelectedIndexChange = { index ->
                                state.pages.getOrNull(index)?.let(actions.onSelectPage)
                            },
                        )
                    }
                }

                if (state.selectedLevel != null) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusTag(
                                label = "≥ ${state.selectedLevel.name}",
                                backgroundColor = levelColor(state.selectedLevel).copy(alpha = 0.15f),
                                contentColor = levelColor(state.selectedLevel),
                            )
                        }
                    }
                }

                when {
                    state.isLoading -> {
                        item {
                            LogMessageCard(
                                title = stringResource(Res.string.loading),
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    state.errorMessage != null -> {
                        item {
                            LogMessageCard(
                                title = stringResource(
                                    Res.string.error_prefix,
                                    state.errorMessage.orEmpty(),
                                ),
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    state.visibleLines.isEmpty() -> {
                        item {
                            val isFiltered = state.selectedPage != null &&
                                (state.search.query.isNotBlank() ||
                                    state.selectedLevel != null)
                            LogMessageCard(
                                title = if (isFiltered) {
                                    stringResource(Res.string.no_matching_logs)
                                } else {
                                    stringResource(Res.string.no_logs_title)
                                },
                                summary = if (isFiltered) null else stringResource(Res.string.no_logs_yet),
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    else -> {
                        item {
                            SmallTitle(
                                text = stringResource(
                                    Res.string.lines_count,
                                    state.visibleLines.size,
                                )
                            )
                        }
                        itemsIndexed(
                            items = newestFirstLines,
                            key = { index, _ -> newestFirstLines.lastIndex - index },
                        ) { _, line ->
                            LogLineItem(
                                line = line,
                                onClick = { onLogClick(line) },
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(bottomPadding)) }
            }
        }
    }
}

@Composable
fun LogsSearchOverlay(
    state: LogsUiState,
    actions: LogsActions,
    searchPanel: SearchPanelState,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    onLogClick: (LogLine) -> Unit,
) {
    val dynamicTopPadding = rememberSearchBarTopPadding(scrollBehavior)
    val newestFirstLines = remember(state.visibleLines) { state.visibleLines.asReversed() }
    val imeBottomPadding = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

    SearchPanelOverlay(
        state = searchPanel,
        label = stringResource(Res.string.search_logs),
        query = state.search.query,
        onQueryChange = actions.onQueryChanged,
        resultStatus = state.search.resultStatus,
        isActive = true,
        onCancel = { searchPanel.collapse() },
        defaultContent = {},
        resultContent = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
            ) {
                item { Spacer(Modifier.height(6.dp)) }
                when {
                    state.visibleLines.isEmpty() -> {
                        item {
                            val isFiltered = state.search.query.isNotBlank()
                            LogMessageCard(
                                title = if (isFiltered) {
                                    stringResource(Res.string.no_matching_logs)
                                } else {
                                    stringResource(Res.string.no_logs_title)
                                },
                                summary = if (isFiltered) null else stringResource(Res.string.no_logs_yet),
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = newestFirstLines,
                            key = { index, _ -> newestFirstLines.lastIndex - index },
                        ) { _, line ->
                            LogLineItem(
                                line = line,
                                onClick = { onLogClick(line) },
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(maxOf(bottomPadding, imeBottomPadding))) }
            }
        },
        onCloseCompleted = actions.onClearSearch,
        topPadding = dynamicTopPadding,
    )
}

@Composable
private fun LogLineItem(
    line: LogLine,
    onClick: () -> Unit,
) {
    val displayText = line.displayText()
    val layoutDirection = LocalLayoutDirection.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        onClick = onClick,
        showIndication = true,
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = line.displayTitle(),
                    modifier = Modifier.basicMarquee(),
                    fontWeight = FontWeight(550),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                if (displayText.isNotBlank()) {
                    Text(
                        text = displayText,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariantSummary,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                line.timestamp?.let {
                    Text(
                        text = it,
                        modifier = Modifier.basicMarquee(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight(550),
                        color = colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusTag(
                        label = line.level.name.take(1),
                        backgroundColor = levelColor(line.level).copy(alpha = 0.15f),
                        contentColor = levelColor(line.level),
                    )
                    line.pid?.takeIf { it.isNotBlank() }?.let { pid ->
                        StatusTag(
                            label = "PID $pid",
                            backgroundColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                        )
                    }
                    line.tid?.takeIf { it.isNotBlank() }?.let { tid ->
                        StatusTag(
                            label = "TID $tid",
                            backgroundColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
            Image(
                modifier = Modifier
                    .graphicsLayer {
                        if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                    }
                    .padding(start = 8.dp)
                    .size(width = 10.dp, height = 16.dp),
                imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorScheme.onSurfaceVariantActions),
            )
        }
    }
}

@Composable
internal fun LogDetailDialog(
    line: LogLine?,
    backdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
) {
    var lastLine by remember { mutableStateOf<LogLine?>(null) }
    if (line != null) lastLine = line
    val displayLine = lastLine ?: return

    GlassDialog(
        backdrop = backdrop,
        show = line != null,
        modifier = Modifier.dialogInsetsPadding(),
        title = displayLine.displayTitle(),
        onDismissRequest = onDismiss,
        content = {
            Column {
                SelectionContainer(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = displayLine.detailText(),
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlassDialogButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss,
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(
                        text = stringResource(Res.string.ok),
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        },
    )
}

@Composable
private fun LogMessageCard(
    title: String,
    modifier: Modifier,
    summary: String? = null,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = MiuixIcons.Symbol.Log1.toImageVector(),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight(550),
                color = colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            if (summary != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    fontSize = 14.sp,
                    color = colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
    }
}

@Composable
fun levelColor(level: LogLevel): Color = when (level) {
    LogLevel.VERBOSE -> colorScheme.onSurfaceVariantSummary
    LogLevel.DEBUG -> Color(0xFF4DA6FF)
    LogLevel.INFO -> Color(0xFF4CAF50)
    LogLevel.WARN -> Color(0xFFFFA000)
    LogLevel.ERROR -> Color(0xFFF44336)
    LogLevel.FATAL -> Color(0xFFD50000)
    LogLevel.UNKNOWN -> colorScheme.onSurfaceVariantSummary
}
