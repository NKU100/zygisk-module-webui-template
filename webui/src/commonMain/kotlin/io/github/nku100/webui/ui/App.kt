package io.github.nku100.webui.ui

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.nku100.webui.app.AppViewModel
import io.github.nku100.webui.app.BackAction
import io.github.nku100.webui.app.BackSnapshot
import io.github.nku100.webui.app.canHandleBack
import io.github.nku100.webui.app.pendingBackDepth
import io.github.nku100.webui.app.resolveBack
import io.github.nku100.webui.platform.DeviceInfo
import io.github.nku100.webui.platform.HostVisibilityEffect
import io.github.nku100.webui.platform.readDeviceInfo
import io.github.nku100.webui.platform.PlatformBackDispatcher
import io.github.nku100.webui.platform.PlatformKind
import io.github.nku100.webui.platform.navigationBarBottomPadding
import io.github.nku100.webui.platform.platformKind
import io.github.nku100.webui.ui.component.GlassMenuHost
import io.github.nku100.webui.ui.component.LocalOverlayBackState
import io.github.nku100.webui.ui.component.OverlayBackState
import io.github.nku100.webui.ui.component.SearchPanelState
import io.github.nku100.webui.ui.document.DocumentPage
import io.github.nku100.webui.ui.navigation.LocalNavigator
import io.github.nku100.webui.ui.navigation.Route
import io.github.nku100.webui.ui.navigation.rememberNavigator
import io.github.nku100.webui.ui.screen.BottomTab
import io.github.nku100.webui.ui.screen.apps.AppProfileActions
import io.github.nku100.webui.ui.screen.apps.AppProfilePage
import io.github.nku100.webui.ui.screen.apps.AppProfileUiState
import io.github.nku100.webui.ui.screen.logs.LogsActions
import io.github.nku100.webui.ui.screen.logs.LogsRoute
import io.github.nku100.webui.ui.screen.settings.AboutPage
import io.github.nku100.webui.ui.screen.settings.ThemeSettingsActions
import io.github.nku100.webui.ui.screen.settings.ThemeSettingsPage
import io.github.nku100.webui.ui.screen.settings.ThemeSettingsUiState
import io.github.nku100.webui.ui.shell.AppShell
import io.github.nku100.webui.ui.shell.ShellBackState
import io.github.nku100.webui.ui.theme.AppTheme
import io.github.nku100.webui.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException

@Composable
fun App() {
    val viewModel = viewModel { AppViewModel() }
    App(viewModel)
}

