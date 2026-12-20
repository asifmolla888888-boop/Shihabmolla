package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.OrbCoralRing
import com.example.ui.theme.OrbCoralSoft
import com.example.ui.theme.OrbCoreDark
import com.example.ui.theme.OrbGoldNode
import com.example.ui.theme.SkyPrimaryBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class NeuralNode3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val radiusFactor: Float,
    val isAccent: Boolean
)

/**
 * Luminous neural-constellation HUD orb inspired by the icy-sky home design:
 * faint orbital backdrop rings & wave line, coral radial halo, animated tick-ring,
 * dark glass core sphere, and a rotating 3D golden neural constellation inside.
 */
@Composable
fun AuroraHeroOrb(
    isActive: Boolean,
    size: Dp = 248.dp,
    modifier: Modifier = Modifier
) {
    val orbCd = stringResource(R.string.cd_welcome_orb)

    val nodes = remember {
        val rng = Random(2026)
        List(44) { idx ->
            // Distribute mostly on spherical shell with inner cluster nodes
            val theta = rng.nextDouble(0.0, 2.0 * PI)
            val phi = kotlin.math.acos(rng.nextDouble(-1.0, 1.0))
            val r = if (idx < 30) 0.55 + rng.nextDouble(0.0, 0.42) else rng.nextDouble(0.12, 0.52)
            NeuralNode3D(
                x = (r * sin(phi) * cos(theta)).toFloat(),
                y = (r * sin(phi) * sin(theta)).toFloat(),
                z = (r * cos(phi)).toFloat(),
                radiusFactor = if (idx % 6 == 0) 2.2f else 1.35f,
                isAccent = idx % 5 == 0
            )
        }
    }

    val edges = remember(nodes) {
        buildList {
            for (i in nodes.indices) {
                for (j in i + 1 until nodes.size) {
                    val dx = nodes[i].x - nodes[j].x
                    val dy = nodes[i].y - nodes[j].y
                    val dz = nodes[i].z - nodes[j].z
                    val distSq = dx * dx + dy * dy + dz * dz
                    if (distSq < 0.44f) {
                        add(i to j)
                    }
                }
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "neural_orb_transition")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 850 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neural_orb_pulse"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 6500 else 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "neural_orb_rotation"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 1600 else 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "neural_orb_wave"
    )

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = orbCd },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = this.size.minDimension
            val centerPt = Offset(this.size.width / 2f, this.size.height / 2f)
            val coreRadius = minDim * 0.245f

            // Subtle faint orbital circles in the icy-sky backdrop
            drawCircle(
                color = SkyPrimaryBlue.copy(alpha = 0.08f),
                radius = minDim * 0.47f,
                center = centerPt,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = SkyPrimaryBlue.copy(alpha = 0.06f),
                radius = minDim * 0.39f,
                center = centerPt,
                style = Stroke(width = 1.dp.toPx())
            )

            // Soft horizon ECG/wave line behind the orb
            val wavePath = Path().apply {
                val steps = 48
                val startX = 0f
                val stepX = this@Canvas.size.width / steps
                for (s in 0..steps) {
                    val x = startX + s * stepX
                    val norm = (s.toFloat() / steps - 0.5f) * 2f
                    val envelope = (1f - norm * norm).coerceAtLeast(0f)
                    val amp = minDim * (if (isActive) 0.07f else 0.03f) * envelope
                    val y = centerPt.y + sin(s * 0.55f - wavePhase) * amp
                    if (s == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = wavePath,
                color = SkyPrimaryBlue.copy(alpha = if (isActive) 0.24f else 0.12f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Soft radial coral/pink aura halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbCoralRing.copy(alpha = if (isActive) 0.46f else 0.32f),
                        OrbCoralSoft.copy(alpha = if (isActive) 0.26f else 0.18f),
                        Color.Transparent
                    ),
                    center = centerPt,
                    radius = minDim * 0.45f * pulse
                ),
                radius = minDim * 0.45f * pulse,
                center = centerPt
            )

            // Dotted outer coral dust ring
            val dotRingRadius = minDim * 0.345f
            val dotCount = 36
            for (d in 0 until dotCount) {
                val angle = (d * 2.0 * PI / dotCount) + rotation * 0.35f
                val dx = centerPt.x + (cos(angle) * dotRingRadius).toFloat()
                val dy = centerPt.y + (sin(angle) * dotRingRadius).toFloat()
                val dotAlpha = if (d % 3 == 0) 0.52f else 0.22f
                drawCircle(
                    color = OrbCoralRing.copy(alpha = dotAlpha),
                    radius = if (d % 3 == 0) 1.6.dp.toPx() else 1.0.dp.toPx(),
                    center = Offset(dx, dy)
                )
            }

            // Rotating HUD radial tick-mark ring around core sphere
            val tickInnerBase = coreRadius * 1.13f
            val tickCount = 72
            for (i in 0 until tickCount) {
                val angle = (i * 2.0 * PI / tickCount).toFloat()
                val ripple = (sin(angle * 4f - wavePhase * 1.4f) + 1f) / 2f
                val accentLong = (i % 6 == 0)
                val activeBoost = if (isActive) ripple * 10.dp.toPx() else ripple * 4.dp.toPx()
                val len = (if (accentLong) 11.dp.toPx() else 6.5.dp.toPx()) + activeBoost
                val start = Offset(
                    x = centerPt.x + cos(angle) * tickInnerBase,
                    y = centerPt.y + sin(angle) * tickInnerBase
                )
                val end = Offset(
                    x = centerPt.x + cos(angle) * (tickInnerBase + len),
                    y = centerPt.y + sin(angle) * (tickInnerBase + len)
                )
                val alpha = if (accentLong) 0.72f else (0.28f + ripple * 0.34f)
                drawLine(
                    color = OrbCoralRing.copy(alpha = alpha),
                    start = start,
                    end = end,
                    strokeWidth = if (accentLong) 1.6.dp.toPx() else 1.05.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Glowing pink rim halo around dark sphere
            drawCircle(
                color = OrbCoralSoft.copy(alpha = 0.85f),
                radius = coreRadius * 1.05f,
                center = centerPt,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = coreRadius * 1.02f,
                center = centerPt,
                style = Stroke(width = 1.4.dp.toPx())
            )

            // Dark core glass sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF231116),
                        OrbCoreDark,
                        Color(0xFF040204)
                    ),
                    center = Offset(centerPt.x - coreRadius * 0.2f, centerPt.y - coreRadius * 0.2f),
                    radius = coreRadius * 1.25f
                ),
                radius = coreRadius,
                center = centerPt
            )

            // Rotate and project 3D neural constellation inside the dark sphere
            val cosY = cos(rotation)
            val sinY = sin(rotation)
            val cosX = cos(rotation * 0.45f)
            val sinX = sin(rotation * 0.45f)
            val sphereScale = coreRadius * 0.82f

            val projected = nodes.map { n ->
                val x1 = n.x * cosY - n.z * sinY
                val z1 = n.x * sinY + n.z * cosY
                val y2 = n.y * cosX - z1 * sinX
                val z2 = n.y * sinX + z1 * cosX
                val depth = ((z2 + 1.15f) / 2.3f).coerceIn(0.22f, 1.0f)
                Triple(
                    Offset(centerPt.x + x1 * sphereScale, centerPt.y + y2 * sphereScale),
                    depth,
                    n
                )
            }

            // Constellation connecting lines
            for ((a, b) in edges) {
                val (pa, da, _) = projected[a]
                val (pb, db, _) = projected[b]
                val lineAlpha = ((da + db) * 0.5f) * (if (isActive) 0.55f else 0.36f)
                drawLine(
                    color = OrbGoldNode.copy(alpha = lineAlpha),
                    start = pa,
                    end = pb,
                    strokeWidth = 0.75.dp.toPx()
                )
            }

            // Subtle red-orange orbital ellipses around constellation
            drawOval(
                color = OrbCoralRing.copy(alpha = 0.36f),
                topLeft = Offset(centerPt.x - sphereScale * 0.92f, centerPt.y - sphereScale * 0.34f),
                size = Size(sphereScale * 1.84f, sphereScale * 0.68f),
                style = Stroke(width = 0.9.dp.toPx())
            )

            // Nodes (back-to-front look via alpha & size)
            for ((pos, depth, node) in projected) {
                val dotColor = if (node.isAccent) OrbCoralRing else OrbGoldNode
                drawCircle(
                    color = dotColor.copy(alpha = depth * 0.92f),
                    radius = (node.radiusFactor * depth * (if (isActive) 1.25f else 1.0f)).dp.toPx(),
                    center = pos
                )
                if (node.isAccent) {
                    drawCircle(
                        color = OrbGoldNode.copy(alpha = depth * 0.25f),
                        radius = (node.radiusFactor * 2.2f * depth).dp.toPx(),
                        center = pos
                    )
                }
            }
        }
    }
}

@Composable
fun AnimatedVoiceBars(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "voice_bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bar_phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 4
        val barWidth = size.width / (barCount * 2f - 1f)
        val gap = barWidth
        val maxHeight = size.height
        val minHeight = maxHeight * 0.28f

        for (i in 0 until barCount) {
            val wave = ((sin(phase + i * 1.1f) + 1f) / 2f)
            val barHeight = minHeight + (maxHeight - minHeight) * wave
            val left = i * (barWidth + gap)
            val top = (maxHeight - barHeight) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
