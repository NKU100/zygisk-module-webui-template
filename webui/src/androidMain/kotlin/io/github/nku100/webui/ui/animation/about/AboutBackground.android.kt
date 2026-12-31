package io.github.nku100.webui.ui.animation.about

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

@Composable
internal actual fun isAboutShaderSupported(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && isRuntimeShaderSupported()

@Composable
internal actual fun AboutBackgroundShaderCanvas(
    painter: AboutBackgroundPainter,
    animationTime: () -> Float,
    dark: Boolean,
    modifier: Modifier,
    onFailure: () -> Unit,
) {
    val layer = rememberGraphicsLayer()
    Canvas(modifier) {
        if (size.isEmpty()) return@Canvas
        try {
            val target = aboutRenderSize(size.width.toInt(), size.height.toInt())
            if (painter.update(target, animationTime(), dark) || layer.size != target) {
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.pivotOffset = Offset.Zero
                layer.record(target) { drawRect(painter.brush) }
            }
            layer.scaleX = size.width / target.width
            layer.scaleY = size.height / target.height
            drawLayer(layer)
        } catch (_: Exception) {
            onFailure()
        }
    }
}
