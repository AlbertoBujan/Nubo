package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Lo construido, que no se mueve: se dibuja una vez junto al terreno. */
internal fun ScenePen.drawBuildings() {
    val coast = spec.landscape.terrain == Terrain.COAST
    when (spec.landscape.settlement) {
        Settlement.METROPOLIS -> {
            drawSkyline()
            drawBlocks(METROPOLIS_LEFT, METROPOLIS_RIGHT, coast = false)
            if (fits(118f)) drawCrane(ground(true, 104f))
        }
        Settlement.CITY -> drawBlocks(CITY_LEFT, CITY_RIGHT, coast)
        Settlement.TOWN -> {
            if (fits(76f)) drawChurch(ground(true, 66f))
            drawBlocks(TOWN_LEFT, TOWN_RIGHT, coast)
            for ((left, chimney) in TOWN_CHIMNEYS) {
                if (fits(chimney.reach)) box(ground(left, chimney.x), 2.6f, -chimney.h - 16f, 5f, 10f, STONE)
            }
        }
        Settlement.VILLAGE -> {
            if (fits(70f)) drawChurch(ground(true, 60f))
            drawHouse(ground(true, 24f), 30f, 19f, WALLS[0], coast, VILLAGE_LAMPS[0])
            if (fits(110f)) drawHouse(ground(true, 93f), 27f, 16f, WALLS[1], coast, VILLAGE_LAMPS[1])
            if (fits(93f)) drawHouse(ground(false, 76f), 28f, 17f, WALLS[2], coast, VILLAGE_LAMPS[2])
            drawHouse(ground(false, 36f), 33f, 20f, WALLS[3], coast, VILLAGE_LAMPS[3])
        }
        Settlement.SMALL_HAMLET -> {
            drawHouses(SMALL_HAMLET_HOUSES, coast)
            drawShed(ground(true, 50f))
        }
        Settlement.MEDIUM_HAMLET -> {
            drawVegetablePatch(ground(true, 14f))
            drawHouses(MEDIUM_HAMLET_HOUSES, coast)
        }
        Settlement.LARGE_HAMLET -> {
            drawChapel(ground(true, 47f))
            drawHouses(LARGE_HAMLET_HOUSES, coast)
        }
        Settlement.MEDIUM_VILLAGE -> {
            drawChurch(ground(true, 46f))
            drawHouses(MEDIUM_VILLAGE_HOUSES, coast)
        }
        Settlement.LARGE_VILLAGE -> {
            drawHouses(LARGE_VILLAGE_HOUSES, coast)
            drawTownHall(ground(true, 44f))
        }
        Settlement.MEDIUM_CITY -> drawBlocks(MEDIUM_CITY_LEFT, MEDIUM_CITY_RIGHT, coast)
        Settlement.WILD -> if (coast) {
            drawLighthouse()
        } else {
            drawCairn(ground(true, 41f))
            if (fits(99f)) drawTent(ground(false, 82f))
        }
    }
}

/** Lo que se mece, humea o flota; se repinta con el reloj. */
internal fun ScenePen.drawForeground(elapsed: Float) {
    val terrain = spec.landscape.terrain
    if (terrain == Terrain.COAST) {
        drawWaves(elapsed)
        drawGlitter(elapsed)
        if (life.fishing && fits(100f)) drawFishingBoat(elapsed)
        // El velero va entre el texto y la orilla: si no hay hueco, no sale.
        if (fits(width / dp * 0.295f + 14f)) drawSailboat(elapsed)
    }
    when (spec.landscape.settlement) {
        Settlement.METROPOLIS -> drawBeacons(elapsed)
        Settlement.TOWN -> {
            for ((left, chimney) in TOWN_CHIMNEYS) {
                if (!fits(chimney.reach)) continue
                drawSmoke(ground(left, chimney.x) + Offset(5 * dp, (-chimney.h - 18f) * dp), elapsed, if (left) 0.1f else 0.5f)
            }
            if (fits(120f)) drawTree(ground(true, 112f), 24f, elapsed, 0.4f)
            if (fits(112f)) drawTree(ground(false, 104f), 28f, elapsed, 1.7f)
        }
        Settlement.CITY -> {
            if (fits(112f)) drawTree(ground(true, 104f), 25f, elapsed, 0f)
            if (fits(112f)) drawTree(ground(false, 104f), 22f, elapsed, 1.4f)
        }
        Settlement.VILLAGE -> {
            drawSmoke(ground(true, 24f) + Offset(8 * dp, -37 * dp), elapsed, 0f)
            drawSmoke(ground(false, 36f) + Offset(8 * dp, -39 * dp), elapsed, 0.4f)
            // Las otras dos chimeneas, solo cuando aprieta el frío.
            if (life.smoke >= 2 && fits(110f)) drawSmoke(ground(true, 93f) + Offset(7 * dp, -34 * dp), elapsed, 0.7f)
            if (life.smoke >= 3 && fits(93f)) drawSmoke(ground(false, 76f) + Offset(7 * dp, -35 * dp), elapsed, 0.2f)
            drawTree(ground(false, 11f), 32f, elapsed, 0.6f)
            if (fits(120f)) drawTree(ground(true, 114f), 20f, elapsed, 2f)
        }
        Settlement.SMALL_HAMLET -> {
            drawChimneySmoke(SMALL_HAMLET_HOUSES, elapsed)
            drawTree(ground(false, 20f), 34f, elapsed, 0.6f)
            drawTree(ground(false, 46f), 25f, elapsed, 1.9f)
            if (fits(92f)) drawTree(ground(true, 82f), 22f, elapsed, 1.2f)
        }
        Settlement.MEDIUM_HAMLET -> {
            drawChimneySmoke(MEDIUM_HAMLET_HOUSES, elapsed)
            if (fits(76f)) drawTree(ground(false, 66f), 28f, elapsed, 0.6f)
            if (fits(92f)) drawTree(ground(true, 82f), 22f, elapsed, 2f)
        }
        Settlement.LARGE_HAMLET -> {
            drawChimneySmoke(LARGE_HAMLET_HOUSES, elapsed)
            drawTree(ground(false, 9f), 28f, elapsed, 0.6f)
            if (fits(90f)) drawTree(ground(true, 78f), 24f, elapsed, 2f)
        }
        Settlement.MEDIUM_VILLAGE -> {
            drawChimneySmoke(MEDIUM_VILLAGE_HOUSES, elapsed)
            if (fits(106f)) drawTree(ground(true, 98f), 24f, elapsed, 2f)
            if (fits(104f)) drawTree(ground(false, 95f), 26f, elapsed, 0.6f)
        }
        Settlement.LARGE_VILLAGE -> {
            drawChimneySmoke(LARGE_VILLAGE_HOUSES, elapsed)
            if (fits(118f)) drawTree(ground(true, 111f), 22f, elapsed, 2f)
            if (fits(104f)) drawTree(ground(false, 93f), 26f, elapsed, 0.6f)
        }
        Settlement.MEDIUM_CITY -> {
            if (fits(120f)) drawTree(ground(true, 111f), 24f, elapsed, 0.8f)
            if (fits(120f)) drawTree(ground(false, 109f), 26f, elapsed, 2.1f)
        }
        Settlement.WILD -> when (terrain) {
            Terrain.COAST -> {
                if (light.lampsOn) drawBeam(elapsed)
                drawPine(ground(false, 40f), 40f, elapsed, 0f)
                drawPine(ground(false, 16f), 31f, elapsed, 1.1f)
            }
            Terrain.MOUNTAIN -> {
                drawPine(ground(false, 41f), 46f, elapsed, 0f)
                drawPine(ground(false, 14f), 34f, elapsed, 1.1f)
                if (fits(94f)) drawPine(ground(true, 86f), 27f, elapsed, 2.3f)
            }
            Terrain.INLAND -> {
                if (fits(104f)) drawRoundTree(ground(true, 88f), 40f, elapsed, 0f)
                drawRoundTree(ground(false, 30f), 58f, elapsed, 1.1f)
            }
        }
    }
}

