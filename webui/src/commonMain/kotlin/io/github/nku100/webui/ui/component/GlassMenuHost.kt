package io.github.nku100.webui.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LocalGlassMenuHost = staticCompositionLocalOf<GlassMenuHostState?> { null }

@Composable
internal fun isGlassMenuOpen(): Boolean = LocalGlassMenuHost.current?.hasOpenMenu == true

private class GlassMenuHostState {
    val entries = mutableStateListOf<GlassMenuEntry>()
    private var latest by mutableStateOf<GlassMenuState?>(null)

    val hasOpenMenu: Boolean
        get() = latest?.isOpen == true

    fun open(menu: GlassMenuState) {
        if (latest === menu) return
        latest?.dismiss()
        latest = menu
    }

    fun remove(entry: GlassMenuEntry) {
        entries.remove(entry)
        if (latest === entry.menu) latest = null
    }
}

private class GlassMenuState(private val host: GlassMenuHostState?) {
    var isOpen by mutableStateOf(false)
        private set

    fun open() {
        host?.open(this)
        isOpen = true
    }

    fun dismiss() {
        isOpen = false
    }
}

private class GlassMenuEntry(
    val menu: GlassMenuState,
    val content: @Composable BoxScope.() -> Unit,
)

@Composable
fun GlassMenuHost(content: @Composable () -> Unit) {
    val host = remember { GlassMenuHostState() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalGlassMenuHost provides host, content = content)
        host.entries.forEach { entry ->
            key(entry) {
                Box(
                    modifier = Modifier
                        .zIndex(if (entry.menu.isOpen) 1f else 0f)
                        .focusProperties {
                            if (!entry.menu.isOpen) canFocus = false
                        },
                    content = entry.content,
                )
            }
        }
    }
}

@Composable
private fun GlassMenuLayer(
    menu: GlassMenuState,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = LocalGlassMenuHost.current
    if (host == null) {
        Box(content = content)
        return
    }
    val currentContent by rememberUpdatedState(content)
    val entry = remember(menu) { GlassMenuEntry(menu) { currentContent() } }
    DisposableEffect(host, entry) {
        host.entries.add(entry)
        onDispose { host.remove(entry) }
    }
}

@Composable
fun GlassMenuButton(
    icon: ImageVector,
    contentDescription: String,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val anchor = rememberGlassPopupAnchor()
    val host = LocalGlassMenuHost.current
    val menu = remember(host) { GlassMenuState(host) }
    val dismiss = remember(menu) { menu::dismiss }
    TrackOverlayBackDepth(menu.isOpen)

    GlassMenuLayer(menu) {
        GlassTransformPopup(
            show = menu.isOpen,
            onDismissRequest = dismiss,
            anchor = anchor,
            backdrop = backdrop,
            anchorContent = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = tint,
                )
            },
        ) {
            content(dismiss)
        }
    }

    GlassIconButton(
        onClick = { if (menu.isOpen) menu.dismiss() else menu.open() },
        modifier = modifier.glassPopupAnchor(
            anchor = anchor,
            cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
            floating = true,
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(28.dp)
                .glassPopupAnchorContent(anchor),
            tint = tint,
        )
    }
}
