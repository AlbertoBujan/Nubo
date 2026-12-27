package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Gente, coches y playa: lo que cambia con la hora. */
internal fun ScenePen.drawStreetLife(elapsed: Float) {
    if (life.beach) drawParasols()
    if (life.people && spec.landscape.settlement != Settlement.WILD) drawPeople(elapsed)
    if (hasRoad) drawCars(elapsed)
}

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
        val center = Offset(x, groundAt(x) + ((if (hasRoad) 12f else 2f) + random.nextFloat() * 7f) * dp)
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

// ── Calle ───────────────────────────────────────────────────────────────────

private val ScenePen.hasRoad
    get() = when (spec.landscape.settlement) {
        Settlement.METROPOLIS, Settlement.CITY, Settlement.TOWN -> true
        else -> false
    }

/** Carretera al pie de los edificios. */
internal fun ScenePen.drawRoad() {
    if (!hasRoad) return
    val road = ridge(ground.map { it + ROAD_DP })
    scope.drawPath(road, light.ink, style = Stroke(8f * dp))
    scope.drawPath(road, light.tint(ASPHALT), style = Stroke(5.6f * dp))
}

private fun ScenePen.drawCars(elapsed: Float) {
    repeat(life.traffic) { index ->
        val toRight = index % 2 == 0
        val passes = 22 + index * 5
        val travel = (index * 0.37f + elapsed / SCENE_CYCLE_SECONDS * passes).mod(1f)
        val along = travel * 1.3f - 0.15f
        val x = (if (toRight) along else 1f - along) * width
        val base = Offset(x, groundAt(x) + (ROAD_DP + 1.6f) * dp)
        val front = if (toRight) 1f else -1f

        if (light.lampsOn) {
            val lamp = base + Offset(front * 7.5f * dp, -3f * dp)
            scope.drawPath(
                poly(lamp, 0f, -1f, front * 24f, -5f, front * 24f, 4f, 0f, 1f),
                Brush.horizontalGradient(
                    listOf(LAMP.copy(alpha = 0.55f), Color.Transparent),
                    startX = lamp.x, endX = lamp.x + front * 24f * dp,
                ),
            )
        }
        shape(poly(base, -4.5f, -5f, -2.6f, -8.6f, 3f, -8.6f, 5f, -5f), if (light.lampsOn) LAMP else CREAM)
        scope.drawRoundRect(light.ink, base + Offset(-8.6f * dp, -6.2f * dp), Size(17.2f * dp, 6f * dp), CornerRadius(2.4f * dp))
        scope.drawRoundRect(light.tint(CARS[index % CARS.size]), base + Offset(-7.4f * dp, -5f * dp), Size(14.8f * dp, 3.8f * dp), CornerRadius(1.6f * dp))
        for (wheel in listOf(-4.4f, 4.4f)) scope.drawCircle(light.ink, 1.9f * dp, base + Offset(wheel * dp, -0.3f * dp))
        if (light.lampsOn) {
            scope.drawCircle(TAIL_LIGHT, 1.1f * dp, base + Offset(-front * 7.4f * dp, -3.2f * dp))
        }
    }
}

/** Paseantes, con paraguas si llueve. */
private fun ScenePen.drawPeople(elapsed: Float) {
    val wet = spec.weather.fall != null && !spec.weather.isSnow
    for ((index, walker) in WALKERS.withIndex()) {
        val end = walker.to
        if (!fits(end + 5f)) continue
        // Van y vuelven: una onda en triángulo, con vueltas enteras por ciclo.
        val t = (elapsed / SCENE_CYCLE_SECONDS * walker.trips + index * 0.3f).mod(1f)
        val reach = walker.from + (end - walker.from) * (1f - abs(2f * t - 1f))
        val x = if (walker.left) reach * dp else width - reach * dp
        val step = sin(cycleAngle(elapsed, 900) + index)
        val base = Offset(x, groundAt(x) + (if (hasRoad) 3f else 9.5f) * dp)
        val foot = 1.5f * step
        scope.drawLine(light.ink, base + Offset(0f, -4f * dp), base + Offset(foot * dp, 0f), 1.4f * dp, StrokeCap.Round)
        scope.drawLine(light.ink, base + Offset(0f, -4f * dp), base + Offset(-foot * dp, 0f), 1.4f * dp, StrokeCap.Round)
        scope.drawLine(light.ink, base + Offset(0f, -8.4f * dp), base + Offset(0f, -4f * dp), 4.4f * dp, StrokeCap.Round)
        scope.drawLine(light.tint(walker.coat), base + Offset(0f, -8.2f * dp), base + Offset(0f, -4.2f * dp), 2.8f * dp, StrokeCap.Round)
        scope.drawCircle(light.ink, 2.4f * dp, base + Offset(0f, -12f * dp))
        scope.drawCircle(light.tint(SKIN), 1.6f * dp, base + Offset(0f, -12f * dp))
        if (wet) drawUmbrella(base + Offset(0f, -14.5f * dp), 6.5f, walker.umbrella, pole = 6f)
    }
}