private fun ScenePen.drawTree(base: Offset, height: Float, elapsed: Float, phase: Float) =
    // En la montaña, pinos; donde hay estaciones que ver, árboles de hoja.
    if (spec.landscape.terrain != Terrain.MOUNTAIN) {
        drawRoundTree(base, height, elapsed, phase)
    } else {
        drawPine(base, height, elapsed, phase)
    }

private val ScenePen.snowy get() = spec.weather.isSnow

// ── Ciudad ──────────────────────────────────────────────────────────────────

/** Un edificio: a qué distancia del borde va su centro y cuánto mide, en dp. */
private class Block(
    val x: Float,
    val w: Float,
    val h: Float,
    val color: Color,
    val roof: Roof,
    /** Fachada de cristal: bandas de ventanas en vez de huecos. */
    val glass: Boolean = false,
) {
    val reach get() = x + w / 2
}

private enum class Roof { FLAT, GABLE, TANK, DOME, SPIRE, SLANT, STEP }

private fun ScenePen.drawBlocks(left: List<Block>, right: List<Block>, coast: Boolean) {
    left.forEachIndexed { i, block ->
        if (fits(block.reach)) drawBlock(ground(true, block.x), block, coast, i)
    }
    right.forEachIndexed { i, block ->
        if (fits(block.reach)) drawBlock(ground(false, block.x), block, coast, i + 9)
    }
}

/** Segunda fila de torres, sin tinta y con el color del cielo: da profundidad. */
private fun ScenePen.drawSkyline() {
    for ((x, w, h) in SKYLINE) {
        if (!fits(x + w / 2)) continue
        for (left in listOf(true, false)) {
            val base = ground(left, x)
            val color = lerp(light.sky.last(), light.ink, 0.38f)
            scope.drawRect(color, base + Offset(-w / 2 * dp, -h * dp), Size(w * dp, (h + 6f) * dp))
            if (!light.lampsOn) continue
            val random = Random(x.toInt() + if (left) 0 else 50)
            var y = -h + 6f
            while (y < -30f) {
                val seed = random.nextFloat()
                val across = random.nextFloat() - 0.5f
                if (seed * 200 < life.lights) {
                    scope.drawCircle(LAMP.copy(alpha = 0.7f), 1f * dp, base + Offset(across * (w - 6f) * dp, y * dp))
                }
                y += 6f
            }
        }
    }
}

private fun ScenePen.drawCrane(base: Offset) {
    val mast = 74f
    scope.drawLine(light.ink, base, base + Offset(0f, -mast * dp), 4.4f * dp)
    scope.drawLine(light.tint(CRANE), base, base + Offset(0f, -mast * dp), 2.2f * dp)
    val arm = -mast + 6f
    scope.drawLine(light.ink, base + Offset(-22 * dp, arm * dp), base + Offset(13 * dp, arm * dp), 4.4f * dp)
    scope.drawLine(light.tint(CRANE), base + Offset(-22 * dp, arm * dp), base + Offset(13 * dp, arm * dp), 2.2f * dp)
    scope.drawLine(light.ink, base + Offset(0f, (-mast - 5f) * dp), base + Offset(-20 * dp, arm * dp), 1f * dp)
    scope.drawLine(light.ink, base + Offset(-17 * dp, arm * dp), base + Offset(-17 * dp, (arm + 15f) * dp), 1f * dp)
    box(base, 8f, arm, 6f, 5f, STONE_SHADE)
}

