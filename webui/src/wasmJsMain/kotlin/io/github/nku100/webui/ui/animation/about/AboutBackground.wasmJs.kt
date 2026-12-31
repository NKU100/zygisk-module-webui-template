package io.github.nku100.webui.ui.animation.about

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.skiaPaint
import org.jetbrains.skia.IRect
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

@Composable
internal actual fun isAboutShaderSupported(): Boolean = isRuntimeShaderSupported()

@Composable
internal actual fun AboutBackgroundShaderCanvas(
    painter: AboutBackgroundPainter,
    animationTime: () -> Float,
    dark: Boolean,
    modifier: Modifier,
    onFailure: () -> Unit,
) {
    val shaderPaint = remember { Paint() }
    val paint = remember { org.jetbrains.skia.Paint() }
    DisposableEffect(paint) {
        onDispose {
            paint.close()
            shaderPaint.skiaPaint.close()
        }
    }
    Canvas(modifier) {
        if (size.isEmpty()) return@Canvas
        try {
            val target = aboutRenderSize(size.width.toInt(), size.height.toInt())
            val changed = painter.update(target, animationTime(), dark)
            if (changed) {
                val w = target.width
                val h = target.height
                painter.brush.applyTo(Size(w.toFloat(), h.toFloat()), shaderPaint, 1f)
                // Filters capture immutable shader uniforms. Paint retains the new chain until
                // the next animation frame, including when the list scrolls at a higher rate.
                val scale = Matrix33.makeScale(size.width / w, size.height / h)
                val shader = checkNotNull(shaderPaint.skiaPaint.shader)
                val source = ImageFilter.makeShader(shader, false, IRect.makeWH(w, h))
                try {
                    val filter = ImageFilter.makeMatrixTransform(scale, SamplingMode.LINEAR, source)
                    try {
                        paint.imageFilter = filter
                    } finally {
                        filter.close()
                    }
                } finally {
                    source.close()
                    shader.close()
                }
            }
            drawIntoCanvas { canvas ->
                canvas.skiaCanvas.drawRect(Rect.makeWH(size.width, size.height), paint)
            }
        } catch (_: Exception) {
            onFailure()
        }
    }
}