@Composable
fun App(viewModel: AppViewModel) {
    val container = viewModel.container
    val moduleState by container.moduleController.state.collectAsState()
    val appsState by container.appsController.state.collectAsState()
    val logsState by container.logsController.state.collectAsState()

    var hostVisible by remember { mutableStateOf(true) }
    HostVisibilityEffect { visible ->
        if (visible && !hostVisible) container.moduleController.refreshRoot()
        hostVisible = visible
    }
    val deviceInfo by produceState(DeviceInfo(), viewModel) {
        withFrameNanos { }
        value = try {
            readDeviceInfo()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DeviceInfo()
        }
    }

    val navigator = rememberNavigator(Route.Main)
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { BottomTab.entries.size })
    val mainPagerState = io.github.nku100.webui.ui.screen.rememberMainPagerState(pagerState, scope)
    val shellBackState = remember { ShellBackState(mainPagerState.selectedPage) }
    val appsSearchPanel = remember { SearchPanelState() }
    val overlayBackState = remember { OverlayBackState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val logsActions = remember(container.logsController) {
        LogsActions(
            onRefresh = container.logsController::refresh,
            onClear = container.logsController::clear,
            onSelectPage = container.logsController::selectPage,
            onQueryChanged = container.logsController::onQueryChanged,
            onSelectLevel = container.logsController::selectLevel,
            onClearSearch = container.logsController::clearSearch,
        )
    }

    LaunchedEffect(pagerState.currentPage) {
        mainPagerState.syncPage()
    }

    fun performBack() {
        val snapshot = BackSnapshot(
            routeDepth = navigator.backStackSize(),
            selectedTab = shellBackState.selectedTab,
            searchOpen = shellBackState.searchOpen,
            overlayDepth = overlayBackState.depth,
        )
        when (resolveBack(snapshot)) {
            BackAction.HideIme -> keyboardController?.hide()
            BackAction.PopRoute -> navigator.pop()
            BackAction.CollapseSearch -> shellBackState.collapseActiveSearch()
            BackAction.GoHome -> shellBackState.goHome()
            BackAction.Exit -> Unit
        }
    }

    val backSnapshot = BackSnapshot(
        routeDepth = navigator.backStackSize(),
        selectedTab = shellBackState.selectedTab,
        searchOpen = shellBackState.searchOpen,
        overlayDepth = overlayBackState.depth,
    )
    val dispatcherEnabled = when (platformKind) {
        PlatformKind.ANDROID ->
            backSnapshot.routeDepth == 1 &&
                (backSnapshot.searchOpen || backSnapshot.selectedTab != BottomTab.HOME.ordinal)
        PlatformKind.KERNELSU_WEBVIEW -> canHandleBack(backSnapshot)
    }
    val backDepth = pendingBackDepth(backSnapshot)
    PlatformBackDispatcher(
        enabled = dispatcherEnabled,
        backDepth = backDepth,
        onBack = { performBack() },
    )

    val config = moduleState.config
    AppTheme(
        themeMode = moduleState.themeMode,
        enableMonet = config.enableMonet,
        pageScale = config.pageScale,
    ) {
        CompositionLocalProvider(
            LocalNavigator provides navigator,
            LocalOverlayBackState provides overlayBackState,
        ) {
            NavDisplay(
                backStack = navigator.backStack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                ),
                onBack = { performBack() },
                transitionSpec = {
                    slideInHorizontally(initialOffsetX = { it }) togetherWith
                        slideOutHorizontally(targetOffsetX = { -it })
                },
                popTransitionSpec = {
                    slideInHorizontally(initialOffsetX = { -it }) togetherWith
                        slideOutHorizontally(targetOffsetX = { it })
                },
                predictivePopTransitionSpec = { _ ->
                    slideInHorizontally(initialOffsetX = { -it }) togetherWith
                        slideOutHorizontally(targetOffsetX = { it })
                },
                entryProvider = entryProvider {
                    entry<Route.Main> {
                        GlassMenuHost {
                            AppShell(
                                moduleState = moduleState,
                                deviceInfo = deviceInfo,
                                appsState = appsState,
                                moduleController = container.moduleController,
                                appsController = container.appsController,
                                pagerState = pagerState,
                                mainPagerState = mainPagerState,
                                appsSearchPanel = appsSearchPanel,
                                shellBackState = shellBackState,
                            )
                        }
                    }
                    entry<Route.Logs> {
                        GlassMenuHost {
                            LogsRoute(
                                state = logsState,
                                actions = logsActions,
                                onBack = { navigator.pop() },
                                enableBlur = config.enableBlur,
                            )
                        }
                    }
                    entry<Route.About> {
                        AboutPage(
                            bottomPadding = navigationBarBottomPadding(),
                            onBack = { navigator.pop() },
                            metadata = moduleState.moduleMetadata,
                            visible = hostVisible && navigator.current() == Route.About,
                            onOpenNotices = { navigator.push(Route.Document("THIRD_PARTY_NOTICES.md")) },
                            enableBlur = config.enableBlur,
                        )
                    }
                    entry<Route.Document> { key ->
                        DocumentPage(
                            path = key.path,
                            bottomPadding = navigationBarBottomPadding(),
                            onOpenDocument = { path ->
                                if (navigator.current() == key && path != key.path) {
                                    navigator.push(Route.Document(path))
                                }
                            },
                            onBack = { navigator.pop() },
                            enableBlur = config.enableBlur,
                        )
                    }
                    entry<Route.ThemeSettings> {
                        ThemeSettingsPage(
                            uiState = ThemeSettingsUiState.fromConfig(config),
                            actions = ThemeSettingsActions(
                                onBack = { navigator.pop() },
                                onThemeModeChange = container.moduleController::setThemeMode,
                                onEnableMonetChange = container.moduleController::setEnableMonet,
                                onEnableBlurChange = container.moduleController::setEnableBlur,
                                onEnableFloatingBottomBarChange =
                                    container.moduleController::setEnableFloatingBottomBar,
                                onEnableFloatingBottomBarBlurChange =
                                    container.moduleController::setEnableFloatingBottomBarBlur,
                                onNavigationBadgeChange =
                                    container.moduleController::setNavigationBadgeEnabled,
                                onPageScaleChange = container.moduleController::setPageScale,
                            ),
                            bottomPadding = navigationBarBottomPadding(),
                            enableBlur = config.enableBlur,
                        )
                    }
                    entry<Route.AppProfile> { key ->
                        val packageInfo = appsState.packages
                            .firstOrNull { it.packageName == key.packageName }
                            ?: return@entry
                        GlassMenuHost {
                            AppProfilePage(
                                state = AppProfileUiState(
                                    packageInfo = packageInfo,
                                    settings = container.moduleController.packageSettings(key.packageName),
                                    isTargeted = moduleState.config.targetPackages.contains(key.packageName),
                                ),
                                actions = AppProfileActions(
                                    onBack = { navigator.pop() },
                                    onChangeSettings = { edit ->
                                        container.moduleController.changePackageSettings(key.packageName, edit)
                                    },
                                    onSaveText = { before, settings ->
                                        container.moduleController.savePackageSettings(
                                            key.packageName,
                                            before,
                                            settings,
                                            inlineConflict = true,
                                        )
                                    },
                                    onToggleTarget = { enabled ->
                                        container.moduleController.toggleTargetPackage(
                                            key.packageName,
                                            enabled,
                                        )
                                    },
                                    onLaunchApp = { container.packageActions.launch(key.packageName) },
                                    onForceStopApp = {
                                        container.packageActions.forceStop(key.packageName)
                                    },
                                    onRestartApp = { container.packageActions.restart(key.packageName) },
                                ),
                                bottomPadding = navigationBarBottomPadding(),
                                enableBlur = config.enableBlur,
                            )
                        }
                    }
                },
            )
        }
    }
}
