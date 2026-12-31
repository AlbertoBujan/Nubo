package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.weather.SunPhase
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ── Estaciones ──────────────────────────────────────────────────────────────

/** Flores en primavera y hojas caídas en otoño, al borde del prado. */
internal fun ScenePen.drawGroundcover() {
    if (spec.weather.isSnow || spec.frosted || spec.weather.isFreezing) return
    val colors = when (life.season) {
        Season.SPRING -> FLOWERS
        Season.AUTUMN -> FALLEN
        else -> return
    }
    val random = Random(33)
    repeat(26) { index ->
        val x = random.nextFloat() * width
        val center = Offset(x, groundAt(x) + (2f + random.nextFloat() * 7f) * dp)
        val color = light.tint(colors[index % colors.size])
        if (life.season == Season.SPRING) {
            scope.drawCircle(color, 1.7f * dp, center)
            scope.drawCircle(light.tint(CREAM), 0.6f * dp, center)
        } else {
            scope.drawOval(color, center, Size(4f * dp, 2f * dp))
        }
    }
}

/** Copa sin hojas: ramas que se abren desde el tronco. */
internal fun ScenePen.drawBranches(base: Offset, height: Float) {
    fun point(x: Float, y: Float) = base + Offset(x * height, -y * height)
    for ((x0, y0, x1, y1) in BRANCHES) {
        val thick = height * (if (y0 < 0.45f) 0.055f else 0.032f)
        scope.drawLine(light.ink, point(x0, y0), point(x1, y1), thick.coerceAtLeast(1.1f * dp), StrokeCap.Round)
        if (spec.weather.isSnow || spec.frosted) {
            val lift = Offset(0f, -0.9f * dp)
            scope.drawLine(light.tint(CREAM), point(x0, y0) + lift, point(x1, y1) + lift, 1.2f * dp, StrokeCap.Round)
        }
    }
}

internal fun ScenePen.drawBlossom(base: Offset, height: Float) {
    val random = Random(height.toInt())
    repeat(9) {
        val angle = random.nextFloat() * TWO_PI
        val reach = random.nextFloat() * 0.3f
        val center = base + Offset(cos(angle) * reach * height, -(0.62f + sin(angle) * reach * 0.8f) * height)
        scope.drawCircle(light.tint(FLOWERS[0]), height * 0.035f, center)
    }
}

// ── Playa ───────────────────────────────────────────────────────────────────

/** Media cúpula con gajos. */
private fun ScenePen.drawUmbrella(top: Offset, radius: Float, color: Color, pole: Float) {
    scope.drawLine(light.ink, top, top + Offset(0f, pole * dp), 1.1f * dp, StrokeCap.Round)
    val dome = Path().apply {
        moveTo(top.x - radius * dp, top.y)
        cubicTo(top.x - radius * dp, top.y - radius * 1.1f * dp, top.x + radius * dp, top.y - radius * 1.1f * dp, top.x + radius * dp, top.y)
        close()
    }
    scope.drawPath(dome, light.tint(color))
    val slice = Path().apply {
        moveTo(top.x - radius * 0.35f * dp, top.y)
        quadraticTo(top.x - radius * 0.3f * dp, top.y - radius * 0.7f * dp, top.x, top.y - radius * 0.82f * dp)
        quadraticTo(top.x + radius * 0.3f * dp, top.y - radius * 0.7f * dp, top.x + radius * 0.35f * dp, top.y)
        close()
    }
    scope.drawPath(slice, light.tint(CREAM))
    scope.drawPath(dome, light.ink, style = Stroke(1.2f * dp))
}

/** Sombrillas y toallas, los días de playa. */
internal fun ScenePen.drawParasols() {
    if (!life.beach) return
    for ((index, x) in parasolSpots()) {
        val sand = sandAt(x)
        // La toalla sigue la pendiente: recta pisaba la línea de la hierba.
        scope.drawLine(
            light.tint(TOWELS[index]), sandAt(x - TOWEL_LEFT_DP * dp), sandAt(x + TOWEL_RIGHT_DP * dp),
            TOWEL_THICK_DP * dp, StrokeCap.Round,
        )
        drawUmbrella(sand + Offset(0f, -11f * dp), PARASOL_DP, PARASOLS[index], pole = 11f)
    }
}

