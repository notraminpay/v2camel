package com.v2camel.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.v2camel.android.data.model.ConnectionState
import com.v2camel.android.ui.theme.FluentTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin Jetpack Compose vector mascot for V2Camel.
 * - DISCONNECTED: Sitting Camel (calm resting silhouette with gentle breath)
 * - CONNECTING / DISCONNECTING: Standing Camel (alert upright posture with Fluent pulse ring)
 * - CONNECTED: Walking Camel (smooth 4-leg stride + subtle desert horizon scroll)
 */
@Composable
fun CamelMascot(
    state: ConnectionState,
    modifier: Modifier = Modifier
        .width(196.dp)
        .height(112.dp),
) {
    val colors = FluentTheme.colors
    val targetBodyColor = when (state) {
        ConnectionState.CONNECTED -> colors.camelBodyConnected
        ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> colors.camelBodyConnecting
        ConnectionState.DISCONNECTED -> colors.camelBodyIdle
    }
    val bodyColor by animateColorAsState(targetBodyColor, animationSpec = tween(350), label = "camelColor")
    val duneColor = colors.camelDuneTint
    val haloColor = when (state) {
        ConnectionState.CONNECTED -> colors.statusSuccessFg
        ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> colors.statusWarningFg
        ConnectionState.DISCONNECTED -> colors.neutralStroke1
    }

    val infinite = rememberInfiniteTransition(label = "camelAnim")
    val walkPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "walkPhase",
    )
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "breath",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = EaseInOutSine), RepeatMode.Restart),
        label = "pulse",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val groundY = h * 0.84f

            // Soft Fluent background aura / pulse ring
            val cx = w * 0.50f
            val cy = h * 0.48f
            when (state) {
                ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> {
                    drawCircle(
                        color = haloColor.copy(alpha = (1f - pulse) * 0.28f),
                        radius = h * (0.28f + pulse * 0.30f),
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = haloColor.copy(alpha = 0.10f),
                        radius = h * 0.36f,
                        center = Offset(cx, cy),
                    )
                }
                ConnectionState.CONNECTED -> {
                    drawCircle(
                        color = haloColor.copy(alpha = 0.11f),
                        radius = h * 0.42f,
                        center = Offset(cx, cy),
                    )
                    // Subtle speed breeze streaks behind walking camel
                    val shift = (walkPhase / (2f * PI.toFloat())) * (w * 0.16f)
                    val streakColor = bodyColor.copy(alpha = 0.24f)
                    drawLine(
                        color = streakColor,
                        start = Offset(w * 0.10f - shift * 0.4f, h * 0.38f),
                        end = Offset(w * 0.22f - shift * 0.4f, h * 0.38f),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = streakColor,
                        start = Offset(w * 0.06f - shift * 0.6f, h * 0.50f),
                        end = Offset(w * 0.16f - shift * 0.6f, h * 0.50f),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                ConnectionState.DISCONNECTED -> {
                    drawCircle(
                        color = duneColor.copy(alpha = 0.45f),
                        radius = h * 0.36f,
                        center = Offset(cx, cy + h * 0.06f),
                    )
                }
            }

            // Desert dune horizon
            drawDuneHorizon(w, h, groundY, duneColor, if (state == ConnectionState.CONNECTED) walkPhase else 0f)

            // Draw Camel Pose
            when (state) {
                ConnectionState.DISCONNECTED -> drawSittingCamel(w, h, groundY, bodyColor, breath)
                ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> drawStandingCamel(w, h, groundY, bodyColor, breath)
                ConnectionState.CONNECTED -> drawWalkingCamel(w, h, groundY, bodyColor, walkPhase)
            }
        }
    }
}

private fun DrawScope.drawDuneHorizon(w: Float, h: Float, groundY: Float, color: Color, phase: Float) {
    val shift = sin(phase) * (w * 0.015f)
    val dunePath = Path().apply {
        moveTo(w * 0.06f, groundY + 4.dp.toPx())
        quadraticTo(w * 0.30f + shift, groundY - 7.dp.toPx(), w * 0.54f, groundY + 1.dp.toPx())
        quadraticTo(w * 0.76f - shift, groundY + 6.dp.toPx(), w * 0.94f, groundY + 2.dp.toPx())
    }
    drawPath(
        path = dunePath,
        color = color,
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
    )
}

/** Sitting Camel — folded legs, calm low silhouette */
private fun DrawScope.drawSittingCamel(w: Float, h: Float, groundY: Float, color: Color, breath: Float) {
    val breatheOffset = breath * 1.8.dp.toPx()
    val baseY = groundY - 2.dp.toPx()
    val strokeW = 4.2.dp.toPx()

    // Folded tucked legs beneath body
    val legs = Path().apply {
        // Rear folded leg
        moveTo(w * 0.34f, baseY - 12.dp.toPx())
        lineTo(w * 0.30f, baseY - 2.dp.toPx())
        lineTo(w * 0.42f, baseY)
        // Front folded leg
        moveTo(w * 0.57f, baseY - 11.dp.toPx())
        lineTo(w * 0.62f, baseY - 2.dp.toPx())
        lineTo(w * 0.52f, baseY)
    }
    drawPath(legs, color.copy(alpha = 0.85f), style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Torso + hump + curved neck + resting head
    drawCamelBodyAndHead(
        originX = w * 0.28f,
        bellyY = baseY - 8.dp.toPx() - breatheOffset,
        scale = minOf(w / 196.dp.toPx(), h / 112.dp.toPx()),
        color = color,
        headBob = breatheOffset * 0.5f,
    )
}

/** Standing Camel — tall straight legs, alert ready stance */
private fun DrawScope.drawStandingCamel(w: Float, h: Float, groundY: Float, color: Color, breath: Float) {
    val bellyY = groundY - 29.dp.toPx() - (breath * 1.0.dp.toPx())
    val legStroke = 4.5.dp.toPx()
    val backColor = color.copy(alpha = 0.68f)

    // Back pair of legs (subtle depth)
    drawLine(backColor, Offset(w * 0.37f, bellyY + 2.dp.toPx()), Offset(w * 0.36f, groundY), legStroke, StrokeCap.Round)
    drawLine(backColor, Offset(w * 0.58f, bellyY + 2.dp.toPx()), Offset(w * 0.59f, groundY), legStroke, StrokeCap.Round)

    // Front pair of legs
    drawLine(color, Offset(w * 0.33f, bellyY), Offset(w * 0.33f, groundY), legStroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.55f, bellyY), Offset(w * 0.55f, groundY), legStroke, StrokeCap.Round)

    drawCamelBodyAndHead(
        originX = w * 0.27f,
        bellyY = bellyY,
        scale = minOf(w / 196.dp.toPx(), h / 112.dp.toPx()),
        color = color,
        headBob = -1.5.dp.toPx() + breath * 1.2.dp.toPx(),
    )
}

