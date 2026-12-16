package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.LocalStudioTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class OutlineShapeKind {
    TRIANGLE,
    DIAMOND,
    SQUARE,
    PARALLELOGRAM,
    PENTAGON,
    HEXAGON,
    OCTAGON,
    FOUR_POINT_STAR,
    HEX_STAR,
    EIGHT_POINT_STAR,
    KITE,
    TRAPEZOID,
    HOURGLASS,
    LIGHTNING_BOLT,
    PLUS_CROSS,
    CHEVRON,
    DOUBLE_TRIANGLE,
    NESTED_DIAMOND,
    CAPSULE_PILL,
    CRESCENT,
    CROSSHAIR_RING,
    RING,
    DOUBLE_RING,
    ARC
}

private data class FallingShape(
    val kind: OutlineShapeKind,
    val points: List<Pair<Float, Float>>,
    val radiusDp: Float,
    val baseXRatio: Float,
    val initialYOffset: Float,
    val fallSpeed: Float,
    val swayAmplitude: Float,
    val swayFrequency: Float,
    val swayPhase: Float,
    val initialRotDeg: Float,
    val rotSpeedDeg: Float,
    val arcStartAngle: Float,
    val arcSweepAngle: Float,
    val alpha: Float,
    val strokeWidthDp: Float,
    val colorIndex: Int
)

private fun buildRegularPolygon(sides: Int): List<Pair<Float, Float>> =
    (0 until sides).map { i ->
        val angle = (i.toDouble() / sides) * 2.0 * PI - (PI / 2.0)
        cos(angle).toFloat() to sin(angle).toFloat()
    }

private fun buildStarPoints(pointsCount: Int, innerScale: Float): List<Pair<Float, Float>> =
    (0 until pointsCount * 2).map { i ->
        val angle = (i.toDouble() / (pointsCount * 2)) * 2.0 * PI - (PI / 2.0)
        val r = if (i % 2 == 0) 1f else innerScale
        (cos(angle).toFloat() * r) to (sin(angle).toFloat() * r)
    }

