package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import com.nubo.nubo.domain.landscape.Settlement
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

// El paso de los edificios al prado: sin esto las fachadas acababan en una recta sobre la hierba.

/** Una fachada de delante: centro, ancho y lo que baja su pie, en dp desde el borde. */
internal class Front(
    val x: Float,
    val w: Float,
    val sink: Float,
    val art: SceneArt? = null,
    /** Cuánto se ensancha el dibujo. */
    val stretch: Float = 1f,
)

/** Sombra que apoya cada fachada en la hierba. Va antes que los edificios. */
internal fun ScenePen.drawFootShadows() {
    val shade = if (spec.weather.isSnow) SNOW_FOOT_SHADE else FOOT_SHADE
    for ((left, front) in allFronts()) {
        val foot = footOf(left, front)
        val size = Size((front.w + 9f) * dp, 8f * dp)
        scope.drawOval(light.tint(shade).copy(alpha = 0.28f), foot - Offset(size.width / 2, size.height * 0.45f), size)
    }
}

/** Piedras bajo las puertas, hiedra en alguna esquina y matas que tapan el pie. Va delante de los edificios. */
internal fun ScenePen.drawFoot() {
    for ((left, front) in allFronts()) front.art?.let { art ->
        drawSteppingStones(Offset(doorOf(left, front, art), footOf(left, front).y), spec.randomFor(seedOf(left, front)))
    }
    for (plant in footPlants()) drawPlant(plant.art, plant.base, plant.mirrored)
}

/** Una mata o hiedra ya colocada; [base] es su pie, en píxeles. */
internal class FootPlant(val art: SceneDecor, val base: Offset, val mirrored: Boolean, val front: Front, val bush: Boolean)

internal fun ScenePen.footPlants(): List<FootPlant> = buildList {
    for (left in listOf(true, false)) {
        val fronts = frontsOf(left)
        val doors = fronts.mapNotNull { front -> front.art?.let { doorOf(left, front, it) to stepReach(front, it) } }
        val taken = mutableListOf<Float>()
        for (front in fronts) {
            val art = front.art ?: continue
            // Un sorteo por fachada: que quepan menos no cambia las demás.
            val random = spec.randomFor(seedOf(left, front) + 1000)
            val foot = footOf(left, front)
            for (side in listOf(-1, 1)) {
                val climbs = random.nextFloat() < IVY_SHARE
                val ivy = IVIES.random(random)
                val grows = random.nextFloat() < BUSH_SHARE
                val pick = random.nextFloat()
                val mirrored = random.nextBoolean()
                val corner = foot.x + side * front.w / 2 * dp
                // Si otra casa más adelantada tapa la esquina, la planta quedaría colgada en su pared.
                if (fronts.any { it.sink > front.sink && abs(footOf(left, it).x - corner) < it.w / 2 * dp }) continue
                if (climbs && ivy.solidHeight / ART_UNITS_PER_DP < art.heightDp * 0.6f) {
                    add(FootPlant(ivy, Offset(corner - side * 1.6f * dp, foot.y), mirrored = side > 0, front, bush = false))
                }
                // Hasta el escalón más cercano, propio o del vecino: no se tapa.
                val room = doors.minOf { (door, step) -> abs(corner - door) / dp - step }
                val fitting = town.catalog.bushes.filter { it.solidWidth / ART_UNITS_PER_DP / 2 <= room }
                // Dos fachadas pegadas comparten esquina: con una mata basta.
                if (!grows || fitting.isEmpty() || taken.any { abs(it - corner) < 6f * dp }) continue
                taken += corner
                // Con letra grande el edificio ya llega al título: la mata no baja más que él.
                val y = min(foot.y + BUSH_SINK_DP * dp, maxOf(foot.y, horizon + TEXT_FREE_DP * dp))
                add(FootPlant(fitting[(pick * fitting.size).toInt()], Offset(corner, y), mirrored, front, bush = true))
            }
        }
    }
}

private fun seedOf(left: Boolean, front: Front) = 100 + front.x.toInt() * 2 + if (left) 1 else 0

/** Centro de la puerta en píxeles. */
internal fun ScenePen.doorOf(left: Boolean, front: Front, art: SceneArt) =
    footOf(left, front).x + (art.doorX - art.centerX) / ART_UNITS_PER_DP * front.stretch * dp

