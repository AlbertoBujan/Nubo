package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Lo construido, que no se mueve: la fila de delante, con sus puertas. */
internal fun ScenePen.drawBuildings() {
    val coast = spec.landscape.terrain == Terrain.COAST
    when (spec.landscape.settlement) {
        Settlement.SMALL_HAMLET -> {
            drawHouses(SMALL_HAMLET_HOUSES)
            drawArt(COBERTIZO, ground(true, 50f), lamps = emptyList())
        }
        Settlement.MEDIUM_HAMLET -> {
            drawVegetablePatch(ground(true, 14f))
            drawHouses(MEDIUM_HAMLET_HOUSES)
        }
        Settlement.LARGE_HAMLET -> {
            drawArt(CAPILLA, ground(true, 47f), lamps = listOf(0.45f), inhabited = false)
            drawHouses(LARGE_HAMLET_HOUSES)
        }
        Settlement.VILLAGE -> drawHouses(VILLAGE_HOUSES)
        Settlement.MEDIUM_VILLAGE -> drawHouses(MEDIUM_VILLAGE_HOUSES)
        Settlement.LARGE_VILLAGE -> {
            drawHouses(LARGE_VILLAGE_HOUSES)
            drawArt(AYUNTAMIENTO, ground(true, 36f, FRONT_SINK), TOWN_HALL_LAMPS)
        }
        Settlement.TOWN -> drawBlocks(TOWN_BLOCKS)
        Settlement.MEDIUM_CITY -> drawBlocks(MEDIUM_CITY_BLOCKS)
        Settlement.CITY -> drawBlocks(CITY_BLOCKS)
        Settlement.METROPOLIS -> drawBlocks(METROPOLIS_BLOCKS)
        Settlement.WILD -> if (coast) {
            drawArt(FARO, lighthouseBase, lamps = listOf(ALWAYS_LIT, 0.35f))
        } else {
            drawCairn(ground(true, 41f))
            if (fits(99f)) drawTent(ground(false, 82f))
        }
    }
}

/**
 * Las torres lejanas y la fila de atrás. Esta se dibuja antes que el prado, que le tapa la planta baja y la
 * puerta: así se lee como que está más lejos y no como otra casa de la misma acera.
 */
