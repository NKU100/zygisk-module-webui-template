package io.github.nku100.webui.ui.animation.about

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring

// Palette values follow the Miuix OS3 background example (Apache-2.0): https://github.com/compose-miuix-ui/miuix
internal object AboutColors {
    private val transition = TargetBasedAnimation(
        animationSpec = spring<Float>(dampingRatio = 0.9f, stiffness = 35f),
        typeConverter = Float.VectorConverter,
        initialValue = 0f,
        targetValue = 1f,
    )

    val POINTS = floatArrayOf(0.8f, 0.2f, 1f, 0.8f, 0.9f, 1f, 0.2f, 0.9f, 1f, 0.2f, 0.2f, 1f)

    data class Palette(
        val first: FloatArray,
        val second: FloatArray,
        val third: FloatArray,
        val period: Float,
        val lightOffset: Float,
        val saturateOffset: Float,
        val pointOffset: Float,
    ) {
        // Sample the color spring from the same clock as the flowing background.
        fun stage(time: Float): Float {
            val hold = (period * 500_000_000L).toLong()
            val cycle = hold + transition.durationNanos
            val nanos = (time * 1_000_000_000.0).toLong()
            val elapsed = (nanos % cycle - hold).coerceAtLeast(0L)
            return (nanos / cycle).toFloat() + transition.getValueFromNanos(elapsed)
        }

        fun colors(index: Int): FloatArray = when (index.mod(4)) {
            1 -> first
            3 -> third
            else -> second
        }
    }

    val LIGHT = Palette(
        first = floatArrayOf(1f, .9f, .94f, 1f, 1f, .84f, .89f, 1f, .97f, .73f, .82f, 1f, .64f, .65f, .98f, 1f),
        second = floatArrayOf(.58f, .74f, 1f, 1f, 1f, .9f, .93f, 1f, .74f, .76f, 1f, 1f, .97f, .77f, .84f, 1f),
        third = floatArrayOf(.98f, .86f, .9f, 1f, .6f, .73f, .98f, 1f, .92f, .93f, 1f, 1f, .56f, .69f, 1f, 1f),
        period = 5f, lightOffset = .1f, saturateOffset = .2f, pointOffset = .2f,
    )
    val DARK = Palette(
        first = floatArrayOf(.2f, .06f, .88f, .4f, .3f, .14f, .55f, .5f, 0f, .64f, .96f, .5f, .11f, .16f, .83f, .4f),
        second = floatArrayOf(.07f, .15f, .79f, .5f, .62f, .21f, .67f, .5f, .06f, .25f, .84f, .5f, 0f, .2f, .78f, .5f),
        third = floatArrayOf(.58f, .3f, .74f, .4f, .27f, .18f, .6f, .5f, .66f, .26f, .62f, .5f, .12f, .16f, .7f, .6f),
        period = 8f, lightOffset = 0f, saturateOffset = .17f, pointOffset = .4f,
    )
}
