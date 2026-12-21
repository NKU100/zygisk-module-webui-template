package io.github.nku100.webui.ui.screen

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.tab_apps
import io.github.nku100.webui.generated.resources.tab_home
import io.github.nku100.webui.generated.resources.tab_logs
import io.github.nku100.webui.generated.resources.tab_settings
import org.jetbrains.compose.resources.StringResource
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Log1
import top.yukonga.miuix.kmp.icon.symbol.OuterScreenApps
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

enum class BottomTab(val labelRes: StringResource, val icon: ImageVector) {
    HOME(Res.string.tab_home, MiuixIcons.Symbol.HomeScreen.toImageVector()),
    APPS(
        Res.string.tab_apps,
        MiuixIcons.Symbol.OuterScreenApps.toImageVector(weight = SymbolWeights.Max),
    ),
    LOGS(Res.string.tab_logs, MiuixIcons.Symbol.Log1.toImageVector()),
    SETTINGS(Res.string.tab_settings, MiuixIcons.Symbol.AppSettings.toImageVector()),
}