/** Media cúpula con gajos: vale de paraguas y de sombrilla. */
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

private fun ScenePen.drawParasols() {
    // En móviles estrechos se arriman a la orilla, y las que se montarían no salen.
    val spots = listOf(true to 126f, false to 134f, false to 118f)
    val used = mutableListOf<Pair<Boolean, Float>>()
    for ((index, spot) in spots.withIndex()) {
        val (left, wanted) = spot
        val reach = min(wanted, limited(wanted + PARASOL_DP) - PARASOL_DP)
        if (reach < 90f || used.any { it.first == left && abs(it.second - reach) < 2 * PARASOL_DP - 1f }) continue
        used += left to reach
        val x = if (left) reach * dp else width - reach * dp
        val sand = Offset(x, groundAt(x) - 1f * dp)
        scope.drawLine(light.tint(TOWELS[index]), sand + Offset(-7f * dp, 0.5f * dp), sand + Offset(5f * dp, 0.5f * dp), 2.4f * dp, StrokeCap.Round)
        drawUmbrella(sand + Offset(0f, -11f * dp), PARASOL_DP, PARASOLS[index], pole = 11f)
    }
}

// ── Mar ─────────────────────────────────────────────────────────────────────

/** Camino de luz en el agua, bajo el sol cuando está bajo o bajo la luna. */
internal fun ScenePen.drawGlitter(elapsed: Float) {
    if (spec.weather.overcast || spec.weather.isFog) return
    val spot = lightSpot ?: return
    val night = spec.phase == SunPhase.NIGHT
    if (spec.phase == SunPhase.DAY || spot.alpha < 0.9f || (night && spec.moon == SceneMoon.NEW)) return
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

/** Pesquero con su farol, faenando antes de que amanezca. */
internal fun ScenePen.drawFishingBoat(elapsed: Float) {
    val base = Offset((limited(122f) + 17f) * dp, horizon + (SEA_TOP + 10f + 1.1f * sin(cycleAngle(elapsed, 100))) * dp)
    scope.drawCircle(LAMP.copy(alpha = 0.22f), 9f * dp, base + Offset(2f * dp, -11f * dp))
    scope.drawLine(light.ink, base + Offset(2f * dp, -3f * dp), base + Offset(2f * dp, -12f * dp), 1.3f * dp)
    box(base, -6f, -8f, 6f, 6f, CREAM)
    shape(poly(base, -10f, -3f, 11f, -4.5f, 7f, 3f, -7f, 3f), Color(0xFF4F8FB0))
    scope.drawCircle(LAMP, 1.9f * dp, base + Offset(2f * dp, -12f * dp))
    scope.drawLine(LAMP.copy(alpha = 0.5f), base + Offset(-3f * dp, 7f * dp), base + Offset(6f * dp, 7f * dp), 1.6f * dp, StrokeCap.Round)
}

// ── Nochevieja ────────────────────────────────────────────────────────

/** Fuegos de Nochevieja, a los lados y en lo alto para no tapar el texto. */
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

/** Trayecto de un paseante, en dp desde su borde. */
private class Walker(
    val left: Boolean,
    val from: Float,
    val to: Float,
    val trips: Int,
    val coat: Color,
    val umbrella: Color,
)

private val WALKERS = listOf(
    Walker(true, 10f, 84f, 11, Color(0xFFD9604F), Color(0xFFF0BE72)),
    Walker(false, 30f, 108f, 9, Color(0xFF4FA3A0), Color(0xFFE8776A)),
    Walker(true, 48f, 116f, 8, Color(0xFFF0C267), Color(0xFF7C8FC0)),
)

/** A cuántos dp por debajo del borde del prado va el centro de la carretera. */
private const val ROAD_DP = 6.5f

/** El ciclo del reloj es múltiplo, para que no corten un estallido al reiniciarse. */
private const val BURST_SECONDS = 2.5f

/** Radio de una sombrilla. */
private const val PARASOL_DP = 8f

private val ASPHALT = Color(0xFF6C7488)
private val SKIN = Color(0xFFE8B48E)
private val TAIL_LIGHT = Color(0xFFFF6B5E)
private val CARS = listOf(Color(0xFFE8776A), Color(0xFF6FB3D0), Color(0xFFF0C267))
private val FLOWERS = listOf(Color(0xFFF2A0B5), Color(0xFFFFE08A), Color(0xFFF7F1E4), Color(0xFFB79BDD))
private val FALLEN = listOf(Color(0xFFD9833F), Color(0xFFB9572F), Color(0xFFE8B355))
private val PARASOLS = listOf(Color(0xFFE8776A), Color(0xFF6FB3D0), Color(0xFFF0C267))
private val TOWELS = listOf(Color(0xFF6FB3D0), Color(0xFFF0C267), Color(0xFFE8776A))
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
