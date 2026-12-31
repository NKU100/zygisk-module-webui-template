package io.github.nku100.webui.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun rememberDefaultBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    if (!enableBlur || !isRuntimeShaderSupported()) return null

    val surfaceColor = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop(backgroundColor = surfaceColor)
}

@Composable
fun rememberGlassTopAppBarBandBrush(backdrop: LayerBackdrop?): Brush {
    val surfaceColor = MiuixTheme.colorScheme.surface
    return remember(backdrop, surfaceColor) {
        if (backdrop != null) {
            GlassTopAppBarDefaults.bandBrush(surfaceColor)
        } else {
            SolidColor(surfaceColor)
        }
    }
}

internal fun Modifier.glassListScroll(backdrop: LayerBackdrop?, scrollBehavior: ScrollBehavior): Modifier =
    // Capture the overscroll translation as well as the list content during drag and rebound.
    this.then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
        .scrollEndHaptic()
        .overScrollVertical()
        .nestedScroll(scrollBehavior.nestedScrollConnection)

@Composable
fun Modifier.defaultBlurEffect(backdrop: LayerBackdrop): Modifier = textureBlur(
    backdrop = backdrop,
    shape = RectangleShape,
    blurRadius = 25f,
    colors = BlurColors(
        blendColors = listOf(
            BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(alpha = 0.87f)),
        ),
    ),
)