/** Luces rojas de las antenas, que laten. */
private fun ScenePen.drawBeacons(elapsed: Float) {
    fun beacons(blocks: List<Block>, left: Boolean) = blocks.forEachIndexed { i, block ->
        if (block.roof != Roof.SPIRE || !fits(block.reach)) return@forEachIndexed
        val tip = ground(left, block.x) + Offset(0f, (-block.h - SPIRE_DP) * dp)
        val pulse = 0.5f + 0.5f * sin(cycleAngle(elapsed, 200) + i)
        scope.drawCircle(BEACON.copy(alpha = 0.35f * pulse), 5f * dp, tip)
        scope.drawCircle(BEACON.copy(alpha = 0.45f + 0.55f * pulse), 1.9f * dp, tip)
    }
    beacons(METROPOLIS_LEFT, true)
    beacons(METROPOLIS_RIGHT, false)
}

private fun ScenePen.drawBlock(base: Offset, block: Block, coast: Boolean, seed: Int) {
    val half = block.w / 2
    val h = block.h
    when (block.roof) {
        Roof.GABLE -> shape(poly(base, -half - 1.5f, -h, 0f, -h - 13f, half + 1.5f, -h), roofColor())
        Roof.SPIRE -> {
            scope.drawLine(light.ink, base + Offset(0f, -h * dp), base + Offset(0f, (-h - SPIRE_DP) * dp), 1.8f * dp, StrokeCap.Round)
            box(base, -half * 0.5f, -h - 6f, half, 7f, block.color)
        }
        Roof.SLANT -> shape(poly(base, -half, -h, half, -h - 14f, half, -h), block.color)
        Roof.STEP -> box(base, -half * 0.6f, -h - 9f, half * 1.2f, 10f, block.color)
        Roof.TANK -> {
            box(base, -5f, -h - 10f, 10f, 8f, STONE_SHADE)
            box(base, -3f, -h - 3f, 6f, 3f, STONE_SHADE)
        }
        Roof.DOME -> {
            scope.drawCircle(light.tint(TEAL), half * 0.62f * dp, base + Offset(0f, -h * dp))
            scope.drawCircle(light.ink, half * 0.62f * dp, base + Offset(0f, -h * dp), style = outline)
        }
        Roof.FLAT -> Unit
    }
    box(base, -half, -h, block.w, h + 6f, block.color)
    box(base, -half, -h, block.w * 0.24f, h + 6f, lerpInk(block.color), inked = false)
    if (block.roof != Roof.GABLE && block.roof != Roof.SLANT) box(base, -half - 1.5f, -h - 1f, block.w + 3f, 4f, if (snowy) CREAM else block.color)
    scope.drawRect(light.ink, base + Offset(-half * dp, -h * dp), Size(block.w * dp, (h + 6f) * dp), style = outline)
    if (block.roof == Roof.SLANT && snowy) {
        scope.drawLine(light.tint(CREAM), base + Offset(-half * dp, -h * dp), base + Offset(half * dp, (-h - 14f) * dp), 3f * dp, StrokeCap.Round)
    }
    drawIcicles(base, -half, half, if (block.roof == Roof.GABLE) -h + 0.5f else -h + 3.5f)

    val random = Random(seed)
    if (block.glass) {
        var y = -h + 8f
        while (y < -7f) {
            // Cada planta, en dos tramos: con luz unos sí y otros no.
            val split = 0.35f + random.nextFloat() * 0.3f
            val inner = block.w - 6f
            window(base, -half + 3f, y, inner * split - 1f, 3.4f, lit(random.nextFloat()))
            window(base, -half + 3f + inner * split, y, inner * (1 - split), 3.4f, lit(random.nextFloat()))
            y += 6.6f
        }
        return
    }
    val columns = (block.w / 8f).toInt()
    val step = block.w / columns
    var y = -h + 8f
    while (y < -9f) {
        for (column in 0 until columns) {
            val x = -half + step * (column + 0.5f)
            // En la costa, galerías: ventanas anchas con el marco blanco.
            if (coast) box(base, x - 3.2f, y - 1f, 6.4f, 8f, CREAM, inked = false)
            window(base, x - 2.2f, y, 4.4f, 6f, lit(random.nextFloat()))
        }
        y += 11f
    }
}

/** La cara en sombra de un color. */
private fun lerpInk(color: Color) = androidx.compose.ui.graphics.lerp(color, INK, 0.28f)

// ── Pueblo ──────────────────────────────────────────────────────────────────

private fun ScenePen.roofColor() = when {
    snowy -> CREAM
    spec.landscape.terrain == Terrain.MOUNTAIN -> SLATE
    else -> ROOF
}

/** Una casa: a qué distancia de su borde va el centro y cuánto mide, en dp. */
private class House(
    val left: Boolean,
    val x: Float,
    val w: Float,
    val wall: Color,
    /** Cuándo se apagan las dos ventanas de cada planta, de arriba abajo; ver [VILLAGE_LAMPS]. */
    vararg val lamps: Pair<Float, Float>,
) {
    val h get() = 6f + lamps.size * FLOOR_DP
    val reach get() = x + w / 2
}

