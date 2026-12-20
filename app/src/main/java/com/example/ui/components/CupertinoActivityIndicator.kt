package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidGlassColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Apple iOS Cupertino Activity Indicator.
 * Draws 12 radial rounded-cap gray ticks with a smooth clockwise fade wave,
 * replacing all default Android/Material ProgressBar & CircularProgressIndicator spinners.
 */
@Composable
fun CupertinoActivityIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    color: Color? = null,
    tickCount: Int = 12,
    cycleDurationMillis: Int = 840
) {
    val isDark = LocalLiquidGlassColors.current.isDark
    val resolvedColor = color ?: if (isDark) Color(0xFFAEAEB2) else Color(0xFF8E8E93)

    val transition = rememberInfiniteTransition(label = "cupertino_activity_indicator")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = tickCount.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleDurationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cupertino_tick_phase"
    )

    Canvas(
        modifier = Modifier
            .size(size)
            .then(modifier)
            .testTag("cupertino_loading_indicator")
            .semantics { contentDescription = "Yüklənir" }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = this.size.minDimension / 2f
        val innerRadius = radius * 0.51f
        val outerRadius = radius * 0.88f
        val strokeWidth = (radius * 0.185f).coerceAtLeast(1.5f)
        val activeTick = phase.toInt() % tickCount

        for (i in 0 until tickCount) {
            // Start at 12 o'clock (-90 deg) and step clockwise.
            val angleRad = ((i * (360.0 / tickCount)) - 90.0) * (PI / 180.0)
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()

            // Active head moves clockwise; trailing ticks counter-clockwise fade smoothly from dark gray to light gray.
            val distanceBehind = (activeTick - i + tickCount) % tickCount
            val fraction = 1f - (distanceBehind.toFloat() / tickCount.toFloat())
            val alpha = 0.20f + 0.80f * (fraction * fraction)

            drawLine(
                color = resolvedColor.copy(alpha = alpha.coerceIn(0.20f, 1f)),
                start = Offset(center.x + innerRadius * cosA, center.y + innerRadius * sinA),
                end = Offset(center.x + outerRadius * cosA, center.y + outerRadius * sinA),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