/** Del centro de la puerta al borde de su escalón, en dp. */
internal fun ScenePen.stepReach(front: Front, art: SceneArt) =
    (art.doorWidth + streetOf(spec.landscape.settlement).overhang) / 2 / ART_UNITS_PER_DP * front.stretch

/** Penachos y ondas de hierba entre las casas y las tarjetas. */
internal fun ScenePen.drawMeadowTexture() {
    // Sin tinta y desvanecidas antes del título: con un borde nítido parecían otra curva de la gráfica.
    if (!spec.weather.isSnow) for (swell in SWELLS) {
        scope.drawPath(
            land(ridge(swell)),
            Brush.verticalGradient(
                listOf(light.tint(FOOT_SHADE).copy(alpha = 0.2f), Color.Transparent),
                startY = horizon + swell.min() * dp,
                endY = horizon + SWELL_FADE_DP * dp,
            ),
        )
    }
    if (spec.weather.isSnow || spec.frosted) return
    val random = spec.randomFor(8)
    repeat(TUFTS) {
        val x = random.nextFloat() * width
        val from = groundAt(x) + FOOT_BELOW_GROUND_DP * dp
        val to = horizon + TEXT_FREE_DP * dp
        val y = from + (to - from) * random.nextFloat()
        val size = (2f + 1.6f * random.nextFloat()) * dp
        if (to <= from) return@repeat
        val color = light.tint(if (it % 3 == 0) TUFT_LIGHT else FOOT_SHADE).copy(alpha = 0.55f)
        for (blade in -1..1) {
            scope.drawLine(color, Offset(x, y), Offset(x + blade * size * 0.7f, y - size * (1f - 0.25f * abs(blade))), 0.9f * dp, StrokeCap.Round)
        }
    }
}

/** Tres losas que bajan de la puerta y se pierden en la hierba. */
private fun ScenePen.drawSteppingStones(door: Offset, random: Random) {
    val turn = (random.nextFloat() - 0.5f) * 5f
    if (spec.weather.isSnow) return
    for (step in 0 until 3) {
        val y = door.y + (2.2f + step * 2.7f) * dp
        if (y > horizon + TEXT_FREE_DP * dp) return
        val size = Size((7.5f - step * 1.3f) * dp, (2.2f - step * 0.25f) * dp)
        val center = Offset(door.x + turn * step * step * 0.4f * dp + (if (step % 2 == 0) 0.7f else -0.9f) * dp, y)
        scope.drawOval(light.tint(PAVING).copy(alpha = 0.85f - step * 0.2f), center - Offset(size.width / 2, size.height / 2), size)
    }
}

private fun ScenePen.allFronts() = listOf(true, false).flatMap { left -> frontsOf(left).map { left to it } }

/** Dónde toca la hierba una fachada: algo más abajo que la puerta, porque el terreno es irregular. */
internal fun ScenePen.footOf(left: Boolean, front: Front) = ground(left, front.x, front.sink + WALL_BELOW_DOOR_DP)

private fun ScenePen.drawPlant(plant: SceneDecor, base: Offset, mirrored: Boolean) {
    val unit = dp / ART_UNITS_PER_DP
    drawDecor(plant, base, if (mirrored) -unit else unit, unit)
}

private val IVIES by lazy { listOf(HIEDRA_1, HIEDRA_2, HIEDRA_3) }

private const val IVY_SHARE = 0.16f
private const val BUSH_SHARE = 0.72f

/** Lo que la fachada baja de la puerta en los dibujos. */
private const val WALL_BELOW_DOOR_DP = 6f
private const val FOOT_BELOW_GROUND_DP = 17f
private const val BUSH_SINK_DP = 1.6f

/** Del horizonte al título «Próximas horas», menos un margen. */
internal const val TEXT_FREE_DP = 9f
private const val TUFTS = 34
private const val SWELL_FADE_DP = 30f
private val SWELLS = listOf(listOf(-9f, -1f, 9f, 16f, 20f), listOf(22f, 18f, 12f, 3f, -7f))

private val FOOT_SHADE = Color(0xFF3F6B45)
private val SNOW_FOOT_SHADE = Color(0xFF45647F)
private val TUFT_LIGHT = Color(0xFFC3D48A)
private val PAVING = Color(0xFFD9CBA6)