/** En mitad de la arena, entre la línea de la orilla y la de la hierba. */
internal fun ScenePen.sandAt(x: Float) = Offset(x, (ridgeAt(SHORE, x) + groundAt(x)) / 2)

/** Qué sombrillas salen, y dónde en píxeles. */
internal fun ScenePen.parasolSpots(): List<Pair<Int, Float>> = buildList {
    // En móviles estrechos se arriman a la orilla, y las que se montarían no salen.
    val spots = listOf(true to 126f, false to 134f, false to 118f)
    val used = mutableListOf<Pair<Boolean, Float>>()
    for ((index, spot) in spots.withIndex()) {
        val (left, wanted) = spot
        // En los pueblos y ciudades mayores ahí ya hay un árbol.
        if (left && spec.landscape.settlement >= Settlement.MEDIUM_VILLAGE) continue
        val reach = min(wanted, limited(wanted + PARASOL_DP) - PARASOL_DP)
        if (reach < 90f || reach - PARASOL_DP < builtReach(left)) continue
        if (used.any { it.first == left && abs(it.second - reach) < 2 * PARASOL_DP - 1f }) continue
        used += left to reach
        add(index to if (left) reach * dp else width - reach * dp)
    }
}

// ── Mar ─────────────────────────────────────────────────────────────────────

/** Camino de luz en el agua, bajo el sol cuando está bajo o bajo la luna. */
internal fun ScenePen.drawGlitter(elapsed: Float) {
    if (spec.weather.overcast || spec.weather.isFog) return
    val spot = lightSpot ?: return
    val night = spec.phase == SunPhase.NIGHT
    if (isBehindFarShore(centerOf(spot))) return
    if (spec.phase == SunPhase.DAY || (night && spec.moon == SceneMoon.NEW)) return
    val color = if (night) CREAM.copy(alpha = 0.5f) else Color(0xFFFFC27C).copy(alpha = 0.75f)
    // Entre las dos orillas: el reflejo no puede caer en tierra.
    val x = (spot.x * width).coerceIn((limited(122f) + 12f) * dp, width - (limited(112f) + 12f) * dp)
    for (step in 0 until 4) {
        val half = (11f - step * 1.5f) * dp
        val shift = ((if (step % 2 == 0) 3f else -3f) + 1.5f * sin(cycleAngle(elapsed, 140) + step)) * dp
        val center = Offset(x + shift, horizon + (SEA_TOP + 6f + step * 7f) * dp)
        scope.drawLine(color, center - Offset(half, 0f), center + Offset(half, 0f), 2.4f * dp, StrokeCap.Round)
    }
}

/** Centro del pesquero, en dp: fuera de la orilla y de los muelles. */
internal fun ScenePen.fishingX() = maxOf(limited(122f) + 17f, leftQuayEnd() + FISHING_HALF_DP + 1f)

/** Lo que mide el casco a cada lado. */
internal const val FISHING_HALF_DP = 11f

/** Pesquero con su farol, faenando antes de que amanezca. */
internal fun ScenePen.drawFishingBoat(elapsed: Float) {
    val base = Offset(fishingX() * dp, horizon + (SEA_TOP + 10f + 1.1f * sin(cycleAngle(elapsed, 100))) * dp)
    scope.drawCircle(LAMP.copy(alpha = 0.22f), 9f * dp, base + Offset(2f * dp, -11f * dp))
    scope.drawLine(light.ink, base + Offset(2f * dp, -3f * dp), base + Offset(2f * dp, -12f * dp), 1.3f * dp)
    box(base, -6f, -8f, 6f, 6f, CREAM)
    shape(poly(base, -10f, -3f, 11f, -4.5f, 7f, 3f, -7f, 3f), Color(0xFF4F8FB0))
    scope.drawCircle(LAMP, 1.9f * dp, base + Offset(2f * dp, -12f * dp))
    scope.drawLine(LAMP.copy(alpha = 0.5f), base + Offset(-3f * dp, 7f * dp), base + Offset(6f * dp, 7f * dp), 1.6f * dp, StrokeCap.Round)
}

// ── Nochevieja ────────────────────────────────────────────────────────

