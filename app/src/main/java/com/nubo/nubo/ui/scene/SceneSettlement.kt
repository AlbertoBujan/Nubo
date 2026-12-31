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
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Lo construido, que no se mueve: la fila de delante, con sus puertas. */
internal fun ScenePen.drawBuildings() {
    drawPromenade()
    drawFootShadows()
    // Antes que los edificios, que le pisan los bordes.
    drawGaps()
    val coast = spec.landscape.terrain == Terrain.COAST
    when (spec.landscape.settlement) {
        Settlement.SMALL_HAMLET -> {
            drawHouses(SMALL_HAMLET_HOUSES)
            drawArt(COBERTIZO, ground(true, SHED_X), lamps = emptyList())
        }
        Settlement.MEDIUM_HAMLET -> {
            drawVegetablePatch(ground(true, 14f, treeSink))
            drawHouses(MEDIUM_HAMLET_HOUSES)
        }
        Settlement.LARGE_HAMLET -> {
            drawArt(town.catalog.chapel.art, ground(true, CHAPEL_X), lamps = listOf(0.45f), inhabited = false)
            drawHouses(LARGE_HAMLET_HOUSES)
        }
        Settlement.VILLAGE -> drawHouses(VILLAGE_HOUSES)
        Settlement.MEDIUM_VILLAGE -> drawHouses(MEDIUM_VILLAGE_HOUSES)
        Settlement.LARGE_VILLAGE -> {
            drawHouses(LARGE_VILLAGE_HOUSES)
            drawArt(town.catalog.townHall.art, ground(true, TOWN_HALL_X, FRONT_SINK), TOWN_HALL_LAMPS)
        }
        Settlement.TOWN, Settlement.MEDIUM_CITY, Settlement.CITY, Settlement.METROPOLIS -> drawBlocks()
        Settlement.WILD -> if (coast) {
            drawArt(FARO, lighthouseBase, lamps = listOf(ALWAYS_LIT, 0.35f))
        } else {
            drawCairn(ground(true, 41f))
            if (fits(99f)) drawTent(ground(false, 82f))
        }
    }
    drawFoot()
}

/**
 * Las torres lejanas y la fila de atrás. Esta se dibuja antes que el prado, que le tapa la planta baja y la
 * puerta: así se lee como que está más lejos y no como otra casa de la misma acera.
 */
internal fun ScenePen.drawRearBuildings() {
    drawSkyline()
    drawMiddleRows()
    drawJetty()
    when (spec.landscape.settlement) {
        Settlement.VILLAGE -> if (fits(54f)) drawChurch(ground(true, 46f, REAR_SINK))
        Settlement.MEDIUM_VILLAGE -> {
            drawChurch(ground(true, 40f, REAR_SINK))
            drawHouses(MEDIUM_VILLAGE_HOUSES, rear = true)
        }
        Settlement.LARGE_VILLAGE -> drawHouses(LARGE_VILLAGE_HOUSES, rear = true)
        Settlement.TOWN -> {
            if (fits(81f)) drawChurch(ground(true, 72f, REAR_SINK))
            drawBlocks(rear = true)
        }
        Settlement.MEDIUM_CITY, Settlement.CITY, Settlement.METROPOLIS -> drawBlocks(rear = true)
        else -> Unit
    }
}

