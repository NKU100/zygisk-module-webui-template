package io.github.nku100.webui.ui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.app.AppsController
import io.github.nku100.webui.app.AppsState
import io.github.nku100.webui.app.LogsController
import io.github.nku100.webui.app.LogsState
import io.github.nku100.webui.app.ModuleController
import io.github.nku100.webui.app.ModuleState
import io.github.nku100.webui.platform.awaitNextFrame
import io.github.nku100.webui.platform.isAndroidPlatform
import io.github.nku100.webui.platform.navigationBarBottomPadding
import io.github.nku100.webui.ui.component.FloatingBottomBar
import io.github.nku100.webui.ui.component.FloatingBottomBarItem
import io.github.nku100.webui.ui.component.SearchPanelState
import io.github.nku100.webui.ui.component.hidesBottomBar
import io.github.nku100.webui.ui.navigation.LocalNavigator
import io.github.nku100.webui.ui.navigation.Route
import io.github.nku100.webui.ui.screen.BottomTab
import io.github.nku100.webui.ui.screen.MainPagerState
import io.github.nku100.webui.ui.screen.apps.AppsActions
import io.github.nku100.webui.ui.screen.apps.AppsPage
import io.github.nku100.webui.ui.screen.apps.AppsSearchOverlay
import io.github.nku100.webui.ui.screen.home.HomeActions
import io.github.nku100.webui.ui.screen.home.HomePage
import io.github.nku100.webui.ui.screen.home.HomeUiState
import io.github.nku100.webui.ui.screen.logs.LogsActions
import io.github.nku100.webui.ui.screen.logs.LogsPage
import io.github.nku100.webui.ui.screen.logs.LogsSearchOverlay
import io.github.nku100.webui.ui.screen.settings.SettingsActions
import io.github.nku100.webui.ui.screen.settings.SettingsPage
import io.github.nku100.webui.ui.screen.settings.SettingsUiState
import io.github.nku100.webui.ui.util.RecompositionTracker
import io.github.nku100.webui.ui.util.defaultBlurEffect
import io.github.nku100.webui.ui.util.rememberContentReady
import io.github.nku100.webui.ui.util.rememberDefaultBlurBackdrop
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AppShell(
    moduleState: ModuleState,
    appsState: AppsState,
    logsState: LogsState,
    moduleController: ModuleController,
    appsController: AppsController,
    logsController: LogsController,
    pagerState: PagerState,
    mainPagerState: MainPagerState,
    appsSearchPanel: SearchPanelState,
    logsSearchPanel: SearchPanelState,
    shellBackState: ShellBackState,
) {
    val config = moduleState.config
    val targetPackagesSet = remember(config.targetPackages) { config.targetPackages.toSet() }
    val targetAppCount = targetPackagesSet.size
    val enableFloatingBottomBar = config.enableFloatingBottomBar
    val enableFloatingBottomBarBlur = config.enableFloatingBottomBarBlur && enableFloatingBottomBar
    val navigator = LocalNavigator.current

    val appsScrollBehavior = MiuixScrollBehavior()
    val logsScrollBehavior = MiuixScrollBehavior()

    val appsActions = remember(appsController, navigator) {
        AppsActions(
            onRefresh = appsController::refresh,
            onToggleShowSystemApps = appsController::toggleShowSystemApps,
            onQueryChanged = appsController::onQueryChanged,
            onClearSearch = appsController::clearSearch,
            onNavigateToProfile = { packageName ->
                navigator.push(Route.AppProfile(packageName))
            },
        )
    }
    val logsActions = remember(logsController) {
        LogsActions(
            onRefresh = logsController::refresh,
            onClear = logsController::clear,
            onQueryChanged = logsController::onQueryChanged,
            onSelectLevel = logsController::selectLevel,
            onClearSearch = logsController::clearSearch,
        )
    }

    val selectedPage = mainPagerState.selectedPage
    val appsSearchPhase = appsSearchPanel.phase
    val logsSearchPhase = logsSearchPanel.phase
    val activeSearchPhase = when (selectedPage) {
        BottomTab.APPS.ordinal -> appsSearchPhase
        BottomTab.LOGS.ordinal -> logsSearchPhase
        else -> null
    }
    val hideBottomBar = activeSearchPhase?.hidesBottomBar() == true

    SideEffect {
        shellBackState.update(
            selectedTab = selectedPage,
            appsSearchPhase = appsSearchPhase,
            logsSearchPhase = logsSearchPhase,
            onCollapseSearch = {
                when (selectedPage) {
                    BottomTab.APPS.ordinal -> appsSearchPanel.collapse()
                    BottomTab.LOGS.ordinal -> logsSearchPanel.collapse()
                }
            },
            onGoHome = { mainPagerState.animateToPage(BottomTab.HOME.ordinal) },
        )
    }

    val surfaceColor = MiuixTheme.colorScheme.surface
    val blurBackdrop = rememberDefaultBlurBackdrop(config.enableBlur)
    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    val items = BottomTab.entries.map { tab ->
        NavigationItem(label = stringResource(tab.labelRes), icon = tab.icon)
    }

    val bottomBar = @Composable {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (hideBottomBar) 0f else 1f)
        ) {
            if (enableFloatingBottomBar) {
                FloatingBottomBar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable(interactionSource = null, indication = null, onClick = {})
                        .padding(bottom = 12.dp + navigationBarBottomPadding()),
                    selectedIndex = selectedPage,
                    onSelected = mainPagerState::animateToPage,
                    backdrop = backdrop,
                    tabsCount = items.size,
                    isBlurEnabled = enableFloatingBottomBarBlur,
                ) { activateTab ->
                    items.forEachIndexed { index, item ->
                        val badge = targetAppCountBadge(
                            count = targetAppCount.takeIf {
                                config.enableNavigationBadge && index == BottomTab.APPS.ordinal
                            } ?: 0,
                            floating = true,
                        )
                        FloatingBottomBarItem(
                            selected = selectedPage == index,
                            onClick = { activateTab(index) },
                            modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                        ) {
                            val icon: @Composable () -> Unit = {
                                Icon(imageVector = item.icon, contentDescription = item.label)
                            }
                            if (badge != null) {
                                BadgedBox(badge = { badge() }) { icon() }
                            } else {
                                icon()
                            }
                            Text(
                                text = item.label,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible,
                            )
                        }
                    }
                }
            } else {
                val navBarPadding = if (!isAndroidPlatform) navigationBarBottomPadding() else 0.dp
                NavigationBar(
                    modifier = (blurBackdrop?.let { Modifier.defaultBlurEffect(it) } ?: Modifier)
                        .padding(bottom = navBarPadding),
                    color = if (config.enableBlur) Color.Transparent else MiuixTheme.colorScheme.surface,
                    content = {
                        items.forEachIndexed { index, item ->
                            val badge = targetAppCountBadge(
                                count = targetAppCount.takeIf {
                                    config.enableNavigationBadge && index == BottomTab.APPS.ordinal
                                } ?: 0,
                                floating = false,
                            )
                            NavigationBarItem(
                                modifier = Modifier.weight(1f),
                                icon = item.icon,
                                label = item.label,
                                selected = selectedPage == index,
                                onClick = { mainPagerState.animateToPage(index) },
                                badge = badge,
                            )
                        }
                    },
                )
            }
        }
    }

    val contentReady = rememberContentReady()
    val warmUpCount = remember { mutableIntStateOf(0) }
    LaunchedEffect(contentReady) {
        if (contentReady && warmUpCount.intValue < 3) {
            while (warmUpCount.intValue < 3) {
                awaitNextFrame()
                warmUpCount.intValue++
            }
        }
    }
    val beyondViewportPages = if (!contentReady) {
        0
    } else {
        minOf(warmUpCount.intValue, 3)
    }

    var overlayBottomPadding by remember { mutableStateOf(0.dp) }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = bottomBar,
        ) { innerPadding ->
            val bottomPadding = innerPadding.calculateBottomPadding()
            SideEffect {
                if (overlayBottomPadding != bottomPadding) {
                    overlayBottomPadding = bottomPadding
                }
            }
            HorizontalPager(
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                    .then(if (enableFloatingBottomBarBlur) Modifier.layerBackdrop(backdrop) else Modifier),
                state = pagerState,
                beyondViewportPageCount = beyondViewportPages,
                userScrollEnabled = true,
            ) { page ->
                val isCurrentPage = page == pagerState.settledPage
                if (isCurrentPage || beyondViewportPages > 0) {
                    val tab = BottomTab.entries[page]
                    val isActive = page == selectedPage
                    RecompositionTracker(label = "AppShell:${tab.name}")
                    when (tab) {
                        BottomTab.HOME -> {
                            HomePage(
                                state = HomeUiState(
                                    rootEnvironment = moduleState.rootEnvironment,
                                    moduleEnabled = config.enabled,
                                    targetPackageCount = targetAppCount,
                                    moduleName = moduleState.moduleMetadata.name,
                                    moduleVersion = moduleState.moduleMetadata.version,
                                ),
                                actions = HomeActions(
                                    onRefreshRoot = moduleController::refreshRoot,
                                    onStatusClick = {
                                        mainPagerState.animateToPage(BottomTab.SETTINGS.ordinal)
                                    },
                                    onTargetAppsClick = {
                                        mainPagerState.animateToPage(BottomTab.APPS.ordinal)
                                    },
                                ),
                                bottomPadding = bottomPadding,
                                enableBlur = config.enableBlur,
                            )
                        }
                        BottomTab.APPS -> {
                            AppsPage(
                                state = appsState,
                                actions = appsActions,
                                searchPanel = appsSearchPanel,
                                bottomPadding = bottomPadding,
                                scrollBehavior = appsScrollBehavior,
                                enableBlur = config.enableBlur,
                                isActive = isActive,
                            )
                        }
                        BottomTab.LOGS -> {
                            LogsPage(
                                state = logsState,
                                actions = logsActions,
                                searchPanel = logsSearchPanel,
                                bottomPadding = bottomPadding,
                                scrollBehavior = logsScrollBehavior,
                                enableBlur = config.enableBlur,
                                isActive = isActive,
                            )
                        }
                        BottomTab.SETTINGS -> {
                            SettingsPage(
                                uiState = SettingsUiState.fromConfig(
                                    config = config,
                                    updateChannel = moduleState.updateChannel,
                                    updateChannelVisible = moduleState.updateChannelVisible,
                                ),
                                actions = SettingsActions(
                                    onEnabledChange = moduleController::setEnabled,
                                    onUpdateChannelChange = moduleController::setUpdateChannel,
                                    onOpenThemeSettings = { navigator.push(Route.ThemeSettings) },
                                    onOpenAbout = { navigator.push(Route.About) },
                                ),
                                bottomPadding = bottomPadding,
                                enableBlur = config.enableBlur,
                            )
                        }
                    }
                }
            }
        }

        AppsSearchOverlay(
            state = appsState,
            actions = appsActions,
            searchPanel = appsSearchPanel,
            bottomPadding = overlayBottomPadding,
            scrollBehavior = appsScrollBehavior,
            isActive = selectedPage == BottomTab.APPS.ordinal,
        )
        LogsSearchOverlay(
            state = logsState,
            actions = logsActions,
            searchPanel = logsSearchPanel,
            bottomPadding = overlayBottomPadding,
            scrollBehavior = logsScrollBehavior,
            isActive = selectedPage == BottomTab.LOGS.ordinal,
        )
    }
}

@Composable
private fun targetAppCountBadge(count: Int, floating: Boolean): (@Composable () -> Unit)? {
    if (count <= 0) return null
    val colors = MiuixTheme.colorScheme
    val background = if (floating) colors.primaryContainer else colors.primary
    val content = if (floating) colors.onPrimaryContainer else colors.onPrimary
    val label = if (count > 99) "99+" else count.toString()
    return {
        Badge(containerColor = background, contentColor = content) {
            Text(text = label, fontSize = 9.sp, lineHeight = 11.sp)
        }
    }
}