/** La del borde sale siempre: con la letra muy grande podía no caber ninguna. */
private fun ScenePen.shows(house: House, houses: List<House>) =
    fits(house.reach) || house.reach == houses.minOf { it.reach }

private fun ScenePen.drawHouses(houses: List<House>, coast: Boolean) {
    for (house in houses) {
        if (!shows(house, houses)) continue
        val base = ground(house.left, house.x)
        drawHouse(base, house.w, house.h, house.wall, coast, house.lamps.first())
        house.lamps.drop(1).forEachIndexed { i, lamps ->
            drawHouseWindows(base, house.w, house.h - (i + 1) * FLOOR_DP, lamps)
        }
    }
}

/** Humean las dos primeras; las demás, solo cuando aprieta el frío. */
private fun ScenePen.drawChimneySmoke(houses: List<House>, elapsed: Float) {
    houses.forEachIndexed { i, house ->
        if (life.smoke < i || !shows(house, houses)) return@forEachIndexed
        val chimney = Offset((house.w * 0.175f + 2.75f) * dp, (-house.h - 18f) * dp)
        drawSmoke(ground(house.left, house.x) + chimney, elapsed, i * 0.37f)
    }
}

/** Cobertizo de tablas, a un agua y sin luz. */
private fun ScenePen.drawShed(base: Offset) {
    val body = poly(base, -8f, 5f, -8f, -13f, 7f, -9f, 7f, 5f)
    fill(body, WOOD)
    for (x in listOf(-4f, 5f)) {
        scope.drawLine(light.ink.copy(alpha = 0.4f), base + Offset(x * dp, -9 * dp), base + Offset(x * dp, 3 * dp), 0.8f * dp)
    }
    box(base, -2.5f, -6f, 6f, 9f, DOOR, inked = false)
    ink(body)
    shape(poly(base, -10f, -16f, 9f, -11f, 9f, -8f, -10f, -13f), if (snowy) CREAM else SLATE)
}

/** Huerta: bancales de tierra con sus matas. */
private fun ScenePen.drawVegetablePatch(base: Offset) {
    shape(poly(base, -12f, -5f, 13f, -1f, 15f, 12f, -14f, 8f), if (snowy) CREAM else SOIL)
    for (row in 0 until 3) for (plant in 0 until 5) {
        val spot = base + Offset((-9.5f + plant * 5f - row * 0.3f) * dp, (-1.6f + row * 4.2f + plant * 0.75f) * dp)
        scope.drawCircle(light.ink, 2.2f * dp, spot)
        scope.drawCircle(light.tint(if (row == 1) SPROUT else LEAF), 1.6f * dp, spot)
    }
}

/** Capilla baja, con una espadaña en vez de torre. */
private fun ScenePen.drawChapel(base: Offset) {
    box(base, -9f, -17f, 18f, 22f, CREAM)
    box(base, -9f, -17f, 5f, 22f, lerpInk(CREAM), inked = false)
    box(base, -3.5f, -36f, 7f, 14f, CREAM)
    scope.drawCircle(light.ink, 1.7f * dp, base + Offset(0f, -31.5f * dp))
    shape(poly(base, -11f, -16f, 0f, -28f, 11f, -16f), if (snowy) CREAM else SLATE)
    drawIcicles(base, -10f, 10f, -15.5f)
    scope.drawLine(light.ink, base + Offset(0f, -36 * dp), base + Offset(0f, -42 * dp), 1.5f * dp, StrokeCap.Round)
    scope.drawLine(light.ink, base + Offset(-2f * dp, -40 * dp), base + Offset(2f * dp, -40 * dp), 1.5f * dp, StrokeCap.Round)
    window(base, 3f, -12f, 3.6f, 6f, lit(0.45f))
    box(base, -2.8f, -8f, 5.2f, 10f, DOOR)
}

/** Ayuntamiento: dos plantas con soportales y la torre del reloj. */
private fun ScenePen.drawTownHall(base: Offset) {
    box(base, -7f, -58f, 14f, 63f, STONE)
    box(base, -7f, -58f, 4.5f, 63f, lerpInk(STONE), inked = false)
    box(base, -8.5f, -60f, 17f, 4f, if (snowy) CREAM else STONE)
    shape(poly(base, -6.5f, -60f, -4f, -68f, 4f, -68f, 6.5f, -60f), if (snowy) CREAM else TEAL)
    scope.drawLine(light.ink, base + Offset(0f, -68 * dp), base + Offset(0f, -78 * dp), 1.4f * dp, StrokeCap.Round)
    fill(poly(base, 0.5f, -78f, 8f, -75.5f, 0.5f, -73f), ROOF)
    scope.drawCircle(light.ink, 4.6f * dp, base + Offset(0f, -49 * dp))
    scope.drawCircle(if (light.lampsOn) LAMP else light.tint(CREAM), 3.4f * dp, base + Offset(0f, -49 * dp))
    scope.drawLine(light.ink, base + Offset(0f, -49 * dp), base + Offset(0f, -51.6f * dp), 1f * dp, StrokeCap.Round)
    scope.drawLine(light.ink, base + Offset(0f, -49 * dp), base + Offset(1.8f * dp, -49 * dp), 1f * dp, StrokeCap.Round)

    box(base, -13f, -28f, 26f, 33f, CREAM)
    box(base, -13f, -28f, 7f, 33f, lerpInk(CREAM), inked = false)
    box(base, -14f, -30f, 28f, 4f, if (snowy) CREAM else STONE)
    drawIcicles(base, -13f, 13f, -25.5f)
    for ((i, x) in listOf(-10f, -2.5f, 5f).withIndex()) {
        window(base, x, -21f, 5f, 7f, lit(TOWN_HALL_LAMPS[i]))
        box(base, x, -8f, 5f, 11f, DOOR, inked = false)
    }
}

