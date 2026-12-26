package io.github.nku100.webui.ui.screen.apps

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.app.AppSortConfig
import io.github.nku100.webui.app.AppSortType
import io.github.nku100.webui.app.AppsState
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.configured
import io.github.nku100.webui.generated.resources.done
import io.github.nku100.webui.generated.resources.logs_title
import io.github.nku100.webui.generated.resources.menu_sort
import io.github.nku100.webui.generated.resources.more_options
import io.github.nku100.webui.generated.resources.pull_to_refresh
import io.github.nku100.webui.generated.resources.refreshing
import io.github.nku100.webui.generated.resources.release_to_refresh
import io.github.nku100.webui.generated.resources.root_list_failed
import io.github.nku100.webui.generated.resources.root_retry_hint
import io.github.nku100.webui.generated.resources.search
import io.github.nku100.webui.generated.resources.search_apps
import io.github.nku100.webui.generated.resources.show_system_apps
import io.github.nku100.webui.generated.resources.sort_by_name
import io.github.nku100.webui.generated.resources.sort_by_package_name
import io.github.nku100.webui.generated.resources.sort_reverse
import io.github.nku100.webui.generated.resources.tab_apps
import io.github.nku100.webui.generated.resources.targeted
import io.github.nku100.webui.platform.PackageInfo
import io.github.nku100.webui.ui.component.AppIconImage
import io.github.nku100.webui.ui.component.GlassMenuButton
import io.github.nku100.webui.ui.component.SearchPanelOverlay
import io.github.nku100.webui.ui.component.SearchPanelPhase
import io.github.nku100.webui.ui.component.SearchPanelState
import io.github.nku100.webui.ui.component.SearchTopBarAnim
import io.github.nku100.webui.ui.component.SearchTriggerButton
import io.github.nku100.webui.ui.component.StatusTag
import io.github.nku100.webui.ui.component.rememberSearchBarTopPadding
import io.github.nku100.webui.ui.util.RecompositionTracker
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import io.github.nku100.webui.ui.util.rememberGlassTopAppBarBandBrush
import io.github.nku100.webui.ui.util.topBarDefaultWindowInsetsPadding
import io.github.nku100.webui.ui.util.topBarInsetsPadding
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.MoreCircle
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

data class AppsActions(
    val onRefresh: () -> Unit = {},
    val onToggleShowSystemApps: () -> Unit = {},
    val onQueryChanged: (String) -> Unit = {},
    val onClearSearch: () -> Unit = {},
    val onUpdateSortConfig: (AppSortConfig) -> Unit = {},
    val onNavigateToProfile: (String) -> Unit = {},
    val onOpenLogs: () -> Unit = {},
)

