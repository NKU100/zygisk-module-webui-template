package io.github.nku100.webui.ui.animation.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.material.RuntimeShader
import top.yukonga.miuix.kmp.material.asBrush
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.TimeSource

private const val BACKGROUND_FPS = 30L

internal fun shouldAnimateAboutBackground(visible: Boolean, alpha: Float): Boolean = visible && alpha > 0f

internal fun aboutFrameDeadlineNanos(frameIndex: Long): Long =
    frameIndex * 1_000_000_000L / BACKGROUND_FPS

internal fun aboutRenderSize(width: Int, height: Int) =
    IntSize(((width + 1) / 2).coerceAtLeast(1), ((height + 1) / 2).coerceAtLeast(1))

@Composable
internal expect fun isAboutShaderSupported(): Boolean

@Composable
internal expect fun AboutBackgroundShaderCanvas(
    painter: AboutBackgroundPainter,
    animationTime: () -> Float,
    dark: Boolean,
    modifier: Modifier,
    onFailure: () -> Unit,
)

@Composable
internal fun AboutBackground(
    painter: AboutBackgroundPainter,
    visible: Boolean,
    alpha: () -> Float,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val playing by remember(visible, alpha) { derivedStateOf { shouldAnimateAboutBackground(visible, alpha()) } }
    var animationTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val start = animationTime
        val clock = TimeSource.Monotonic.markNow()
        var frame = 1L
        while (isActive) {
            val remaining = aboutFrameDeadlineNanos(frame) - clock.elapsedNow().inWholeNanoseconds
            if (remaining > 0L) delay((remaining + 999_999L) / 1_000_000L)
            val elapsed = clock.elapsedNow().inWholeNanoseconds
            animationTime = start + elapsed / 1_000_000_000f
            // When a frame is late, skip missed slots rather than drawing them in a burst.
            frame = maxOf(frame + 1, elapsed * BACKGROUND_FPS / 1_000_000_000L + 1)
        }
    }
    // Alpha belongs to the scroll layer. A scroll update must not refresh the shader uniforms.
    AboutBackgroundShaderCanvas(
        painter = painter,
        animationTime = { animationTime },
        dark = dark,
        modifier = modifier.graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) },
        onFailure = onFailure,
    )
}

internal class AboutBackgroundPainter {
    private val shader = RuntimeShader(OS3_BG_FRAG).also {
        it.setFloatUniform("uTranslateY", 0f)
        it.setFloatUniform("uNoiseScale", 1.5f)
        it.setFloatUniform("uPointRadiusMulti", 1f)
        it.setFloatUniform("uAlphaMulti", 1f)
        it.setFloatUniform("uPoints", AboutColors.POINTS)
    }
    val brush get() = shader.asBrush()

    private val colors = FloatArray(16)
    private val animatedPoints = FloatArray(8)
    private var lastSize = IntSize.Zero
    private var lastTime = Float.NaN
    private var lastDark: Boolean? = null
    private var lastStage = Float.NaN

    fun update(size: IntSize, time: Float, dark: Boolean): Boolean {
        if (lastSize == size && lastTime == time && lastDark == dark) return false
        if (lastSize != size) {
            val width = size.width.toFloat()
            val height = size.height.toFloat()
            val span = if (width <= height) 0.5f else width / height
            shader.setFloatUniform("uResolution", width, height)
            shader.setFloatUniform("uBound", 0f, 0.75f - span / 2f, 1f, span)
            lastSize = size
        }
        val preset = if (dark) AboutColors.DARK else AboutColors.LIGHT
        if (lastDark != dark) {
            shader.setFloatUniform("uLightOffset", preset.lightOffset)
            shader.setFloatUniform("uSaturateOffset", preset.saturateOffset)
            lastDark = dark
            lastStage = Float.NaN
        }
        shader.setFloatUniform("uAnimTime", time)
        for (i in 0 until 4) {
            val x = AboutColors.POINTS[i * 3]
            val y = AboutColors.POINTS[i * 3 + 1]
            val movedX = x + sin(time + y) * preset.pointOffset
            animatedPoints[i * 2] = movedX
            animatedPoints[i * 2 + 1] = y + cos(time + movedX) * preset.pointOffset
        }
        shader.setFloatUniform("uPointsAnim", animatedPoints)
        val stage = preset.stage(time)
        if (stage != lastStage) {
            val base = stage.toInt()
            val fraction = stage - base
            val start = preset.colors(base)
            val end = preset.colors(base + 1)
            for (i in colors.indices) colors[i] = start[i] + (end[i] - start[i]) * fraction
            shader.setFloatUniform("uColors", colors)
            lastStage = stage
        }
        lastTime = time
        return true
    }
}