private fun ScenePen.drawHouseWindows(base: Offset, w: Float, h: Float, lamps: Pair<Float, Float>) {
    window(base, -w / 2 + 4f, -h + 5f, 6f, 6.5f, lit(lamps.first))
    window(base, w / 2 - 10f, -h + 5f, 6f, 6.5f, lit(lamps.second))
}

/** [lamps]: cuándo se apaga cada ventana; ver [VILLAGE_LAMPS]. */
private fun ScenePen.drawHouse(
    base: Offset, w: Float, h: Float, wall: Color, coast: Boolean, lamps: Pair<Float, Float>,
) {
    val half = w / 2
    val roof = roofColor()
    box(base, half * 0.35f, -h - 16f, 5.5f, 12f, STONE)
    box(base, -half, -h, w, h + 5f, wall)
    box(base, -half, -h, w * 0.3f, h + 5f, lerpInk(wall), inked = false)
    if (coast) box(base, -half, -4f, w, 9f, TEAL, inked = false)
    scope.drawRect(light.ink, base + Offset(-half * dp, -h * dp), Size(w * dp, (h + 5f) * dp), style = outline)
    shape(poly(base, -half - 3.5f, -h + 1f, -half * 0.55f, -h - 12f, half * 0.55f, -h - 12f, half + 3.5f, -h + 1f), roof)
    drawIcicles(base, -half - 3f, half + 3f, -h + 1.5f)
    drawHouseWindows(base, w, h, lamps)
    box(base, -2.6f, -9f, 5.2f, 11f, DOOR)
}

private fun ScenePen.drawChurch(base: Offset) {
    box(base, -8f, -48f, 16f, 53f, CREAM)
    box(base, -8f, -48f, 5f, 53f, lerpInk(CREAM), inked = false)
    shape(poly(base, -10f, -48f, 0f, -66f, 10f, -48f), if (snowy) CREAM else SLATE)
    drawIcicles(base, -9f, 9f, -47.5f)
    scope.drawLine(light.ink, base + Offset(0f, -66 * dp), base + Offset(0f, -73 * dp), 1.6f * dp, StrokeCap.Round)
    scope.drawLine(light.ink, base + Offset(-2.4f * dp, -70.5f * dp), base + Offset(2.4f * dp, -70.5f * dp), 1.6f * dp, StrokeCap.Round)
    window(base, -2.8f, -42f, 5.6f, 9f, lit(0.3f))
    scope.drawCircle(light.tint(LAMP), 2f * dp, base + Offset(0f, -36 * dp))
}

private fun ScenePen.drawSmoke(base: Offset, elapsed: Float, phase: Float) {
    if (life.smoke == 0) return
    val puffs = 2 + life.smoke
    for (puff in 0 until puffs) {
        val t = (elapsed / SCENE_CYCLE_SECONDS * 110 + phase + puff / puffs.toFloat()).mod(1f)
        // Con viento fuerte se tumba.
        val drift = if (spec.windy) windward * t * 34f else sin(t * 4f + puff) * 3f + t * 7f
        val rise = if (spec.windy) 14 else 34
        scope.drawCircle(
            light.tint(CREAM).copy(alpha = 0.6f * (1f - t)),
            (1.6f + life.smoke * 0.35f + t * (3f + life.smoke)) * dp,
            base + Offset(drift * dp, -t * rise * dp),
        )
    }
}

// ── Aislado ─────────────────────────────────────────────────────────────────

/** El hito de piedras que marca el camino en la montaña. */
private fun ScenePen.drawCairn(base: Offset) = with(scope) {
    var y = base.y
    for ((w, h, shift) in CAIRN_STONES) {
        val stone = Size(w * dp, h * dp)
        val topLeft = Offset(base.x - stone.width / 2 + shift * dp, y - stone.height)
        drawOval(light.tint(STONE_SHADE), topLeft, stone)
        drawOval(
            light.tint(if (snowy) CREAM else STONE),
            topLeft + Offset(stone.width * 0.2f, stone.height * 0.06f),
            Size(stone.width * 0.78f, stone.height * 0.72f),
        )
        drawOval(light.ink, topLeft, stone, style = outline)
        y -= stone.height * 0.88f
    }
}

private fun ScenePen.drawTent(base: Offset) {
    shape(poly(base, -4f, -20f, 12f, -18f, 20f, 0f, 8f, 1f), Color(0xFFC9603F))
    val front = poly(base, -4f, -20f, 8f, 1f, -17f, 1f)
    fill(front, Color(0xFFF08A4B))
    // Con mal tiempo o de noche hay un farol dentro.
    scope.drawPath(poly(base, -4f, -13f, 1f, 1f, -9f, 1f), if (lit(0.1f)) LAMP else light.ink)
    ink(front)
}

private val ScenePen.lighthouseBase get() = Offset(46 * dp, horizon - 72 * dp)