@Composable
fun AppsPage(
    state: AppsState,
    actions: AppsActions,
    searchPanel: SearchPanelState,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    enableBlur: Boolean = false,
    isActive: Boolean = true,
) {
    val blurBackdrop = rememberDefaultBlurBackdrop(enableBlur)
    val lazyListState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val prevRefreshing = remember { booleanArrayOf(false) }
    if (prevRefreshing[0] && !state.isRefreshing) {
        lazyListState.requestScrollToItem(0)
    }
    prevRefreshing[0] = state.isRefreshing
    val displayPackages = state.visiblePackages
    val searchPanelCollapsed = searchPanel.phase == SearchPanelPhase.Collapsed ||
        searchPanel.phase == SearchPanelPhase.Collapsing

    Scaffold(
        topBar = {
            Column {
                SearchTopBarAnim(visible = searchPanelCollapsed) {
                    GlassTopAppBar(
                        title = stringResource(Res.string.tab_apps),
                        contentModifier = Modifier.topBarInsetsPadding(),
                        backdrop = blurBackdrop,
                        bandBrush = rememberGlassTopAppBarBandBrush(blurBackdrop),
                        progressiveBlur = enableBlur,
                        scrollBehavior = scrollBehavior,
                        defaultWindowInsetsPadding = topBarDefaultWindowInsetsPadding,
                        navigationIcon = {
                            GlassIconButton(onClick = actions.onOpenLogs) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Notes.toImageVector(),
                                    modifier = Modifier.size(28.dp),
                                    tint = colorScheme.onSurface,
                                    contentDescription = stringResource(Res.string.logs_title),
                                )
                            }
                        },
                        actions = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SearchTriggerButton(
                                    label = stringResource(Res.string.search),
                                    phase = searchPanel.phase,
                                    onClick = searchPanel::expand,
                                    isActive = isActive,
                                )
                                GlassMenuButton(
                                    icon = MiuixIcons.Symbol.Sort1.toImageVector(),
                                    contentDescription = stringResource(Res.string.menu_sort),
                                    backdrop = blurBackdrop,
                                ) { dismiss ->
                                    val sortEntries = listOf(
                                        AppSortType.NAME to Res.string.sort_by_name,
                                        AppSortType.PACKAGE_NAME to Res.string.sort_by_package_name,
                                    )
                                    sortEntries.forEach { (type, label) ->
                                        GlassPopupItem(
                                            text = stringResource(label),
                                            selected = state.sortConfig.sortType == type,
                                            onClick = {
                                                dismiss()
                                                actions.onUpdateSortConfig(state.sortConfig.withType(type))
                                            },
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                        thickness = 1.5.dp,
                                    )
                                    GlassPopupItem(
                                        text = stringResource(Res.string.sort_reverse),
                                        selected = state.sortConfig.reversed,
                                        onClick = {
                                            dismiss()
                                            actions.onUpdateSortConfig(state.sortConfig.toggleReversed())
                                        },
                                    )
                                }
                                GlassMenuButton(
                                    icon = MiuixIcons.Symbol.MoreCircle.toImageVector(),
                                    contentDescription = stringResource(Res.string.more_options),
                                    backdrop = blurBackdrop,
                                ) { dismiss ->
                                    GlassPopupItem(
                                        text = stringResource(Res.string.show_system_apps),
                                        selected = state.showSystemApps,
                                        onClick = {
                                            dismiss()
                                            actions.onToggleShowSystemApps()
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
                if (state.packageListFailed) {
                    top.yukonga.miuix.kmp.basic.BasicComponent(
                        title = stringResource(Res.string.root_list_failed),
                        summary = stringResource(Res.string.root_retry_hint),
                        onClick = actions.onRefresh,
                    )
                }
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
        if (displayPackages.isEmpty() && !state.hasLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = bottomPadding,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                InfiniteProgressIndicator()
            }
        } else {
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
                    items(
                        items = displayPackages,
                        key = { it.packageName },
                    ) { pkg ->
                        val isTarget = state.targetPackages.contains(pkg.packageName)
                        val isConfigured = state.configuredPackages.contains(pkg.packageName)
                        AppItem(
                            packageInfo = pkg,
                            isTarget = isTarget,
                            isConfigured = isConfigured,
                            onClick = { actions.onNavigateToProfile(pkg.packageName) },
                        )
                    }
                    item { Spacer(Modifier.height(bottomPadding)) }
                }
            }
        }
    }
}

@Composable
fun AppsSearchOverlay(
    state: AppsState,
    actions: AppsActions,
    searchPanel: SearchPanelState,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    isActive: Boolean = true,
) {
    val dynamicTopPadding = rememberSearchBarTopPadding(scrollBehavior)
    val displayPackages = state.visiblePackages
    val imeBottomPadding = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    SearchPanelOverlay(
        state = searchPanel,
        label = stringResource(Res.string.search_apps),
        query = state.search.query,
        onQueryChange = actions.onQueryChanged,
        resultStatus = state.search.resultStatus,
        isActive = isActive,
        onCancel = { searchPanel.collapse() },
        defaultContent = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
            ) {
                item { Spacer(Modifier.height(6.dp)) }
                items(displayPackages, key = { it.packageName }) { pkg ->
                    val isTarget = state.targetPackages.contains(pkg.packageName)
                    val isConfigured = state.configuredPackages.contains(pkg.packageName)
                    AppItem(
                        packageInfo = pkg,
                        isTarget = isTarget,
                        isConfigured = isConfigured,
                        onClick = { actions.onNavigateToProfile(pkg.packageName) },
                    )
                }
                item { Spacer(Modifier.height(maxOf(bottomPadding, imeBottomPadding))) }
            }
        },
        resultContent = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
            ) {
                item { Spacer(Modifier.height(6.dp)) }
                items(state.searchResults, key = { it.packageName }) { pkg ->
                    val isTarget = state.targetPackages.contains(pkg.packageName)
                    val isConfigured = state.configuredPackages.contains(pkg.packageName)
                    AppItem(
                        packageInfo = pkg,
                        isTarget = isTarget,
                        isConfigured = isConfigured,
                        onClick = { actions.onNavigateToProfile(pkg.packageName) },
                    )
                }
                item { Spacer(Modifier.height(maxOf(bottomPadding, imeBottomPadding))) }
            }
        },
        onCloseCompleted = actions.onClearSearch,
        topPadding = dynamicTopPadding,
    )
}

@Composable
private fun AppItem(
    packageInfo: PackageInfo,
    isTarget: Boolean,
    isConfigured: Boolean,
    onClick: () -> Unit,
) {
    RecompositionTracker(label = "AppItem:${packageInfo.packageName}")
    val selectedBg = colorScheme.tertiaryContainer.copy(alpha = 0.6f)
    val selectedFg = colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
    val configuredBg = colorScheme.secondaryContainer.copy(alpha = 0.8f)
    val configuredFg = colorScheme.onSecondaryContainer

    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        onClick = onClick,
        showIndication = true,
        insideMargin = PaddingValues(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconImage(
                iconModel = packageInfo.iconModel,
                packageName = packageInfo.packageName,
                contentDescription = packageInfo.label,
                modifier = Modifier.padding(end = 10.dp),
                size = 48.dp,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = packageInfo.label,
                    modifier = Modifier.basicMarquee(),
                    fontWeight = FontWeight(550),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = packageInfo.packageName,
                    modifier = Modifier.basicMarquee(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight(550),
                    color = colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            if (isTarget || isConfigured) {
                Column(
                    modifier = Modifier.padding(start = 16.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isTarget) {
                        StatusTag(
                            label = stringResource(Res.string.targeted),
                            backgroundColor = selectedBg,
                            contentColor = selectedFg,
                        )
                    } else {
                        StatusTag(
                            label = stringResource(Res.string.configured),
                            backgroundColor = configuredBg,
                            contentColor = configuredFg,
                        )
                    }
                }
            }

            val layoutDirection = LocalLayoutDirection.current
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