/** Fuegos de Nochevieja, detrás de los tejados y a los lados para no tapar el texto. */
internal fun ScenePen.drawFireworks(elapsed: Float) {
    repeat(5) { launcher ->
        val turn = elapsed / BURST_SECONDS + launcher * 0.21f
        val t = turn.mod(1f)
        // El número de estallido da la vuelta con el reloj: el último ya es el primero.
        val burstNumber = turn.toInt().mod((SCENE_CYCLE_SECONDS / BURST_SECONDS).toInt())
        val random = Random(launcher * 97 + burstNumber * 13)
        val side = if (launcher % 2 == 0) 0.06f + random.nextFloat() * 0.24f else 0.70f + random.nextFloat() * 0.24f
        val center = fromTop(side, 8f + random.nextFloat() * 120f)
        val color = FIREWORKS[random.nextInt(FIREWORKS.size)]

        if (t < 0.25f) {
            // La subida, desde los tejados.
            val from = Offset(center.x, horizon - 40 * dp)
            val head = from + (center - from) * (t / 0.25f)
            scope.drawLine(CREAM.copy(alpha = 0.8f), head, head + Offset(0f, 9f * dp), 1.6f * dp, StrokeCap.Round)
            return@repeat
        }
        val burst = (t - 0.25f) / 0.75f
        val spread = 1f - (1f - burst) * (1f - burst)
        val radius = (34f + random.nextFloat() * 22f) * spread * dp
        val fade = (1f - burst) * (1f - burst * 0.3f)
        val fall = Offset(0f, 12f * burst * burst * dp)
        val sparks = 14
        for (spark in 0 until sparks) {
            val angle = TWO_PI * spark / sparks
            val direction = Offset(cos(angle), sin(angle))
            val tip = center + direction * radius + fall
            scope.drawLine(color.copy(alpha = fade), center + direction * (radius * min(0.92f, 0.45f + burst * 0.5f)) + fall, tip, 2f * dp, StrokeCap.Round)
            if (spark % 2 == 0) scope.drawCircle(CREAM.copy(alpha = fade), 1.4f * dp, center + direction * (radius * 0.5f) + fall)
        }
    }
}

// ── Paleta y medidas ────────────────────────────────────────────────────────

/** El ciclo del reloj es múltiplo, para que no corten un estallido al reiniciarse. */
private const val BURST_SECONDS = 2.5f

/** Radio de una sombrilla. */
private const val PARASOL_DP = 8f
internal const val TOWEL_LEFT_DP = 7f
internal const val TOWEL_RIGHT_DP = 5f
internal const val TOWEL_THICK_DP = 2.4f

private val FLOWERS = listOf(Color(0xFFF2A0B5), Color(0xFFFFE08A), Color(0xFFF7F1E4), Color(0xFFB79BDD))
private val FALLEN = listOf(Color(0xFFD9833F), Color(0xFFB9572F), Color(0xFFE8B355))
private val PARASOLS = listOf(Color(0xFFE8776A), Color(0xFF6FB3D0), Color(0xFFF0C267))
/** Ninguna amarilla: no se distinguiría de la arena. */
private val TOWELS = listOf(Color(0xFF6FB3D0), Color(0xFFE8776A), Color(0xFF4FA39A))
private val FIREWORKS = listOf(Color(0xFFFF6B5E), Color(0xFFFFD15C), Color(0xFF6FD08C), Color(0xFF6FB8FF), Color(0xFFE79BE0))

/** Ramas: de dónde a dónde, en fracción de la altura del árbol. */
private class Branch(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    operator fun component1() = x0
    operator fun component2() = y0
    operator fun component3() = x1
    operator fun component4() = y1
}

private val BRANCHES = listOf(
    Branch(0f, 0.36f, -0.22f, 0.66f), Branch(0f, 0.40f, 0.21f, 0.68f), Branch(0f, 0.45f, 0.02f, 0.92f),
    Branch(-0.13f, 0.54f, -0.30f, 0.60f), Branch(-0.15f, 0.57f, -0.13f, 0.80f),
    Branch(0.12f, 0.56f, 0.31f, 0.60f), Branch(0.14f, 0.59f, 0.14f, 0.82f),
    Branch(0.01f, 0.64f, -0.09f, 0.84f), Branch(0.01f, 0.68f, 0.10f, 0.88f),
)