private fun ScenePen.drawLighthouse() {
    val base = lighthouseBase
    box(base, -26f, -9f, 17f, 12f, CREAM)
    shape(poly(base, -28f, -9f, -17.5f, -17f, -7f, -9f), ROOF)
    window(base, -20f, -6f, 4.5f, 5f, lit(0.35f))

    shape(poly(base, -8f, 4f, -5.5f, -36f, 5.5f, -36f, 8f, 4f), CREAM)
    fill(poly(base, -7.4f, -5f, -6.7f, -15f, 6.7f, -15f, 7.4f, -5f), Color(0xFFD9604F))
    fill(poly(base, -6.1f, -25f, -5.5f, -34f, 5.5f, -34f, 6.1f, -25f), Color(0xFFD9604F))
    ink(poly(base, -8f, 4f, -5.5f, -36f, 5.5f, -36f, 8f, 4f))
    box(base, -4.5f, -45f, 9f, 9f, if (light.lampsOn) LAMP else CREAM)
    if (light.lampsOn) scope.drawRect(LAMP, base + Offset(-3.6f * dp, -44 * dp), Size(7.2f * dp, 7.2f * dp))
    shape(poly(base, -7f, -36f, -7f, -38f, 7f, -38f, 7f, -36f), INK)
    shape(poly(base, -6f, -45f, 0f, -53f, 6f, -45f), Color(0xFFD9604F))
}

/** Haz del faro: barre despacio y se aparta del texto quedándose en lo alto. */
private fun ScenePen.drawBeam(elapsed: Float) {
    val lamp = lighthouseBase + Offset(0f, -40.5f * dp)
    val strength = 0.5f + 0.5f * sin(cycleAngle(elapsed, 75))
    rotate(scope, 7f * sin(cycleAngle(elapsed, 40)), lamp) {
        for (side in listOf(-1f, 1f)) {
            scope.drawPath(
                poly(lamp, 4f * side, -2f, 74f * side, -15f, 74f * side, 9f, 4f * side, 2f),
                Brush.horizontalGradient(
                    listOf(LAMP.copy(alpha = 0.25f + 0.25f * strength), Color.Transparent),
                    startX = lamp.x,
                    endX = lamp.x + 74f * side * dp,
                ),
            )
        }
    }
    scope.drawCircle(LAMP.copy(alpha = 0.25f + 0.2f * strength), 11 * dp, lamp)
}

private inline fun rotate(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    degrees: Float,
    pivot: Offset,
    crossinline block: () -> Unit,
) = scope.rotate(degrees, pivot) { block() }

// ── Árboles y mar ───────────────────────────────────────────────────────────

private fun ScenePen.drawPine(base: Offset, heightDp: Float, elapsed: Float, phase: Float) {
    val height = heightDp * dp
    rotate(scope, treeSway(elapsed, 150, 1.8f, phase), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, height * 0.3f), strokeWidth = 3.5f * dp)
        for (tier in 0 until 3) {
            val bottom = base.y - height * (0.16f + tier * 0.24f)
            val half = height * (0.27f - tier * 0.055f)
            val top = bottom - height * 0.38f
            val body = Path().apply {
                moveTo(base.x, top)
                lineTo(base.x + half, bottom)
                quadraticTo(base.x, bottom + height * 0.06f, base.x - half, bottom)
                close()
            }
            fill(body, Color(0xFF3F8265))
            fill(
                polygon(
                    listOf(
                        Offset(base.x, top),
                        Offset(base.x - half * 0.1f, bottom + height * 0.03f),
                        Offset(base.x - half, bottom),
                    ),
                ),
                Color(0xFF2B6058),
            )
            if (snowy || spec.frosted) {
                fill(
                    polygon(
                        listOf(
                            Offset(base.x, top),
                            Offset(base.x + half * 0.5f, (top + bottom) / 2),
                            Offset(base.x, top + (bottom - top) * 0.38f),
                            Offset(base.x - half * 0.5f, (top + bottom) / 2),
                        ),
                    ),
                    CREAM,
                )
            }
            ink(body)
        }
    }
}

private fun ScenePen.drawRoundTree(base: Offset, heightDp: Float, elapsed: Float, phase: Float) {
    val height = heightDp * dp
    rotate(scope, treeSway(elapsed, 130, 1.4f, phase), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, height * 0.5f), strokeWidth = heightDp * 0.11f * dp)
        if (life.season == Season.WINTER) {
            drawBranches(base, height)
            return@rotate
        }
        fun puffs(color: Color, grow: Float, shift: Offset) {
            for ((x, y, r) in TREE_PUFFS) {
                scope.drawCircle(
                    color, r * height + grow, base + Offset(x * height, -y * height) + shift,
                )
            }
        }
        puffs(light.ink, INK_DP * dp, Offset.Zero)
        val (dark, bright) = when (life.season) {
            Season.AUTUMN -> Color(0xFFB2602F) to Color(0xFFE2933F)
            Season.SUMMER -> Color(0xFF47763F) to Color(0xFF6D9B47)
            else -> Color(0xFF4F7F4C) to Color(0xFF7BA653)
        }
        puffs(light.tint(dark), 0f, Offset.Zero)
        val shine = Offset(height * 0.03f, -height * 0.035f)
        puffs(light.tint(if (snowy) CREAM else if (spec.frosted) FROST_LEAF else bright), -height * 0.05f, shine)
        if (life.season == Season.SPRING && !snowy) drawBlossom(base, height)
    }
}

private fun ScenePen.drawWaves(elapsed: Float) {
    val color = light.tint(Color(0xFF8FD0D6)).copy(alpha = 0.32f)
    if (spec.windy) drawWhitecaps(elapsed)
    val random = Random(5)
    repeat(11) { index ->
        val x = 0.30f + random.nextFloat() * 0.5f
        val y = SEA_TOP + 7f + random.nextFloat() * 40f
        val center = at(x, y) + Offset(sin(cycleAngle(elapsed, 90) + index) * 4 * dp, 0f)
        val half = (5f + random.nextFloat() * 7f) * dp
        scope.drawLine(color, center - Offset(half, 0f), center + Offset(half, 0f), 1.8f * dp, StrokeCap.Round)
    }
}