private fun createFallingShape(index: Int, random: Random): FallingShape {
    val tier = when {
        index < 15 -> 0 // Ultra-slow distant drift
        index < 30 -> 1 // Slow float
        index < 46 -> 2 // Steady mid cascade
        index < 60 -> 3 // Brisk forward drop
        else -> 4       // Fast foreground streaks
    }
    val kinds = OutlineShapeKind.entries
    val kind = kinds[(index * 7 + random.nextInt(kinds.size)) % kinds.size]
    val points = when (kind) {
        OutlineShapeKind.TRIANGLE, OutlineShapeKind.DOUBLE_TRIANGLE -> buildRegularPolygon(3)
        OutlineShapeKind.DIAMOND, OutlineShapeKind.NESTED_DIAMOND ->
            listOf(0f to -1.18f, 0.78f to 0f, 0f to 1.18f, -0.78f to 0f)
        OutlineShapeKind.SQUARE -> listOf(-0.82f to -0.82f, 0.82f to -0.82f, 0.82f to 0.82f, -0.82f to 0.82f)
        OutlineShapeKind.PARALLELOGRAM -> listOf(-0.55f to -0.78f, 0.95f to -0.78f, 0.55f to 0.78f, -0.95f to 0.78f)
        OutlineShapeKind.PENTAGON -> buildRegularPolygon(5)
        OutlineShapeKind.HEXAGON -> buildRegularPolygon(6)
        OutlineShapeKind.OCTAGON -> buildRegularPolygon(8)
        OutlineShapeKind.FOUR_POINT_STAR -> buildStarPoints(4, 0.36f)
        OutlineShapeKind.HEX_STAR -> buildStarPoints(6, 0.48f)
        OutlineShapeKind.EIGHT_POINT_STAR -> buildStarPoints(8, 0.46f)
        OutlineShapeKind.KITE -> listOf(0f to -1.15f, 0.74f to -0.22f, 0f to 1.08f, -0.74f to -0.22f)
        OutlineShapeKind.TRAPEZOID -> listOf(-0.54f to -0.74f, 0.54f to -0.74f, 0.96f to 0.74f, -0.96f to 0.74f)
        OutlineShapeKind.HOURGLASS -> listOf(-0.82f to -0.92f, 0.82f to -0.92f, -0.82f to 0.92f, 0.82f to 0.92f)
        OutlineShapeKind.LIGHTNING_BOLT -> listOf(0.18f to -1.08f, -0.52f to 0.08f, 0.06f to 0.08f, -0.18f to 1.08f, 0.54f to -0.12f, -0.04f to -0.12f)
        OutlineShapeKind.CHEVRON -> listOf(-0.88f to 0.36f, 0f to -0.52f, 0.88f to 0.36f)
        OutlineShapeKind.PLUS_CROSS,
        OutlineShapeKind.CAPSULE_PILL,
        OutlineShapeKind.CRESCENT,
        OutlineShapeKind.CROSSHAIR_RING,
        OutlineShapeKind.RING,
        OutlineShapeKind.DOUBLE_RING,
        OutlineShapeKind.ARC -> emptyList()
    }
    val (radiusDp, fallSpeed, alpha, strokeWidthDp, rotMax) = when (tier) {
        0 -> floatArrayOf(
            9f + random.nextFloat() * 5f,
            0.008f + random.nextFloat() * 0.012f,
            0.09f + random.nextFloat() * 0.045f,
            1.05f + random.nextFloat() * 0.35f,
            14f
        )
        1 -> floatArrayOf(
            12f + random.nextFloat() * 7f,
            0.028f + random.nextFloat() * 0.032f,
            0.12f + random.nextFloat() * 0.055f,
            1.25f + random.nextFloat() * 0.45f,
            28f
        )
        2 -> floatArrayOf(
            15f + random.nextFloat() * 8f,
            0.075f + random.nextFloat() * 0.065f,
            0.15f + random.nextFloat() * 0.070f,
            1.55f + random.nextFloat() * 0.55f,
            52f
        )
        3 -> floatArrayOf(
            19f + random.nextFloat() * 9f,
            0.165f + random.nextFloat() * 0.115f,
            0.18f + random.nextFloat() * 0.080f,
            1.80f + random.nextFloat() * 0.65f,
            84f
        )
        else -> floatArrayOf(
            23f + random.nextFloat() * 11f,
            0.310f + random.nextFloat() * 0.170f,
            0.21f + random.nextFloat() * 0.085f,
            2.05f + random.nextFloat() * 0.85f,
            118f
        )
    }.let { arr ->
        listOf(arr[0], arr[1], arr[2], arr[3], arr[4])
    }

    val rotDir = if (random.nextBoolean()) 1f else -1f
    val rotSpeed = rotDir * (6f + random.nextFloat() * rotMax)
    return FallingShape(
        kind = kind,
        points = points,
        radiusDp = radiusDp,
        baseXRatio = 0.03f + random.nextFloat() * 0.94f,
        initialYOffset = random.nextFloat() * 1.28f,
        fallSpeed = fallSpeed,
        swayAmplitude = 0.006f + random.nextFloat() * 0.026f,
        swayFrequency = 0.30f + random.nextFloat() * 0.95f,
        swayPhase = random.nextFloat() * (2f * PI.toFloat()),
        initialRotDeg = random.nextFloat() * 360f,
        rotSpeedDeg = rotSpeed,
        arcStartAngle = random.nextFloat() * 360f,
        arcSweepAngle = 175f + random.nextFloat() * 120f,
        alpha = alpha,
        strokeWidthDp = strokeWidthDp,
        colorIndex = index % 2
    )
}