/** Lo que se mece, humea o flota; se repinta con el reloj. */
internal fun ScenePen.drawForeground(elapsed: Float) {
    val terrain = spec.landscape.terrain
    if (terrain == Terrain.COAST) {
        if (life.fishing && !spec.roughSea && fits(100f)) drawFishingBoat(elapsed)
        // El velero va entre el texto y la orilla: si no hay hueco, no sale.
        if (!spec.roughSea && fits(width / dp * 0.295f + 14f)) drawSailboat(elapsed)
    }
    when (spec.landscape.settlement) {
        Settlement.METROPOLIS -> drawBeacons(elapsed)
        Settlement.TOWN -> {
            for (lot in smokingLots()) {
                val chimney = lot.art.chimney ?: continue
                drawSmoke(baseOf(lot.block) + lot.art.fromBase(chimney) * dp, elapsed, if (lot.block.left) 0.1f else 0.5f)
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
            drawTree(ground(false, 11f, treeSink), 32f, elapsed, 0.6f)
            drawInnerTree(true, 112f, 20f, elapsed, 2f)
        }
        Settlement.SMALL_HAMLET -> {
            drawChimneySmoke(SMALL_HAMLET_HOUSES, elapsed)
            drawTree(ground(false, 20f, treeSink), 34f, elapsed, 0.6f)
            drawTree(ground(false, 46f, treeSink), 25f, elapsed, 1.9f)
            if (fits(92f)) drawTree(ground(true, 82f, treeSink), 22f, elapsed, 1.2f)
        }
        Settlement.MEDIUM_HAMLET -> {
            drawChimneySmoke(MEDIUM_HAMLET_HOUSES, elapsed)
            if (fits(76f)) drawTree(ground(false, 66f, treeSink), 28f, elapsed, 0.6f)
            if (fits(92f)) drawTree(ground(true, 82f, treeSink), 22f, elapsed, 2f)
        }
        Settlement.LARGE_HAMLET -> {
            drawChimneySmoke(LARGE_HAMLET_HOUSES, elapsed)
            drawTree(ground(false, 9f, treeSink), 28f, elapsed, 0.6f)
            if (fits(90f)) drawTree(ground(true, 78f, treeSink), 24f, elapsed, 2f)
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
    // Tierra adentro ya están los del centro; ver [drawPromenade].
    if (spec.landscape.terrain != Terrain.COAST) return
    val at = if (!left) min(x, sailingLimit + 2f) else x
    if (fits(at + height / 3)) drawTree(ground(left, at), height, elapsed, phase)
}

/** Si cabe lo que llega a [reach] dp de su borde: por la derecha de la costa navega el velero. */
private fun ScenePen.hasRoom(left: Boolean, reach: Float) =
    fits(reach) && (left || spec.landscape.terrain != Terrain.COAST || reach <= sailingLimit)

/** Hasta dónde se construye por la derecha en la costa, en dp desde el borde: lo que deja libre el velero. */
internal val ScenePen.sailingLimit
    get() = min(107f, width / dp * (1f - SAILBOAT_X - SAILBOAT_SWAY) - 14f)

/** Hasta dónde llega lo construido en un lado, en dp desde su borde. */
internal fun ScenePen.builtReach(left: Boolean): Float {
    val blocks = blocksOf(spec.landscape.settlement)
    val houses = housesOf(spec.landscape.settlement)
    val reaches = blocks.filter { it.left == left && shows(it, blocks) }.map { it.reach } +
        houses.filter { it.left == left && shows(it, houses) }.map { it.reach }
    return maxOf(reaches.maxOrNull() ?: 0f, if (left) singleReach() else 0f)
}

/** Hasta dónde llega por la izquierda lo que se dibuja aparte: iglesia, capilla, ayuntamiento o cobertizo. */
private fun ScenePen.singleReach(): Float {
    fun SceneArt.reach(x: Float) = x + widthDp / 2
    val catalog = town.catalog
    return when (spec.landscape.settlement) {
        Settlement.SMALL_HAMLET -> COBERTIZO.reach(SHED_X)
        Settlement.LARGE_HAMLET -> catalog.chapel.art.reach(CHAPEL_X)
        Settlement.VILLAGE -> if (fits(54f)) catalog.church.art.reach(46f) else 0f
        Settlement.MEDIUM_VILLAGE -> catalog.church.art.reach(40f)
        Settlement.LARGE_VILLAGE -> catalog.townHall.art.reach(TOWN_HALL_X)
        Settlement.TOWN -> if (fits(81f)) catalog.church.art.reach(72f) else 0f
        else -> 0f
    }
}

internal val ScenePen.town get() = light.town

/** Los solares de una ciudad; las menores van con [housesOf]. */
internal fun blocksOf(settlement: Settlement) = when (settlement) {
    Settlement.TOWN -> TOWN_BLOCKS
    Settlement.MEDIUM_CITY -> MEDIUM_CITY_BLOCKS
    Settlement.CITY -> CITY_BLOCKS
    Settlement.METROPOLIS -> METROPOLIS_BLOCKS
    else -> emptyList()
}

internal fun housesOf(settlement: Settlement) = when (settlement) {
    Settlement.SMALL_HAMLET -> SMALL_HAMLET_HOUSES
    Settlement.MEDIUM_HAMLET -> MEDIUM_HAMLET_HOUSES
    Settlement.LARGE_HAMLET -> LARGE_HAMLET_HOUSES
    Settlement.VILLAGE -> VILLAGE_HOUSES
    Settlement.MEDIUM_VILLAGE -> MEDIUM_VILLAGE_HOUSES
    Settlement.LARGE_VILLAGE -> LARGE_VILLAGE_HOUSES
    else -> emptyList()
}

private val ScenePen.snowy get() = spec.weather.isSnow

// ── Ciudad ──────────────────────────────────────────────────────────────────

/** Un solar: a qué distancia del borde va su centro y cuánto miden de ancho y de alto los edificios que admite, en dp. */
internal class Block(
    val left: Boolean,
    val x: Float,
    val w: Float,
    val h: Float,
    val kind: BlockKind,
    /** En la fila de atrás. */
    val rear: Boolean = false,
) {
    val reach get() = x + w / 2
}

/** El del borde sale siempre, como en las casas. */
private fun ScenePen.shows(block: Block, blocks: List<Block>) =
    hasRoom(block.left, block.reach) || block.reach == blocks.minOf { it.reach }

private fun ScenePen.drawBlocks(rear: Boolean = false) {
    val blocks = blocksOf(spec.landscape.settlement)
    town.blocks.forEachIndexed { i, lot -> if (lot.block.rear == rear && shows(lot.block, blocks)) drawLot(lot, i) }
}

/** Los de delante se plantan más abajo, y los de atrás se hunden tras la loma. */
private fun ScenePen.baseOf(block: Block) =
    ground(block.left, block.x, if (block.rear) REAR_SINK else FRONT_SINK)

/** Luces rojas de las antenas, que laten. */
private fun ScenePen.drawBeacons(elapsed: Float) {
    town.blocks.forEachIndexed { i, lot ->
        val antenna = lot.art.antenna
        if (antenna == null || !shows(lot.block, METROPOLIS_BLOCKS)) return@forEachIndexed
        val tip = baseOf(lot.block) + lot.art.fromBase(antenna) * dp
        val pulse = 0.5f + 0.5f * sin(cycleAngle(elapsed, 200) + i)
        scope.drawCircle(BEACON.copy(alpha = 0.35f * pulse), 5f * dp, tip)
        scope.drawCircle(BEACON.copy(alpha = 0.45f + 0.55f * pulse), 1.9f * dp, tip)
    }
}

/** [seed] fija el orden en que se apagan sus ventanas. */
private fun ScenePen.drawLot(lot: Lot, seed: Int) {
    val random = Random(seed)
    val lamps = lot.art.windows.map { random.nextFloat() }
    drawArt(
        lot.art, baseOf(lot.block), lamps, wall = lot.wall,
        roof = if (lot.model.tiled) houseRoof() else null, street = !lot.block.rear,
    )
}

/** Los edificios que humean en la ciudad pequeña: uno por lado, de los que se dibujan. */
internal fun ScenePen.smokingLots(): List<Lot> = listOf(true, false).mapNotNull { left ->
    town.blocks.firstOrNull { it.block.left == left && it.art.chimney != null && shows(it.block, TOWN_BLOCKS) }
}

/** Tapa lo que se vería del prado entre dos edificios de delante, y entre el primero y el borde. */
private fun ScenePen.drawGaps() {
    // En las aldeas las casas van sueltas: entre ellas sí hay campo.
    if (spec.landscape.settlement < Settlement.VILLAGE) return
    for (left in listOf(true, false)) {
        val fronts = frontsOf(left)
        // Un sorteo por lado: que quepa menos en uno no cambia el otro.
        val random = spec.randomFor(if (left) 1 else 2)
        var previous: SceneDecor? = null
        for (gap in gapsBetween(fronts)) {
            val pieces = ceil(gap.width / MAX_GAP_PIECE_DP).toInt()
            val each = gap.width / pieces + GAP_TUCK_DP
            repeat(pieces) { i ->
                val piece = town.catalog.gaps.filter { it !== previous }.random(random)
                previous = piece
                // Si el hueco es más estrecho que la pieza, el resto queda tras los vecinos o fuera de la pantalla.
                val wide = each.coerceAtLeast(piece.solidWidth / ART_UNITS_PER_DP * MIN_GAP_STRETCH)
                val x = if (gap.from <= 0f && pieces == 1) gap.to + GAP_TUCK_DP / 2 - wide / 2 else gap.from + gap.width * (i + 0.5f) / pieces
                drawGapPiece(piece, ground(left, x, gap.sink + GAP_SINK), wide)
            }
        }
    }
}

/** Las fachadas de delante que se ven en un lado. */
internal fun ScenePen.frontsOf(left: Boolean): List<Front> {
    val settlement = spec.landscape.settlement
    val blocks = blocksOf(settlement)
    val houses = housesOf(settlement)
    fun landmark(x: Float, sink: Float, art: SceneArt) = Front(x, art.widthDp, sink, art)
    return blocks.zip(town.blocks)
        .filter { (block, _) -> block.left == left && !block.rear && shows(block, blocks) }
        .map { (block, lot) -> Front(block.x, lot.art.widthDp, FRONT_SINK, lot.art) } +
        houses.filter { it.left == left && !it.rear && shows(it, houses) }.map {
            Front(it.x, it.w, it.sink, town.homes.getValue(it).model.art, it.w / ART_HOUSE_DP)
        } + when {
            !left -> emptyList()
            settlement == Settlement.LARGE_VILLAGE -> listOf(landmark(TOWN_HALL_X, FRONT_SINK, town.catalog.townHall.art))
            settlement == Settlement.SMALL_HAMLET -> listOf(landmark(SHED_X, 4f, COBERTIZO))
            settlement == Settlement.LARGE_HAMLET -> listOf(landmark(CHAPEL_X, 4f, town.catalog.chapel.art))
            else -> emptyList()
        }
}

internal class Gap(val from: Float, val to: Float, val sink: Float) {
    val width get() = to - from
}

/** Los huecos que dejan las fachadas de un lado, del borde al centro. Los muy anchos son campo abierto. */
internal fun gapsBetween(fronts: List<Front>): List<Gap> = buildList {
    var end = 0f
    var sink: Float? = null
    for (front in fronts.sortedBy { it.x }) {
        val start = front.x - front.w / 2
        if (start - end in MIN_GAP_DP..MAX_GAP_DP) add(Gap(end, start, ((sink ?: front.sink) + front.sink) / 2))
        end = maxOf(end, front.x + front.w / 2)
        sink = front.sink
    }
}

// ── Pueblo ──────────────────────────────────────────────────────────────────

/** Color de los tejados: teja, y pizarra en la montaña. */
internal fun ScenePen.houseRoof() = if (spec.landscape.terrain == Terrain.MOUNTAIN) SLATE else ROOF

/** Una casa: a qué distancia de su borde va el centro y cuánto mide de ancho, en dp. */
internal class House(
    val left: Boolean,
    val x: Float,
    val w: Float,
    /** Cuándo se apagan las dos ventanas de cada planta, de arriba abajo; ver [VILLAGE_LAMPS]. */
    vararg val lamps: Pair<Float, Float>,
    /** Sale aunque roce el texto. */
    val always: Boolean = false,
    /** En la fila de atrás. */
    val rear: Boolean = false,
    /** Cuánto baja su pie: las de delante, más. */
    val sink: Float = if (rear) REAR_SINK else 4f,
) {
    val reach get() = x + w / 2
}

/** La del borde sale siempre: con la letra muy grande podía no caber ninguna. */
private fun ScenePen.shows(house: House, houses: List<House>) =
    house.always || hasRoom(house.left, house.reach) || house.reach == houses.minOf { it.reach }

private fun ScenePen.drawHouses(houses: List<House>, rear: Boolean = false) {
    // De atrás adelante: las que se pisan van a distinta altura.
    for (house in houses.sortedBy { it.sink }) {
        if (house.rear != rear || !shows(house, houses)) continue
        val home = town.homes.getValue(house)
        // Hay casas con alguna ventana más de dos por planta: repiten la hora de otra.
        val hours = house.lamps.flatMap { it.toList() }
        val lamps = List(home.model.art.windows.size) { hours[it % hours.size] }
        drawArt(
            home.model.art, ground(house.left, house.x, house.sink), lamps,
            house.w / ART_HOUSE_DP, home.wall, if (home.model.tiled) houseRoof() else null, street = !rear,
        )
    }
}

/** Humean las dos primeras; las demás, solo cuando aprieta el frío. */
private fun ScenePen.drawChimneySmoke(houses: List<House>, elapsed: Float) {
    houses.forEachIndexed { i, house ->
        if (life.smoke < i || !shows(house, houses)) return@forEachIndexed
        val art = town.homes.getValue(house).model.art
        val mouth = art.fromBase(art.chimney ?: return@forEachIndexed)
        val chimney = Offset(house.w / ART_HOUSE_DP * mouth.x, mouth.y) * dp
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
    drawArt(town.catalog.church.art, base, lamps = listOf(0.3f), inhabited = false)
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
internal val ScenePen.lighthouseBase: Offset
    get() {
        val land = light.coast.left
        // El lado que da al agua es el más bajo: apoyado en él, no queda ninguno en el aire.
        val reach = limited(land.reach)
        val brink = land.shape.brink
        // En pantallas estrechas la tierra entra menos: se arrima al borde para no quedar en la pared.
        val x = min(LIGHTHOUSE_X, brink * reach - LIGHTHOUSE_HALF_DP).coerceAtLeast(MIN_LIGHTHOUSE_X)
        val low = land.heightAt(min((x + LIGHTHOUSE_HALF_DP) / reach, brink))
        return Offset(x * dp, horizon - low * dp)
    }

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

internal inline fun rotate(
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

private val BEACON = Color(0xFFFF6B5E)
private val FROST_LEAF = Color(0xFFC9DCD8)

/** Lo que se hunden los edificios de atrás: más que la puerta más alta con su farol. */
private const val REAR_SINK = 16f
private const val FRONT_SINK = 8f

/** Los huecos menores no se ven, y los mayores son campo abierto. */
private const val MIN_GAP_DP = 1f
private const val MAX_GAP_DP = 36f

/** Una pieza de hueco baja menos que las fachadas, y se mete un poco tras ellas. */
private const val GAP_SINK = 4f
private const val GAP_TUCK_DP = 2f
private const val MIN_GAP_STRETCH = 0.8f
private const val MAX_GAP_PIECE_DP = 22f

private const val TOWN_HALL_X = 36f
private const val CHAPEL_X = 47f
private const val SHED_X = 50f

/** Por dónde navega el velero y cuánto se mueve, en fracción de pantalla. */
private const val SAILBOAT_X = 0.695f
private const val SAILBOAT_SWAY = 0.006f

// De fuera adentro se alternan uno de atrás, más alto, y uno de delante que lo pisa.
private val METROPOLIS_BLOCKS = listOf(
    Block(true, 10f, 22f, 127f, BlockKind.TOWER, rear = true),
    Block(true, 31f, 24f, 90f, BlockKind.TOWER),
    Block(true, 52f, 27f, 97f, BlockKind.TOWER, rear = true),
    Block(true, 72f, 21f, 70f, BlockKind.TOWER),
    Block(false, 10f, 23f, 131f, BlockKind.TOWER, rear = true),
    Block(false, 32f, 25f, 83f, BlockKind.TOWER),
    Block(false, 52f, 23f, 114f, BlockKind.TOWER, rear = true),
    Block(false, 72f, 24f, 73f, BlockKind.TOWER),
    // Hacia el centro, cada vez más bajo.
    Block(true, 91f, 24f, 70f, BlockKind.BLOCK, rear = true),
    Block(true, 110f, 25f, 58f, BlockKind.BLOCK),
    Block(false, 94f, 25f, 73f, BlockKind.BLOCK, rear = true),
    Block(false, 113f, 24f, 48f, BlockKind.BLOCK),
)

private val TOWN_BLOCKS = listOf(
    Block(true, 13f, 26f, 55f, BlockKind.TOWN),
    Block(true, 35f, 25f, 76f, BlockKind.BLOCK, rear = true),
    Block(true, 55f, 24f, 48f, BlockKind.TOWN),
    Block(false, 14f, 27f, 59f, BlockKind.TOWN),
    Block(false, 37f, 25f, 78f, BlockKind.BLOCK, rear = true),
    Block(false, 57f, 23f, 56f, BlockKind.TOWN),
    Block(false, 75f, 20f, 46f, BlockKind.TOWN, rear = true),
    // Hacia el centro, cada vez más bajo.
    Block(true, 88f, 20f, 46f, BlockKind.TOWN),
    Block(true, 106f, 23f, 56f, BlockKind.TOWN, rear = true),
    Block(false, 93f, 24f, 48f, BlockKind.TOWN),
    Block(false, 112f, 26f, 55f, BlockKind.TOWN, rear = true),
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
private const val LIGHTHOUSE_HALF_DP = 14f
private const val MIN_LIGHTHOUSE_X = 28f

// En cada tamaño, las casas de más al borde llevan alguna ventana que aguanta
// pasadas las once: en un móvil estrecho son las únicas que se ven.
private val VILLAGE_HOUSES = listOf(
    House(true, 24f, 30f, VILLAGE_LAMPS[0]),
    House(false, 36f, 33f, VILLAGE_LAMPS[3], always = true),
    House(true, 67f, 27f, VILLAGE_LAMPS[1], sink = FRONT_SINK),
    House(false, 62f, 28f, VILLAGE_LAMPS[2], sink = FRONT_SINK + 2f),
    // Hacia el centro, cada vez más bajo.
    House(true, 89f, 27f, 0.45f to 0.22f),
    House(false, 84f, 27f, 0.35f to 0.60f),
)
private val SMALL_HAMLET_HOUSES = listOf(House(true, 23f, 26f, 0.28f to 0.70f))
private val MEDIUM_HAMLET_HOUSES = listOf(
    House(false, 30f, 28f, 0.68f to 0.25f),
    House(true, 44f, 27f, 0.38f to 0.80f),
)
private val LARGE_HAMLET_HOUSES = listOf(
    House(true, 20f, 28f, 0.24f to 0.74f),
    House(false, 34f, 30f, 0.05f to 0.58f),
    House(false, 74f, 27f, 0.66f to 0.22f),
)
private val MEDIUM_VILLAGE_HOUSES = listOf(
    House(true, 18f, 29f, 0.34f to 0.76f, 0.58f to 0.12f, sink = FRONT_SINK),
    House(false, 36f, 28f, 0.05f to 0.48f, 0.70f to 0.27f, rear = true),
    House(true, 59f, 27f, 0.40f to 0.66f, sink = FRONT_SINK),
    House(false, 14f, 27f, 0.62f to 0.36f, 0.18f to 0.79f, sink = FRONT_SINK),
    House(false, 58f, 26f, 0.55f to 0.30f, sink = FRONT_SINK),
    // Hacia el centro, cada vez más bajo.
    House(true, 80f, 26f, 0.42f to 0.73f, 0.64f to 0.21f, rear = true),
    House(true, 99f, 25f, 0.31f to 0.57f, sink = FRONT_SINK),
    House(false, 77f, 26f, 0.23f to 0.69f, 0.51f to 0.38f, rear = true),
    House(false, 96f, 25f, 0.65f to 0.32f, sink = FRONT_SINK),
)
private val LARGE_VILLAGE_HOUSES = listOf(
    House(true, 13f, 28f, 0.33f to 0.78f, 0.15f to 0.60f, 0.72f to 0.44f, rear = true),
    House(false, 36f, 27f, 0.20f to 0.68f, 0.05f to 0.36f, 0.52f to 0.75f, rear = true),
    House(true, 58f, 26f, 0.28f to 0.64f, 0.47f to 0.80f, rear = true),
    House(false, 14f, 27f, 0.74f to 0.24f, 0.41f to 0.57f, sink = FRONT_SINK),
    House(false, 58f, 25f, 0.30f to 0.65f, 0.77f to 0.50f, sink = FRONT_SINK),
    House(true, 78f, 23f, 0.56f to 0.35f, sink = FRONT_SINK),
    // Hacia el centro, cada vez más bajo.
    House(true, 97f, 26f, 0.37f to 0.71f, 0.52f to 0.26f, rear = true),
    House(true, 115f, 24f, 0.61f to 0.29f, sink = FRONT_SINK),
    House(false, 77f, 26f, 0.44f to 0.19f, 0.67f to 0.33f, rear = true),
    House(false, 96f, 25f, 0.25f to 0.59f, sink = FRONT_SINK),
)

/** Lo que luce toda la noche: el reloj del ayuntamiento y la linterna del faro. */
internal const val ALWAYS_LIT = 0f

/** Las tres ventanas, la esfera del reloj y sus dos agujas. */
private val TOWN_HALL_LAMPS = listOf(0.62f, 0.31f, 0.46f, ALWAYS_LIT, ALWAYS_LIT, ALWAYS_LIT)

private val SOIL = Color(0xFF9A6B4C)
private val LEAF = Color(0xFF6D9B47)
private val SPROUT = Color(0xFFE2933F)

/** Bloques de pisos parejos y de azotea plana: lo que la separa de la grande es que no hay torres. */
private val MEDIUM_CITY_BLOCKS = listOf(
    Block(true, 15f, 30f, 66f, BlockKind.BLOCK),
    Block(true, 39f, 27f, 86f, BlockKind.BLOCK, rear = true),
    Block(true, 61f, 26f, 53f, BlockKind.BLOCK),
    Block(true, 80f, 21f, 66f, BlockKind.BLOCK, rear = true),
    Block(false, 14f, 27f, 55f, BlockKind.BLOCK),
    Block(false, 36f, 26f, 90f, BlockKind.BLOCK, rear = true),
    Block(false, 58f, 30f, 60f, BlockKind.BLOCK),
    Block(false, 79f, 21f, 68f, BlockKind.BLOCK, rear = true),
    // Hacia el centro, cada vez más bajo.
    Block(true, 100f, 24f, 48f, BlockKind.BLOCK),
    Block(true, 118f, 21f, 57f, BlockKind.BLOCK, rear = true),
    Block(false, 94.5f, 25f, 58f, BlockKind.BLOCK),
    Block(false, 113f, 21f, 54f, BlockKind.BLOCK, rear = true),
)

private val CITY_BLOCKS = listOf(
    Block(true, 12f, 28f, 84f, BlockKind.BLOCK, rear = true),
    Block(true, 34f, 24f, 70f, BlockKind.BLOCK),
    Block(true, 53f, 24f, 85f, BlockKind.BLOCK, rear = true),
    Block(true, 73f, 25f, 58f, BlockKind.BLOCK),
    Block(false, 10f, 24f, 96f, BlockKind.BLOCK, rear = true),
    Block(false, 32f, 28f, 69f, BlockKind.BLOCK),
    Block(false, 53f, 25f, 73f, BlockKind.BLOCK, rear = true),
    Block(false, 72f, 24f, 48f, BlockKind.BLOCK),
    // Hacia el centro, cada vez más bajo.
    Block(true, 93f, 27f, 70f, BlockKind.BLOCK, rear = true),
    Block(true, 112f, 26f, 53f, BlockKind.BLOCK),
    Block(false, 93f, 26f, 70f, BlockKind.BLOCK, rear = true),
    Block(false, 112f, 27f, 55f, BlockKind.BLOCK),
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
