package io.github.nku100.webui.ui.shell

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.app.AppsController
import io.github.nku100.webui.app.AppsState
import io.github.nku100.webui.app.ModuleController
import io.github.nku100.webui.app.ModuleState
import io.github.nku100.webui.platform.DeviceInfo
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
import io.github.nku100.webui.ui.screen.home.HomePage
import io.github.nku100.webui.ui.screen.settings.SettingsActions
import io.github.nku100.webui.ui.screen.settings.SettingsPage
import io.github.nku100.webui.ui.screen.settings.SettingsUiState
import io.github.nku100.webui.ui.util.RecompositionTracker
import io.github.nku100.webui.ui.util.rememberContentReady
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AppShell(
    moduleState: ModuleState,
    deviceInfo: DeviceInfo,
    appsState: AppsState,
    moduleController: ModuleController,
    appsController: AppsController,
    pagerState: PagerState,
    mainPagerState: MainPagerState,
    appsSearchPanel: SearchPanelState,
    shellBackState: ShellBackState,
) {
    val config = moduleState.config
    val targetAppCount = remember(moduleState.configReady, appsState.packages, appsState.targetPackages) {
        if (moduleState.configReady) appsState.installedTargetCount else null
    }
    fun badgeCount(index: Int): Int? {
        if (!config.enableNavigationBadge) return null
        return when (BottomTab.entries[index]) {
            BottomTab.APPS -> targetAppCount
            else -> null
        }
    }

    val iosStyle = config.enableFloatingBottomBar
    val useBarBackdrop = isRuntimeShaderSupported() && (iosStyle || config.enableBlur)
    val navigator = LocalNavigator.current

    val appsScrollBehavior = MiuixScrollBehavior()

    val appsActions = remember(appsController, navigator) {
        AppsActions(
            onRefresh = appsController::refresh,
            onToggleShowSystemApps = appsController::toggleShowSystemApps,
            onQueryChanged = appsController::onQueryChanged,
            onClearSearch = appsController::clearSearch,
            onUpdateSortConfig = appsController::updateSortConfig,
            onNavigateToProfile = { packageName ->
                navigator.push(Route.AppProfile(packageName))
            },
            onOpenLogs = { navigator.push(Route.Logs) },
        )
    }

    val selectedPage = mainPagerState.selectedPage
    val appsSearchPhase = appsSearchPanel.phase
    val hideBottomBar = selectedPage == BottomTab.APPS.ordinal && appsSearchPhase.hidesBottomBar()

    SideEffect {
        shellBackState.update(
            selectedTab = selectedPage,
            appsSearchPhase = appsSearchPhase,
            onCollapseSearch = appsSearchPanel::collapse,
            onGoHome = { mainPagerState.animateToPage(BottomTab.HOME.ordinal) },
        )
    }

    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)

    val items = BottomTab.entries.map { tab ->
        NavigationItem(label = stringResource(tab.labelRes), icon = tab.icon)
    }

    val bottomBar = @Composable {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (hideBottomBar) 0f else 1f)
        ) {
            val barModifier = Modifier
                .align(Alignment.BottomCenter)
                .pointerInput(Unit) { detectTapGestures { } }
            if (iosStyle) {
                val inset = navigationBarBottomPadding()
                FloatingBottomBar(
                    modifier = barModifier.padding(
                        start = 28.dp,
                        end = 28.dp,
                        bottom = if (inset == 0.dp) 28.dp else 8.dp + inset,
                    ),
                    selectedIndex = selectedPage,
                    onSelected = mainPagerState::animateToPage,
                    backdrop = backdrop,
                    tabsCount = items.size,
                    isBlurEnabled = useBarBackdrop,
                ) { activateTab ->
                    items.forEachIndexed { index, item ->
                        val badge = navigationBadge(
                            count = badgeCount(index),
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
                // WebView only exposes its safe area through the host's CSS insets.
                val webInset = if (isAndroidPlatform) 0.dp else maxOf(24.dp, navigationBarBottomPadding())
                GlassNavigationBar(
                    items = items.mapIndexed { index, item ->
                        val badge = navigationBadge(count = badgeCount(index), floating = false)
                        remember(item, badge) {
                            GlassNavigationItem(icon = item.icon, label = item.label, badge = badge)
                        }
                    },
                    selectedIndex = selectedPage,
                    onSelect = mainPagerState::animateToPage,
                    backdrop = backdrop.takeIf { useBarBackdrop },
                    defaultWindowInsetsPadding = isAndroidPlatform,
                    modifier = barModifier
                        .padding(start = 24.dp, end = 24.dp, bottom = webInset)
                        .widthIn(max = 400.dp),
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
                    .then(if (useBarBackdrop) Modifier.layerBackdrop(backdrop) else Modifier),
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
                                moduleState = moduleState,
                                deviceInfo = deviceInfo,
                                onRefresh = moduleController::refreshRoot,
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
                        BottomTab.SETTINGS -> {
                            SettingsPage(
                                uiState = SettingsUiState(
                                    status = moduleState.status,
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
    }
}

@Composable
private fun navigationBadge(count: Int?, floating: Boolean): (@Composable () -> Unit)? {
    val label = navigationBadgeLabel(count) ?: return null
    val colors = MiuixTheme.colorScheme
    val background = if (floating) colors.primaryContainer else colors.primary
    val content = if (floating) colors.onPrimaryContainer else colors.onPrimary
    return {
        Badge(containerColor = background, contentColor = content) {
            Text(text = label, fontSize = 9.sp, lineHeight = 11.sp)
        }
    }
}

internal fun navigationBadgeLabel(count: Int?): String? = when {
    count == null || count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}