/** Walking Camel — smooth 4-leg stride + gentle rhythmic body/head bob */
private fun DrawScope.drawWalkingCamel(w: Float, h: Float, groundY: Float, color: Color, phase: Float) {
    val bob = kotlin.math.abs(sin(phase)) * 2.2.dp.toPx()
    val bellyY = groundY - 29.dp.toPx() - bob
    val legStroke = 4.5.dp.toPx()
    val stride = 9.5.dp.toPx()
    val lift = 4.5.dp.toPx()
    val backColor = color.copy(alpha = 0.65f)

    val s1 = sin(phase)
    val s2 = sin(phase + PI.toFloat())

    fun drawLeg(hipX: Float, swing: Float, legColor: Color) {
        val footX = hipX + swing * stride
        val footY = groundY - maxOf(0f, -swing) * lift
        val kneeX = (hipX + footX) * 0.5f + swing * 2.dp.toPx()
        val kneeY = (bellyY + footY) * 0.5f
        val p = Path().apply {
            moveTo(hipX, bellyY + 1.dp.toPx())
            quadraticTo(kneeX, kneeY, footX, footY)
        }
        drawPath(p, legColor, style = Stroke(width = legStroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    // Far legs
    drawLeg(w * 0.37f, s2, backColor)
    drawLeg(w * 0.58f, s1, backColor)
    // Near legs
    drawLeg(w * 0.33f, s1, color)
    drawLeg(w * 0.55f, s2, color)

    drawCamelBodyAndHead(
        originX = w * 0.27f,
        bellyY = bellyY,
        scale = minOf(w / 196.dp.toPx(), h / 112.dp.toPx()),
        color = color,
        headBob = sin(phase * 2f) * 1.6.dp.toPx(),
    )
}

/** Shared stylized modern Fluent camel torso, hump, curved neck, head & tail */
private fun DrawScope.drawCamelBodyAndHead(
    originX: Float,
    bellyY: Float,
    scale: Float,
    color: Color,
    headBob: Float,
) {
    val u = scale * 1.dp.toPx()
    val body = Path().apply {
        // Rear rump
        moveTo(originX + 4 * u, bellyY - 6 * u)
        // Rise up into classic single rounded hump
        cubicTo(
            originX + 8 * u, bellyY - 26 * u,
            originX + 20 * u, bellyY - 38 * u,
            originX + 32 * u, bellyY - 38 * u
        )
        cubicTo(
            originX + 44 * u, bellyY - 38 * u,
            originX + 50 * u, bellyY - 22 * u,
            originX + 58 * u, bellyY - 20 * u
        )
        // Graceful S-curved neck rising to head
        cubicTo(
            originX + 67 * u, bellyY - 18 * u,
            originX + 70 * u, bellyY - 38 * u + headBob,
            originX + 77 * u, bellyY - 43 * u + headBob
        )
        // Crown & snout
        cubicTo(
            originX + 82 * u, bellyY - 46 * u + headBob,
            originX + 91 * u, bellyY - 44 * u + headBob,
            originX + 92 * u, bellyY - 38 * u + headBob
        )
        cubicTo(
            originX + 92 * u, bellyY - 34 * u + headBob,
            originX + 86 * u, bellyY - 33 * u + headBob,
            originX + 81 * u, bellyY - 33 * u + headBob
        )
        // Lower neck down to chest
        cubicTo(
            originX + 76 * u, bellyY - 24 * u + headBob * 0.4f,
            originX + 73 * u, bellyY - 6 * u,
            originX + 61 * u, bellyY + 2 * u
        )
        // Belly back to rump
        cubicTo(
            originX + 46 * u, bellyY + 6 * u,
            originX + 20 * u, bellyY + 6 * u,
            originX + 7 * u, bellyY + 1 * u
        )
        close()
    }
    drawPath(body, color)

    // Small ear
    drawCircle(
        color = color,
        radius = 2.6f * u,
        center = Offset(originX + 77.5f * u, bellyY - 44.5f * u + headBob),
    )

    // Tiny friendly eye highlight
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = 1.6f * u,
        center = Offset(originX + 83.5f * u, bellyY - 39.5f * u + headBob),
    )

    // Tail flick
    val tail = Path().apply {
        moveTo(originX + 5 * u, bellyY - 6 * u)
        quadraticTo(originX - 4 * u, bellyY - 2 * u, originX - 2 * u, bellyY + 7 * u)
    }
    drawPath(tail, color, style = Stroke(width = 2.6f * u, cap = StrokeCap.Round))
}
