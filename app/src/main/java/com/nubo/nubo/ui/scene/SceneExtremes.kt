package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Viento fuerte: ráfagas con rizo y hojas que cruzan hacia donde sopla.
 *
 * Unas pasan por delante de las casas y otras, más finas, por detrás ([front] falso).
 */
internal fun ScenePen.drawWind(elapsed: Float, front: Boolean) {
    if (!spec.windy) return
    val random = Random(3)
    val color = lerp(light.sky.last(), CREAM, 0.6f)

    repeat(6) { index ->
        val passes = 95 + random.nextInt(50)
        val travel = (random.nextFloat() + elapsed / SCENE_CYCLE_SECONDS * passes).mod(1f)
        val along = travel * 1.5f - 0.25f
        val x = (if (windward > 0) along else 1f - along) * width
        val y = fromTop(0f, 84f + index * 25f + random.nextFloat() * 8f).y
        val length = (46f + random.nextFloat() * 34f) * dp * windward
        if ((index % 2 == 0) != front) return@repeat
        val curl = 7f * dp
        val gust = Path().apply {
            moveTo(x - length, y)
            quadraticTo(x - length * 0.45f, y - 5 * dp, x, y)
            // El rizo de la punta, que es lo que hace que se lea como viento.
            cubicTo(x + curl * 1.7f * windward, y + 1 * dp, x + curl * 1.5f * windward, y - curl * 1.7f, x + curl * 0.2f * windward, y - curl * 1.3f)
        }
        // Se desvanece al entrar y al salir.
        val alpha = (if (front) 0.42f else 0.3f) * sin(travel * TWO_PI / 2)
        scope.drawPath(
            gust, color.copy(alpha = alpha),
            style = Stroke((if (front) 1.9f else 1.3f) * dp, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    if (spec.weather.isSnow) return
    repeat(14) { index ->
        val passes = 80 + random.nextInt(60)
        val travel = (random.nextFloat() + elapsed / SCENE_CYCLE_SECONDS * passes).mod(1f)
        val along = travel * 1.2f - 0.1f
        val phase = random.nextFloat() * TWO_PI
        val center = Offset(
            (if (windward > 0) along else 1f - along) * width,
            fromTop(0f, 110f + random.nextFloat() * 120f).y + sin(travel * 9f + phase) * 13 * dp,
        )
        if ((index % 2 == 0) != front) return@repeat
        rotate(scope, travel * 1100f * windward + phase * 57f, center) {
            // Pequeñas: al lado de una casa, más grandes parecerían sábanas.
            val size = Size(5.2f * dp, 2.9f * dp) * (if (front) 1f else 0.7f)
            val topLeft = center - Offset(size.width / 2, size.height / 2)
            scope.drawOval(light.tint(LEAVES[index % LEAVES.size]), topLeft, size)
            scope.drawOval(light.ink, topLeft, size, style = Stroke(0.7f * dp))
        }
    }
}

/** Calor: el aire tiembla sobre el suelo, a los lados del texto. */
internal fun ScenePen.drawHeatShimmer(elapsed: Float) {
    if (spec.air != SceneAir.HEAT) return
    for ((index, reach) in SHIMMER_REACH.withIndex()) {
        if (!fits(reach + 5f)) continue
        for (left in listOf(true, false)) {
            val base = ground(left, reach, sink = -3f)
            val rise = 40f + (index % 2) * 14f
            val line = Path()
            for (step in 0..14) {
                val t = step / 14f
                val x = base.x + sin(t * 9f - cycleAngle(elapsed, 260) + index * 1.9f) * 3.4f * dp
                val y = base.y - t * rise * dp
                if (step == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            scope.drawPath(line, SHIMMER.copy(alpha = 0.42f), style = Stroke(2f * dp, cap = StrokeCap.Round))
        }
    }
}

/** Escarcha: destellos que se encienden y se apagan sobre la hierba. */
internal fun ScenePen.drawFrostSparkles(elapsed: Float) {
    if (!spec.frosted) return
    val random = Random(13)
    repeat(16) { index ->
        val x = random.nextFloat() * width
        val y = groundAt(x) + (3f + random.nextFloat() * 13f) * dp
        val shine = sin(cycleAngle(elapsed, 110 + index % 4 * 21) + random.nextFloat() * TWO_PI)
        if (shine <= 0f) return@repeat
        val arm = (1.6f + 2.4f * shine) * dp
        val color = Color.White.copy(alpha = 0.9f * shine)
        val center = Offset(x, y)
        scope.drawLine(color, center - Offset(arm, 0f), center + Offset(arm, 0f), 1.1f * dp, StrokeCap.Round)
        scope.drawLine(color, center - Offset(0f, arm), center + Offset(0f, arm), 1.1f * dp, StrokeCap.Round)
    }
}

/** Placas de hielo en el prado cuando la lluvia se hiela al caer. */
internal fun ScenePen.drawIcePatches() {
    if (!spec.weather.isFreezing) return
    val random = Random(21)
    repeat(7) { index ->
        val x = width * (index + random.nextFloat() * 0.7f) / 7f
        val half = (13f + random.nextFloat() * 12f) * dp
        val center = Offset(x, groundAt(x) + 9 * dp)
        val size = Size(half * 2, 7f * dp)
        scope.drawOval(light.tint(ICE), center - Offset(half, size.height / 2), size)
        scope.drawLine(
            Color.White.copy(alpha = 0.65f),
            center + Offset(-half * 0.4f, -1.2f * dp), center + Offset(half * 0.15f, -1.2f * dp),
            1.3f * dp, StrokeCap.Round,
        )
    }
}

/** Carámbanos que cuelgan de un alero, de [from] a [to] dp de [base]. */
internal fun ScenePen.drawIcicles(base: Offset, from: Float, to: Float, y: Float) {
    if (!spec.weather.isFreezing) return
    val count = ((to - from) / 4.2f).toInt().coerceAtLeast(1)
    val step = (to - from) / count
    for (index in 0 until count) {
        val x = from + step * (index + 0.5f)
        val length = 3.5f + (index * 7 % 5) * 1.3f
        fill(poly(base, x - 1.5f, y, x + 1.5f, y, x, y + length), ICICLE)
    }
}

/** Giro en grados de un árbol: se mece, y con viento fuerte además se dobla. */
internal fun ScenePen.treeSway(elapsed: Float, turns: Int, amplitude: Float, phase: Float): Float =
    if (spec.windy) {
        windward * (10f + 3.6f * sin(cycleAngle(elapsed, turns * 3) + phase) + 1.4f * cos(cycleAngle(elapsed, turns * 5)))
    } else {
        amplitude * sin(cycleAngle(elapsed, turns) + phase)
    }

private inline fun rotate(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    degrees: Float,
    pivot: Offset,
    crossinline block: () -> Unit,
) = scope.rotate(degrees, pivot) { block() }

private val LEAVES = listOf(Color(0xFFE59A4C), Color(0xFF9DB457), Color(0xFFD9694A), Color(0xFFF0C267))
private val SHIMMER = Color(0xFFFFE3B0)
private val SHIMMER_REACH = listOf(12f, 34f, 56f, 78f, 100f)
private val ICE = Color(0xFFB9DDE8)
private val ICICLE = Color(0xFFDDF1F7)
