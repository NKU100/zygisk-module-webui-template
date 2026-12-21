package io.github.nku100.webui.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import io.github.nku100.webui.ui.navigation.LocalNavigator
import io.github.nku100.webui.ui.navigation.Route
import io.github.nku100.webui.ui.screen.apps.AppsActions
import io.github.nku100.webui.ui.screen.apps.AppsPage
import io.github.nku100.webui.ui.screen.apps.AppsUiState
import io.github.nku100.webui.ui.screen.home.HomeActions
import io.github.nku100.webui.ui.screen.home.HomePage
import io.github.nku100.webui.ui.screen.home.HomeUiState
import io.github.nku100.webui.ui.screen.logs.LogsActions
import io.github.nku100.webui.ui.screen.logs.LogsPage
import io.github.nku100.webui.ui.screen.logs.LogsUiState
import io.github.nku100.webui.ui.screen.settings.SettingsActions
import io.github.nku100.webui.ui.screen.settings.SettingsPage
import io.github.nku100.webui.ui.screen.settings.SettingsUiState
import io.github.nku100.webui.ui.util.RecompositionTracker
import top.yukonga.miuix.kmp.basic.ScrollBehavior

@Composable
fun PlaceholderPage(
    tab: BottomTab,
    uiState: MainUiState,
    appsState: AppsUiState,
    appsActions: AppsActions,
    appsScrollBehavior: ScrollBehavior,
    logsState: LogsUiState,
    logsActions: LogsActions,
    logsScrollBehavior: ScrollBehavior,
    bottomPadding: Dp,
    onNavigateToTab: (Int) -> Unit,
    viewModel: MainViewModel,
    isActive: Boolean = true,
) {
    RecompositionTracker(label = "PlaceholderPage:${tab.name}")
    val config = uiState.config

    when (tab) {
        BottomTab.SETTINGS -> {
            val navigator = LocalNavigator.current
            SettingsPage(
                uiState = SettingsUiState.fromConfig(config, uiState.updateChannel, uiState.updateChannelVisible),
                actions = SettingsActions(
                    onEnabledChange = { viewModel.setEnabled(it) },
                    onUpdateChannelChange = { viewModel.setUpdateChannel(it) },
                    onOpenThemeSettings = { navigator.push(Route.ThemeSettings) },
                    onOpenAbout = { navigator.push(Route.About) },
                ),
                bottomPadding = bottomPadding,
                enableBlur = config.enableBlur,
            )
        }
        BottomTab.HOME -> {
            HomePage(
                state = HomeUiState(
                    rootEnvironment = uiState.rootEnvironment,
                    moduleEnabled = config.enabled,
                    targetPackageCount = config.targetPackages.distinct().size,
                    moduleName = uiState.moduleName,
                    moduleVersion = uiState.moduleVersion,
                ),
                actions = HomeActions(
                    onStatusClick = { onNavigateToTab(BottomTab.SETTINGS.ordinal) },
                    onTargetAppsClick = { onNavigateToTab(BottomTab.APPS.ordinal) },
                    onRefreshRoot = { viewModel.refresh() },
                ),
                bottomPadding = bottomPadding,
                enableBlur = config.enableBlur,
            )
        }
        BottomTab.APPS -> {
            AppsPage(
                state = appsState,
                actions = appsActions,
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
                bottomPadding = bottomPadding,
                scrollBehavior = logsScrollBehavior,
                enableBlur = config.enableBlur,
                isActive = isActive,
            )
        }
    }
}