/** Crestas de espuma entre las dos orillas; por el centro, donde va el texto, casi no se ven. */
private fun ScenePen.drawWhitecaps(elapsed: Float) {
    val wild = spec.landscape.settlement == Settlement.WILD
    val from = (limited(122f) + 8f) * dp
    val to = width - (limited(if (wild) 78f else 100f) + 8f) * dp
    if (to <= from) return
    for (row in 0 until 3) {
        for (step in 0 until 7) {
            val travel = ((step + row * 0.37f) / 7f + windward * elapsed / SCENE_CYCLE_SECONDS * (34 + row * 9)).mod(1f)
            val x = from + travel * (to - from)
            val y = horizon + (SEA_TOP + 10f + row * 12f + 1.6f * sin(cycleAngle(elapsed, 170) + step * 1.7f)) * dp
            val aside = (abs(x / width - 0.5f) / 0.24f).coerceIn(0f, 1f)
            // Nace y muere en las orillas, sin aparecer de golpe.
            val shore = (sin(travel * TWO_PI / 2) * 3f).coerceIn(0f, 1f)
            val wave = Path().apply {
                moveTo(x - 9 * dp, y + 3 * dp)
                quadraticTo(x - 2 * dp * windward, y - 6 * dp, x + 9 * dp, y + 3 * dp)
                quadraticTo(x, y - 0.5f * dp, x - 9 * dp, y + 3 * dp)
                close()
            }
            scope.drawPath(wave, light.tint(CREAM).copy(alpha = (0.07f + 0.75f * aside * aside * aside) * shore))
        }
    }
}

private fun ScenePen.drawSailboat(elapsed: Float) {
    // Se queda a un lado: por el centro va el texto.
    val x = 0.705f + 0.012f * sin(cycleAngle(elapsed, 8))
    val base = at(x, SEA_TOP + 9f + 1.2f * sin(cycleAngle(elapsed, 110)))
    rotate(scope, if (spec.windy) windward * 9f + 6f * sin(cycleAngle(elapsed, 170)) else 3f * sin(cycleAngle(elapsed, 95)), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, 25 * dp), 1.6f * dp)
        shape(poly(base, 1.5f, -24f, 1.5f, -5f, 12f, -5f), CREAM)
        shape(poly(base, -1.5f, -20f, -1.5f, -5f, -8f, -5f), Color(0xFFF08A4B))
        shape(poly(base, -11f, -3f, 13f, -3f, 8f, 3f, -7f, 3f), Color(0xFFD9604F))
    }
}

// ── Paleta y medidas ────────────────────────────────────────────────────────

private val ROOF = Color(0xFFCF6B4A)
private val SLATE = Color(0xFF66708C)
private val DOOR = Color(0xFF7A4B3A)
private val STONE = Color(0xFFE2C3A0)
private val STONE_SHADE = Color(0xFF9A8290)
private val TEAL = Color(0xFF4FA3A0)
private val WALLS = listOf(Color(0xFFF6DDB5), Color(0xFFE9A98A), Color(0xFFF3E6CB), Color(0xFFF0C27A))

private const val SPIRE_DP = 17f
private val BEACON = Color(0xFFFF6B5E)
private val CRANE = Color(0xFFF2B84B)
private val FROST_LEAF = Color(0xFFC9DCD8)

/** Distancia al borde, ancho y alto de cada torre del fondo. */
private val SKYLINE = listOf(
    Triple(6f, 16f, 104f), Triple(27f, 18f, 122f), Triple(50f, 15f, 96f),
    Triple(73f, 17f, 116f), Triple(96f, 14f, 84f),
)
private val METROPOLIS_LEFT = listOf(
    Block(39f, 22f, 108f, Color(0xFF5E9DB8), Roof.SPIRE, glass = true),
    Block(13f, 27f, 86f, Color(0xFF8D86B0), Roof.STEP, glass = true),
    Block(63f, 24f, 78f, Color(0xFFE9A07C), Roof.TANK),
    Block(85f, 21f, 54f, Color(0xFF6FB3AC), Roof.SLANT, glass = true),
)
private val METROPOLIS_RIGHT = listOf(
    Block(60f, 23f, 98f, Color(0xFF6CB0B4), Roof.SLANT, glass = true),
    Block(35f, 23f, 112f, Color(0xFF7C8FC0), Roof.SPIRE, glass = true),
    Block(11f, 25f, 80f, Color(0xFFF0BE72), Roof.FLAT),
    Block(85f, 24f, 62f, Color(0xFFDF8A74), Roof.STEP),
)

private val TOWN_LEFT = listOf(
    Block(13f, 26f, 40f, WALLS[1], Roof.GABLE),
    Block(40f, 25f, 48f, WALLS[0], Roof.GABLE),
    Block(90f, 24f, 33f, WALLS[3], Roof.GABLE),
)
private val TOWN_RIGHT = listOf(
    Block(15f, 27f, 44f, WALLS[3], Roof.GABLE),
    Block(42f, 25f, 52f, WALLS[2], Roof.GABLE),
    Block(66f, 23f, 41f, Color(0xFF8FBFB4), Roof.GABLE),
    Block(87f, 20f, 31f, WALLS[1], Roof.GABLE),
)

/**
 * Orden en que se apagan las ventanas de las cuatro casas del pueblo.
 *
 * A mano y no al azar: son tan pocas que podían quedar todas a oscuras a las once.
 */