@Composable
fun FxCanvas(modifier: Modifier = Modifier) {
    val studioTheme = LocalStudioTheme.current
    if (!studioTheme.fxEnabled) return

    val shapes = remember {
        val random = Random(91)
        List(72) { idx -> createFallingShape(idx, random) }
    }

    val speedMultiplier by rememberUpdatedState(studioTheme.fxSpeed.coerceIn(0.25f, 3.0f))
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(studioTheme.fxEnabled) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt * speedMultiplier
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val colA = studioTheme.primaryColor
    val colB = if (studioTheme.isGradient) studioTheme.secondaryColor else studioTheme.primaryColor
    val path = remember { Path() }

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val dpScale = density.coerceAtLeast(1f)
        val t = elapsedSec

        shapes.forEach { s ->
            val radiusPx = s.radiusDp * dpScale
            val strokePx = s.strokeWidthDp * dpScale
            val xRatio = s.baseXRatio + sin(t * s.swayFrequency + s.swayPhase) * s.swayAmplitude
            val yRatio = ((s.initialYOffset + t * s.fallSpeed) % 1.28f) - 0.14f
            val cx = xRatio * w
            val cy = yRatio * h
            val rotDeg = s.initialRotDeg + t * s.rotSpeedDeg
            val baseColor = if (s.colorIndex == 0) colA else colB
            val color = baseColor.copy(alpha = s.alpha)
            val center = Offset(cx, cy)
            val strokeStyle = Stroke(
                width = strokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )

            when (s.kind) {
                OutlineShapeKind.RING -> {
                    drawCircle(
                        color = color,
                        radius = radiusPx,
                        center = center,
                        style = strokeStyle
                    )
                }
                OutlineShapeKind.DOUBLE_RING -> {
                    drawCircle(
                        color = color,
                        radius = radiusPx,
                        center = center,
                        style = strokeStyle
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = s.alpha * 0.72f),
                        radius = radiusPx * 0.54f,
                        center = center,
                        style = strokeStyle
                    )
                }
                OutlineShapeKind.CROSSHAIR_RING -> {
                    drawCircle(
                        color = color,
                        radius = radiusPx * 0.85f,
                        center = center,
                        style = strokeStyle
                    )
                    rotate(degrees = rotDeg, pivot = center) {
                        val arm = radiusPx * 1.1f
                        drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokePx, cap = StrokeCap.Round)
                        drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokePx, cap = StrokeCap.Round)
                    }
                }
                OutlineShapeKind.ARC -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        drawArc(
                            color = color,
                            startAngle = s.arcStartAngle,
                            sweepAngle = s.arcSweepAngle,
                            useCenter = false,
                            topLeft = Offset(cx - radiusPx, cy - radiusPx),
                            size = Size(radiusPx * 2f, radiusPx * 2f),
                            style = strokeStyle
                        )
                    }
                }
                OutlineShapeKind.CRESCENT -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        drawArc(
                            color = color,
                            startAngle = -55f,
                            sweepAngle = 215f,
                            useCenter = false,
                            topLeft = Offset(cx - radiusPx, cy - radiusPx),
                            size = Size(radiusPx * 2f, radiusPx * 2f),
                            style = strokeStyle
                        )
                        drawArc(
                            color = baseColor.copy(alpha = s.alpha * 0.76f),
                            startAngle = -35f,
                            sweepAngle = 175f,
                            useCenter = false,
                            topLeft = Offset(cx - radiusPx * 0.56f, cy - radiusPx * 0.88f),
                            size = Size(radiusPx * 1.4f, radiusPx * 1.76f),
                            style = strokeStyle
                        )
                    }
                }
                OutlineShapeKind.CAPSULE_PILL -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        val wPill = radiusPx * 1.9f
                        val hPill = radiusPx * 0.88f
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(cx - wPill / 2f, cy - hPill / 2f),
                            size = Size(wPill, hPill),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hPill / 2f, hPill / 2f),
                            style = strokeStyle
                        )
                    }
                }
                OutlineShapeKind.PLUS_CROSS -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        val arm = radiusPx * 0.85f
                        drawLine(
                            color = color,
                            start = Offset(cx - arm, cy),
                            end = Offset(cx + arm, cy),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = color,
                            start = Offset(cx, cy - arm),
                            end = Offset(cx, cy + arm),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                    }
                }
                OutlineShapeKind.CHEVRON -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        path.reset()
                        s.points.forEachIndexed { idx, (px, py) ->
                            val x = cx + px * radiusPx
                            val y = cy + py * radiusPx
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path = path, color = color, style = strokeStyle)
                        path.reset()
                        s.points.forEachIndexed { idx, (px, py) ->
                            val x = cx + px * radiusPx * 0.56f
                            val y = cy + (py + 0.45f) * radiusPx * 0.56f
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = baseColor.copy(alpha = s.alpha * 0.72f),
                            style = strokeStyle
                        )
                    }
                }
                OutlineShapeKind.DOUBLE_TRIANGLE,
                OutlineShapeKind.NESTED_DIAMOND -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        path.reset()
                        s.points.forEachIndexed { idx, (px, py) ->
                            val x = cx + px * radiusPx
                            val y = cy + py * radiusPx
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(path = path, color = color, style = strokeStyle)
                        path.reset()
                        val innerScale = if (s.kind == OutlineShapeKind.DOUBLE_TRIANGLE) -0.56f else 0.54f
                        s.points.forEachIndexed { idx, (px, py) ->
                            val x = cx + px * radiusPx * innerScale
                            val y = cy + py * radiusPx * innerScale
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = baseColor.copy(alpha = s.alpha * 0.75f),
                            style = strokeStyle
                        )
                    }
                }
                OutlineShapeKind.TRIANGLE,
                OutlineShapeKind.DIAMOND,
                OutlineShapeKind.SQUARE,
                OutlineShapeKind.PARALLELOGRAM,
                OutlineShapeKind.PENTAGON,
                OutlineShapeKind.HEXAGON,
                OutlineShapeKind.OCTAGON,
                OutlineShapeKind.FOUR_POINT_STAR,
                OutlineShapeKind.HEX_STAR,
                OutlineShapeKind.EIGHT_POINT_STAR,
                OutlineShapeKind.KITE,
                OutlineShapeKind.TRAPEZOID,
                OutlineShapeKind.HOURGLASS,
                OutlineShapeKind.LIGHTNING_BOLT -> {
                    rotate(degrees = rotDeg, pivot = center) {
                        path.reset()
                        s.points.forEachIndexed { idx, (px, py) ->
                            val x = cx + px * radiusPx
                            val y = cy + py * radiusPx
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = color,
                            style = strokeStyle
                        )
                    }
                }
            }
        }
    }
}