internal fun ScenePen.drawRearBuildings() {
    drawSkyline()
    when (spec.landscape.settlement) {
        Settlement.VILLAGE -> if (fits(54f)) drawChurch(ground(true, 46f, REAR_SINK))
        Settlement.MEDIUM_VILLAGE -> {
            drawChurch(ground(true, 40f, REAR_SINK))
            drawHouses(MEDIUM_VILLAGE_HOUSES, rear = true)
        }
        Settlement.LARGE_VILLAGE -> drawHouses(LARGE_VILLAGE_HOUSES, rear = true)
        Settlement.TOWN -> {
            if (fits(81f)) drawChurch(ground(true, 72f, REAR_SINK))
            drawBlocks(TOWN_BLOCKS, rear = true)
        }
        Settlement.MEDIUM_CITY -> drawBlocks(MEDIUM_CITY_BLOCKS, rear = true)
        Settlement.CITY -> drawBlocks(CITY_BLOCKS, rear = true)
        Settlement.METROPOLIS -> drawBlocks(METROPOLIS_BLOCKS, rear = true)
        else -> Unit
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
            for ((block, chimney) in TOWN_CHIMNEYS) {
                if (!fits(block.reach)) continue
                drawSmoke(baseOf(block) + Offset(chimney * dp, -block.art.groundY / ART_UNITS_PER_DP * dp), elapsed, if (block.left) 0.1f else 0.5f)
            }
            drawInnerTree(true, 129f, 24f, elapsed, 0.4f)
            drawInnerTree(false, 130f, 25f, elapsed, 1.7f)
        }
        Settlement.CITY -> {
            drawInnerTree(true, 130f, 25f, elapsed, 0f)
            drawInnerTree(false, 131f, 22f, elapsed, 1.4f)
        }
        Settlement.VILLAGE -> {
            drawChimneySmoke(VILLAGE_HOUSES, elapsed)
            drawTree(ground(false, 11f), 32f, elapsed, 0.6f)
            drawInnerTree(true, 112f, 20f, elapsed, 2f)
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
            drawInnerTree(true, 122f, 24f, elapsed, 2f)
            drawInnerTree(false, 118f, 26f, elapsed, 0.6f)
        }
        Settlement.LARGE_VILLAGE -> {
            drawChimneySmoke(LARGE_VILLAGE_HOUSES, elapsed)
            drawInnerTree(true, 131f, 22f, elapsed, 2f)
            drawInnerTree(false, 118f, 26f, elapsed, 0.6f)
        }
        Settlement.MEDIUM_CITY -> {
            drawInnerTree(true, 131f, 22f, elapsed, 0.8f)
            drawInnerTree(false, 127f, 24f, elapsed, 2.1f)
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

/** El árbol que remata un lado, ya cerca del texto. */
private fun ScenePen.drawInnerTree(left: Boolean, x: Float, height: Float, elapsed: Float, phase: Float) {
    val at = if (spec.landscape.terrain == Terrain.COAST && !left) min(x, sailingLimit + 2f) else x
    if (fits(at + height / 3)) drawTree(ground(left, at), height, elapsed, phase)
}

/** Si cabe lo que llega a [reach] dp de su borde: por la derecha de la costa navega el velero. */
private fun ScenePen.hasRoom(left: Boolean, reach: Float) =
    fits(reach) && (left || spec.landscape.terrain != Terrain.COAST || reach <= sailingLimit)

/** Hasta dónde se construye por la derecha en la costa, en dp desde el borde: lo que deja libre el velero. */
private val ScenePen.sailingLimit
    get() = min(107f, width / dp * (1f - SAILBOAT_X - SAILBOAT_SWAY) - 14f)

/** Hasta dónde llega lo construido en un lado, en dp desde su borde. */
internal fun ScenePen.builtReach(left: Boolean): Float {
    val blocks = when (spec.landscape.settlement) {
        Settlement.TOWN -> TOWN_BLOCKS
        Settlement.MEDIUM_CITY -> MEDIUM_CITY_BLOCKS
        Settlement.CITY -> CITY_BLOCKS
        Settlement.METROPOLIS -> METROPOLIS_BLOCKS
        else -> emptyList()
    }
    val houses = when (spec.landscape.settlement) {
        Settlement.SMALL_HAMLET -> SMALL_HAMLET_HOUSES
        Settlement.MEDIUM_HAMLET -> MEDIUM_HAMLET_HOUSES
        Settlement.LARGE_HAMLET -> LARGE_HAMLET_HOUSES
        Settlement.VILLAGE -> VILLAGE_HOUSES
        Settlement.MEDIUM_VILLAGE -> MEDIUM_VILLAGE_HOUSES
        Settlement.LARGE_VILLAGE -> LARGE_VILLAGE_HOUSES
        else -> emptyList()
    }
    val reaches = blocks.filter { it.left == left && shows(it, blocks) }.map { it.reach } +
        houses.filter { it.left == left && shows(it, houses) }.map { it.reach }
    return reaches.maxOrNull() ?: 0f
}

private val ScenePen.snowy get() = spec.weather.isSnow

// ── Ciudad ──────────────────────────────────────────────────────────────────

/** Un edificio: a qué distancia del borde va su centro y cuánto mide de ancho, en dp. */
private class Block(
    val left: Boolean,
    val x: Float,
    val w: Float,
    /** Con tejado de teja, que en la montaña es de pizarra. */
    val tiled: Boolean = false,
    /** A qué altura acaba la antena, si la tiene: ahí va su luz. */
    val antenna: Float? = null,
    /** Perezoso, como en [HouseDrawing]. */
    /** En la fila de atrás. */
    val rear: Boolean = false,
    private val source: () -> SceneArt,
) {
    val reach get() = x + w / 2
    val art get() = source()
}

/** El del borde sale siempre, como en las casas. */
private fun ScenePen.shows(block: Block, blocks: List<Block>) =
    hasRoom(block.left, block.reach) || block.reach == blocks.minOf { it.reach }

private fun ScenePen.drawBlocks(blocks: List<Block>, rear: Boolean = false) {
    blocks.forEachIndexed { i, block ->
        if (block.rear == rear && shows(block, blocks)) drawBlock(block, i)
    }
}

/** Los de delante se plantan más abajo, y los de atrás se hunden tras la loma. */
private fun ScenePen.baseOf(block: Block) =
    ground(block.left, block.x, if (block.rear) REAR_SINK else FRONT_SINK)

/** Luces rojas de las antenas, que laten. */
private fun ScenePen.drawBeacons(elapsed: Float) {
    METROPOLIS_BLOCKS.forEachIndexed { i, block ->
        if (block.antenna == null || !shows(block, METROPOLIS_BLOCKS)) return@forEachIndexed
        val tip = baseOf(block) + Offset(0f, -block.antenna * dp)
        val pulse = 0.5f + 0.5f * sin(cycleAngle(elapsed, 200) + i)
        scope.drawCircle(BEACON.copy(alpha = 0.35f * pulse), 5f * dp, tip)
        scope.drawCircle(BEACON.copy(alpha = 0.45f + 0.55f * pulse), 1.9f * dp, tip)
    }
}

/** [seed] fija el orden en que se apagan sus ventanas. */
private fun ScenePen.drawBlock(block: Block, seed: Int) {
    val random = Random(seed)
    val lamps = block.art.windows.map { random.nextFloat() }
    drawArt(block.art, baseOf(block), lamps, roof = if (block.tiled) houseRoof() else null, street = !block.rear)
}

// ── Pueblo ──────────────────────────────────────────────────────────────────

/** Color de los tejados: teja, y pizarra en la montaña. */
private fun ScenePen.houseRoof() = if (spec.landscape.terrain == Terrain.MOUNTAIN) SLATE else ROOF

/** Una casa: a qué distancia de su borde va el centro y cuánto mide de ancho, en dp. */
private class House(
    val left: Boolean,
    val x: Float,
    val w: Float,
    val wall: Color,
    /** Cuándo se apagan las dos ventanas de cada planta, de arriba abajo; ver [VILLAGE_LAMPS]. */
    vararg val lamps: Pair<Float, Float>,
    /** Con el hastial de frente en vez del alero. */
    gable: Boolean = false,
    /** Sale aunque roce el texto. */
    val always: Boolean = false,
    /** En la fila de atrás. */
    val rear: Boolean = false,
    /** Cuánto baja su pie: las de delante, más. */
    val sink: Float = if (rear) REAR_SINK else 4f,
) {
    val reach get() = x + w / 2
    val drawing = HouseDrawing.entries.first { it.floors == lamps.size && it.gable == gable }
}

private enum class HouseDrawing(
    val floors: Int,
    val gable: Boolean,
    /** Centro de la chimenea, en dp desde el de la casa. */
    val chimney: Float,
    /** Perezoso: crear los dibujos cuesta, y cada paisaje usa unos pocos. */
    private val source: () -> SceneArt,
) {
    LOW(1, false, 5.6f, { CASA_1_A }),
    LOW_GABLE(1, true, -7.6f, { CASA_1_B }),
    MIDDLE(2, false, 5.9f, { CASA_2_A }),
    MIDDLE_GABLE(2, true, -7.6f, { CASA_2_B }),
    TALL(3, false, -5.6f, { CASA_3_A }),
    TALL_GABLE(3, true, 7.6f, { CASA_3_B }),
    ;

    val art get() = source()
}

/** La del borde sale siempre: con la letra muy grande podía no caber ninguna. */
private fun ScenePen.shows(house: House, houses: List<House>) =
    house.always || hasRoom(house.left, house.reach) || house.reach == houses.minOf { it.reach }

private fun ScenePen.drawHouses(houses: List<House>, rear: Boolean = false) {
    // De atrás adelante: las que se pisan van a distinta altura.
    for (house in houses.sortedBy { it.sink }) {
        if (house.rear != rear || !shows(house, houses)) continue
        val lamps = house.lamps.flatMap { it.toList() }
        drawArt(
            house.drawing.art, ground(house.left, house.x, house.sink), lamps,
            house.w / ART_HOUSE_DP, house.wall, houseRoof(), street = !rear,
        )
    }
}

/** Humean las dos primeras; las demás, solo cuando aprieta el frío. */
private fun ScenePen.drawChimneySmoke(houses: List<House>, elapsed: Float) {
    houses.forEachIndexed { i, house ->
        if (life.smoke < i || !shows(house, houses)) return@forEachIndexed
        val drawing = house.drawing
        // Un poco por encima de la chimenea, que es lo más alto de la casa.
        val chimney = Offset(house.w / ART_HOUSE_DP * drawing.chimney, -drawing.art.groundY / ART_UNITS_PER_DP) * dp
        drawSmoke(ground(house.left, house.x, house.sink) + chimney, elapsed, i * 0.37f)
    }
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

private fun ScenePen.drawChurch(base: Offset) {
    drawArt(IGLESIA, base, lamps = listOf(0.3f), inhabited = false)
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

/** El dibujo incluye la casa del farero, y la torre no cae en su centro. */
private val ScenePen.lighthouseBase get() = Offset(LIGHTHOUSE_X * dp, horizon - 72 * dp)

/** Haz del faro: barre despacio y se aparta del texto quedándose en lo alto. */
private fun ScenePen.drawBeam(elapsed: Float) {
    val lamp = lighthouseBase + Offset(8.4f * dp, -42f * dp)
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
    val x = SAILBOAT_X + SAILBOAT_SWAY * sin(cycleAngle(elapsed, 8))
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
private val STONE = Color(0xFFE2C3A0)
private val STONE_SHADE = Color(0xFF9A8290)
private val WALLS = listOf(Color(0xFFF6DDB5), Color(0xFFE9A98A), Color(0xFFF3E6CB), Color(0xFFF0C27A))

private val BEACON = Color(0xFFFF6B5E)
private val FROST_LEAF = Color(0xFFC9DCD8)

/** Lo que se hunden los edificios de atrás: más que la puerta más alta con su farol. */
private const val REAR_SINK = 16f
private const val FRONT_SINK = 8f

/** Por dónde navega el velero y cuánto se mueve, en fracción de pantalla. */
private const val SAILBOAT_X = 0.695f
private const val SAILBOAT_SWAY = 0.006f

// De fuera adentro se alternan uno de atrás, más alto, y uno de delante que lo pisa.
private val METROPOLIS_BLOCKS = listOf(
    Block(true, 10f, 22f, antenna = 125f, rear = true) { METRO_1 },
    Block(true, 31f, 24f) { METRO_3 },
    Block(true, 52f, 27f, rear = true) { METRO_2 },
    Block(true, 72f, 21f) { METRO_4 },
    Block(false, 10f, 23f, antenna = 129f, rear = true) { METRO_6 },
    Block(false, 32f, 25f) { METRO_7 },
    Block(false, 52f, 23f, rear = true) { METRO_5 },
    Block(false, 72f, 24f) { METRO_8 },
    // Hacia el centro, cada vez más bajo.
    Block(true, 91f, 24f, tiled = true, rear = true) { CIUDAD_3 },
    Block(true, 110f, 25f) { CIUDAD_4 },
    Block(false, 94f, 25f, tiled = true, rear = true) { CIUDAD_7 },
    Block(false, 113f, 24f) { CIUDAD_8 },
)

private val TOWN_BLOCKS = listOf(
    Block(true, 13f, 26f, tiled = true) { TOWN_1 },
    Block(true, 35f, 25f, tiled = true, rear = true) { TOWN_2 },
    Block(true, 55f, 24f, tiled = true) { TOWN_3 },
    Block(false, 14f, 27f, tiled = true) { TOWN_4 },
    Block(false, 37f, 25f, tiled = true, rear = true) { TOWN_5 },
    Block(false, 57f, 23f, tiled = true) { TOWN_6 },
    Block(false, 75f, 20f, tiled = true, rear = true) { TOWN_7 },
    // Hacia el centro, cada vez más bajo.
    Block(true, 88f, 20f, tiled = true) { TOWN_7 },
    Block(true, 106f, 23f, tiled = true, rear = true) { TOWN_6 },
    Block(false, 93f, 24f, tiled = true) { TOWN_3 },
    Block(false, 112f, 26f, tiled = true, rear = true) { TOWN_1 },
)

/**
 * Orden en que se apagan las ventanas de las cuatro casas del pueblo.
 *
 * A mano y no al azar: son tan pocas que podían quedar todas a oscuras a las once.
 */
internal val VILLAGE_LAMPS = listOf(0.30f to 0.72f, 0.05f to 0.55f, 0.88f to 0.18f, 0.40f to 0.62f)

/** Ancho con el que están dibujadas las casas ilustradas. */
private const val ART_HOUSE_DP = 28f

/** Con él la torre queda a 46 dp del borde. */
private const val LIGHTHOUSE_X = 37.6f

// En cada tamaño, las casas de más al borde llevan alguna ventana que aguanta
// pasadas las once: en un móvil estrecho son las únicas que se ven.
private val VILLAGE_HOUSES = listOf(
    House(true, 24f, 30f, WALLS[0], VILLAGE_LAMPS[0]),
    House(false, 36f, 33f, WALLS[3], VILLAGE_LAMPS[3], always = true),
    House(true, 67f, 27f, WALLS[1], VILLAGE_LAMPS[1], gable = true, sink = FRONT_SINK),
    House(false, 62f, 28f, WALLS[2], VILLAGE_LAMPS[2], gable = true, sink = FRONT_SINK + 2f),
    // Hacia el centro, cada vez más bajo.
    House(true, 89f, 27f, WALLS[2], 0.45f to 0.22f),
    House(false, 84f, 27f, WALLS[0], 0.35f to 0.60f),
)
private val SMALL_HAMLET_HOUSES = listOf(House(true, 23f, 26f, WALLS[0], 0.28f to 0.70f))
private val MEDIUM_HAMLET_HOUSES = listOf(
    House(false, 30f, 28f, WALLS[3], 0.68f to 0.25f),
    House(true, 44f, 27f, WALLS[2], 0.38f to 0.80f, gable = true),
)
private val LARGE_HAMLET_HOUSES = listOf(
    House(true, 20f, 28f, WALLS[1], 0.32f to 0.74f),
    House(false, 34f, 30f, WALLS[0], 0.05f to 0.58f, gable = true),
    House(false, 74f, 27f, WALLS[2], 0.66f to 0.22f),
)
private val MEDIUM_VILLAGE_HOUSES = listOf(
    House(true, 18f, 29f, WALLS[3], 0.34f to 0.76f, 0.58f to 0.12f, sink = FRONT_SINK),
    House(false, 36f, 28f, WALLS[2], 0.05f to 0.48f, 0.70f to 0.27f, gable = true, rear = true),
    House(true, 59f, 27f, WALLS[1], 0.40f to 0.66f, gable = true, sink = FRONT_SINK),
    House(false, 14f, 27f, WALLS[1], 0.62f to 0.36f, 0.18f to 0.79f, sink = FRONT_SINK),
    House(false, 58f, 26f, WALLS[0], 0.55f to 0.30f, sink = FRONT_SINK),
    // Hacia el centro, cada vez más bajo.
    House(true, 80f, 26f, WALLS[2], 0.42f to 0.73f, 0.64f to 0.21f, rear = true),
    House(true, 99f, 25f, WALLS[0], 0.31f to 0.57f, sink = FRONT_SINK),
    House(false, 77f, 26f, WALLS[3], 0.23f to 0.69f, 0.51f to 0.38f, gable = true, rear = true),
    House(false, 96f, 25f, WALLS[2], 0.65f to 0.32f, gable = true, sink = FRONT_SINK),
)
private val LARGE_VILLAGE_HOUSES = listOf(
    House(true, 13f, 28f, WALLS[1], 0.33f to 0.78f, 0.15f to 0.60f, 0.72f to 0.44f, rear = true),
    House(false, 36f, 27f, WALLS[0], 0.20f to 0.68f, 0.05f to 0.36f, 0.52f to 0.75f, gable = true, rear = true),
    House(true, 58f, 26f, WALLS[3], 0.28f to 0.64f, 0.47f to 0.80f, gable = true, rear = true),
    House(false, 14f, 27f, WALLS[3], 0.74f to 0.24f, 0.41f to 0.57f, sink = FRONT_SINK),
    House(false, 58f, 25f, WALLS[1], 0.30f to 0.65f, 0.77f to 0.50f, sink = FRONT_SINK),
    House(true, 78f, 23f, WALLS[2], 0.56f to 0.35f, gable = true, sink = FRONT_SINK),
    // Hacia el centro, cada vez más bajo.
    House(true, 97f, 26f, WALLS[1], 0.37f to 0.71f, 0.52f to 0.26f, rear = true),
    House(true, 115f, 24f, WALLS[0], 0.61f to 0.29f, sink = FRONT_SINK),
    House(false, 77f, 26f, WALLS[2], 0.44f to 0.19f, 0.67f to 0.33f, gable = true, rear = true),
    House(false, 96f, 25f, WALLS[3], 0.25f to 0.59f, gable = true, sink = FRONT_SINK),
)

/** Lo que luce toda la noche: el reloj del ayuntamiento y la linterna del faro. */
internal const val ALWAYS_LIT = 0f

/** Las tres ventanas, la esfera del reloj y sus dos agujas. */
private val TOWN_HALL_LAMPS = listOf(0.62f, 0.31f, 0.46f, ALWAYS_LIT, ALWAYS_LIT, ALWAYS_LIT)

private val SOIL = Color(0xFF9A6B4C)
private val LEAF = Color(0xFF6D9B47)
private val SPROUT = Color(0xFFE2933F)

/** Los dos edificios con chimenea, uno por lado, y a cuántos dp de su centro la llevan. */
private val TOWN_CHIMNEYS = listOf(TOWN_BLOCKS[1] to 6.8f, TOWN_BLOCKS[4] to -5f)

/** Bloques de pisos parejos y de azotea plana: lo que la separa de la grande es que no hay torres. */
private val MEDIUM_CITY_BLOCKS = listOf(
    Block(true, 15f, 30f) { MEDIA_1 },
    Block(true, 39f, 27f, rear = true) { MEDIA_2 },
    Block(true, 61f, 26f) { MEDIA_3 },
    Block(true, 80f, 21f, rear = true) { MEDIA_4 },
    Block(false, 14f, 27f) { MEDIA_6 },
    Block(false, 36f, 26f, rear = true) { MEDIA_7 },
    Block(false, 58f, 30f) { MEDIA_5 },
    Block(false, 79f, 21f, rear = true) { MEDIA_8 },
    // Hacia el centro, cada vez más bajo.
    Block(true, 100f, 24f) { CIUDAD_8 },
    Block(true, 118f, 21f, rear = true) { MEDIA_8 },
    Block(false, 94.5f, 25f) { CIUDAD_4 },
    Block(false, 113f, 21f, rear = true) { MEDIA_4 },
)

private val CITY_BLOCKS = listOf(
    Block(true, 12f, 28f, rear = true) { CIUDAD_1 },
    Block(true, 34f, 24f, tiled = true) { CIUDAD_3 },
    Block(true, 53f, 24f, rear = true) { CIUDAD_2 },
    Block(true, 73f, 25f) { CIUDAD_4 },
    Block(false, 10f, 24f, rear = true) { CIUDAD_5 },
    Block(false, 32f, 28f) { CIUDAD_6 },
    Block(false, 53f, 25f, tiled = true, rear = true) { CIUDAD_7 },
    Block(false, 72f, 24f) { CIUDAD_8 },
    // Hacia el centro, cada vez más bajo.
    Block(true, 93f, 27f, rear = true) { MEDIA_2 },
    Block(true, 112f, 26f) { MEDIA_3 },
    Block(false, 93f, 26f, rear = true) { MEDIA_7 },
    Block(false, 112f, 27f) { MEDIA_6 },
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