internal val VILLAGE_LAMPS = listOf(0.30f to 0.72f, 0.05f to 0.55f, 0.88f to 0.18f, 0.40f to 0.62f)

/** Alto de cada planta de una casa. */
private const val FLOOR_DP = 11f

// En cada tamaño, las casas de más al borde llevan alguna ventana que aguanta
// pasadas las once: en un móvil estrecho son las únicas que se ven.
private val SMALL_HAMLET_HOUSES = listOf(House(true, 23f, 26f, WALLS[0], 0.28f to 0.70f))
private val MEDIUM_HAMLET_HOUSES = listOf(
    House(false, 30f, 28f, WALLS[3], 0.68f to 0.25f),
    House(true, 44f, 27f, WALLS[2], 0.38f to 0.80f),
)
private val LARGE_HAMLET_HOUSES = listOf(
    House(true, 20f, 28f, WALLS[1], 0.32f to 0.74f),
    House(false, 34f, 30f, WALLS[0], 0.05f to 0.58f),
    House(false, 74f, 27f, WALLS[2], 0.66f to 0.22f),
)
private val MEDIUM_VILLAGE_HOUSES = listOf(
    House(true, 19f, 29f, WALLS[3], 0.34f to 0.76f, 0.58f to 0.12f),
    House(false, 44f, 28f, WALLS[2], 0.70f to 0.27f, 0.05f to 0.48f),
    House(true, 72f, 27f, WALLS[1], 0.40f to 0.66f),
    House(false, 16f, 27f, WALLS[1], 0.62f to 0.36f, 0.18f to 0.79f),
    House(false, 71f, 26f, WALLS[0], 0.55f to 0.30f),
)
private val LARGE_VILLAGE_HOUSES = listOf(
    House(true, 15f, 28f, WALLS[1], 0.33f to 0.78f, 0.60f to 0.15f, 0.72f to 0.44f),
    House(false, 43f, 27f, WALLS[0], 0.20f to 0.68f, 0.52f to 0.36f, 0.05f to 0.75f),
    House(true, 71f, 26f, WALLS[3], 0.64f to 0.28f, 0.47f to 0.80f),
    House(false, 16f, 27f, WALLS[3], 0.74f to 0.24f, 0.41f to 0.57f),
    House(false, 69f, 25f, WALLS[1], 0.30f to 0.65f, 0.77f to 0.50f),
    House(true, 95f, 23f, WALLS[2], 0.56f to 0.35f),
)
private val TOWN_HALL_LAMPS = listOf(0.62f, 0.31f, 0.46f)

private val WOOD = Color(0xFFA9764F)
private val SOIL = Color(0xFF9A6B4C)
private val LEAF = Color(0xFF6D9B47)
private val SPROUT = Color(0xFFE2933F)

/** Los dos edificios con chimenea, uno por lado. */
private val TOWN_CHIMNEYS = listOf(true to TOWN_LEFT[1], false to TOWN_RIGHT[1])

/** Bloques de pisos parejos y de azotea plana: lo que la separa de la grande es que no hay torres. */
private val MEDIUM_CITY_LEFT = listOf(
    Block(15f, 30f, 53f, Color(0xFFF3E6CB), Roof.FLAT),
    Block(43f, 27f, 58f, Color(0xFFDF8A74), Roof.TANK),
    Block(69f, 26f, 50f, Color(0xFF8FBFB4), Roof.FLAT),
    Block(92f, 21f, 40f, Color(0xFFF0BE72), Roof.FLAT),
)
private val MEDIUM_CITY_RIGHT = listOf(
    Block(15f, 30f, 57f, Color(0xFF8FB6C4), Roof.FLAT),
    Block(43f, 27f, 52f, Color(0xFFF2D6A2), Roof.FLAT),
    Block(69f, 26f, 58f, Color(0xFFE9A98A), Roof.TANK),
    Block(92f, 21f, 43f, Color(0xFFF3E6CB), Roof.FLAT),
)

private val CITY_LEFT = listOf(
    Block(14f, 28f, 72f, Color(0xFFE9A07C), Roof.TANK),
    Block(62f, 24f, 82f, Color(0xFF6FA8AE), Roof.FLAT),
    Block(38f, 24f, 55f, Color(0xFFF2D6A2), Roof.GABLE),
    Block(85f, 25f, 48f, Color(0xFFDF8A74), Roof.DOME),
)
private val CITY_RIGHT = listOf(
    Block(62f, 24f, 84f, Color(0xFF8D86B0), Roof.TANK),
    Block(13f, 28f, 66f, Color(0xFFF0BE72), Roof.FLAT),
    Block(38f, 25f, 58f, Color(0xFFE9A98A), Roof.GABLE),
    Block(85f, 24f, 45f, Color(0xFF7FB2A4), Roof.FLAT),
)

/** Ancho, alto y desvío de cada piedra, de abajo arriba. */
private val CAIRN_STONES = listOf(
    Triple(31f, 12f, 0f), Triple(24f, 10f, 1.5f), Triple(18f, 9f, -1.5f),
    Triple(12f, 7f, 1f), Triple(7f, 5.5f, 0f),
)

/** Centro y radio de cada bola de la copa, en fracción de la altura del árbol. */
private val TREE_PUFFS = listOf(
    Triple(-0.20f, 0.52f, 0.20f), Triple(0.20f, 0.54f, 0.20f), Triple(0f, 0.72f, 0.26f), Triple(0f, 0.50f, 0.20f),
)
