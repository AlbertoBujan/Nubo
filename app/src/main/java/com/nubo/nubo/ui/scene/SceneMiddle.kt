package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Una hilera de edificios entre el fondo y los de delante.
 *
 * Son los mismos dibujos, reducidos y con bruma: cuanto más lejos, más pequeños y apagados.
 */
internal class MiddleRow(
    val scale: Float,
    /** Cuánto se apoya por debajo del prado, en dp; negativo, por encima. */
    val sink: Float,
    /** Bruma en los bordes y en el centro, de 0 a 1: detrás del texto no puede haber nada claro. */
    val mistAside: Float,
    val mistCenter: Float,
    /** Casas de cuántas plantas, contando desde cero. */
    val homes: IntRange = IntRange.EMPTY,
    val kinds: List<BlockKind> = emptyList(),
    /** Alto en dp junto al texto y en los bordes de la pantalla. Cero: el que tenga cada casa. */
    val low: Float = 0f,
    val tall: Float = 0f,
    /** Cuánto varía el alto de un edificio a otro, de 0 a 1. */
    val uneven: Float = 0.18f,
    /** 1, pared con pared; menos, casas sueltas entre campos y árboles. */
    val density: Float = 1f,
)

/** Las hileras de cada tamaño, de lejos a cerca. Cada una tapa el pie de la anterior. */
internal fun middleRows(settlement: Settlement): List<MiddleRow> = when (settlement) {
    Settlement.WILD -> emptyList()
    Settlement.SMALL_HAMLET -> countryside(0..0, 0.20f)
    Settlement.MEDIUM_HAMLET -> countryside(0..0, 0.32f)
    Settlement.LARGE_HAMLET -> countryside(0..1, 0.44f)
    Settlement.VILLAGE -> countryside(0..1, 0.60f)
    Settlement.MEDIUM_VILLAGE -> countryside(0..2, 0.74f)
    Settlement.LARGE_VILLAGE -> countryside(1..2, 0.88f)
    Settlement.TOWN -> TOWN_ROWS
    Settlement.MEDIUM_CITY -> MEDIUM_CITY_ROWS
    Settlement.CITY, Settlement.METROPOLIS -> CITY_ROWS
}

private fun countryside(homes: IntRange, density: Float) = listOf(
    MiddleRow(0.40f, -25f, 0.66f, 0.80f, homes, density = density * 0.85f),
    MiddleRow(0.52f, -14f, 0.48f, 0.70f, homes, density = density),
    MiddleRow(0.66f, -3f, 0.26f, 0.54f, homes, density = density),
)

private val TOWN_ROWS = listOf(
    MiddleRow(0.46f, -20f, 0.66f, 0.84f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK), low = 34f, tall = 50f, uneven = 0.25f),
    MiddleRow(0.56f, -8f, 0.44f, 0.70f, 1..2, listOf(BlockKind.TOWN), low = 30f, tall = 44f),
    MiddleRow(0.66f, 4f, 0.22f, 0.50f, 1..2, listOf(BlockKind.TOWN), low = 28f, tall = 42f),
)
private val MEDIUM_CITY_ROWS = listOf(
    MiddleRow(0.46f, -20f, 0.66f, 0.84f, kinds = listOf(BlockKind.BLOCK, BlockKind.TOWER), low = 40f, tall = 58f, uneven = 0.25f),
    MiddleRow(0.56f, -8f, 0.44f, 0.70f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK), low = 34f, tall = 52f),
    MiddleRow(0.66f, 4f, 0.22f, 0.50f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK), low = 30f, tall = 48f),
)
private val CITY_ROWS = listOf(
    MiddleRow(0.46f, -20f, 0.66f, 0.84f, kinds = listOf(BlockKind.BLOCK, BlockKind.TOWER), low = 46f, tall = 66f),
    MiddleRow(0.56f, -8f, 0.44f, 0.70f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK, BlockKind.TOWER), low = 36f, tall = 58f),
    MiddleRow(0.66f, 4f, 0.22f, 0.50f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK), low = 30f, tall = 50f),
)

/** Algo de una hilera: un edificio o, en un claro, un árbol. [x] es su centro, en dp. */
internal class MiddleLot(val x: Float, val model: Model?, val wall: Color?, val seed: Int, val tree: SceneDecor? = null)

/** Llena una hilera de lado a lado. [height] es el alto que toca en cada sitio, en dp. */
internal fun middleLots(
    widthDp: Float,
    row: MiddleRow,
    catalog: Catalog,
    random: Random,
    trees: List<SceneDecor> = catalog.promenade,
    height: (Float) -> Float = { row.low + (row.tall - row.low) * asideOf(it, widthDp) },
): List<MiddleLot> = buildList {
    // Solo los de la región: los rascacielos que se repiten en todas ya están delante.
    val models = (row.homes.flatMap { catalog.houses[it] } + row.kinds.flatMap(catalog::of)).distinct().filter { it.local }
    val used = mutableMapOf<Model, Int>()
    var last: Model? = null
    var x = -random.nextFloat() * 14f
    while (x < widthDp) {
        if (random.nextFloat() > row.density) {
            // Un claro, con algún árbol.
            val clearing = 9f + 11f * random.nextFloat()
            if (random.nextFloat() < TREE_SHARE) {
                add(MiddleLot(x + clearing / 2, null, null, random.nextInt(), trees.random(random)))
            }
            x += clearing
            continue
        }
        val wanted = height(x + 8f) * (1f - row.uneven + 2 * row.uneven * random.nextFloat())
        val model = models.filter { it != last }.minBy {
            val misfit = if (row.tall > 0f) abs(it.art.heightDp * row.scale - wanted) else 0f
            misfit + random.nextFloat() * 9f + (used[it] ?: 0) * if (row.tall > 0f) 14f else 3f
        }
        last = model
        used[model] = (used[model] ?: 0) + 1
        val w = model.art.widthDp * row.scale
        val wall = catalog.walls.random(random).takeIf { random.nextFloat() < 0.6f && model.art.wall.size == 1 }
        add(MiddleLot(x + w / 2, model, wall, random.nextInt()))
        x += w - 0.4f
    }
}

/** 0 bajo el texto y 1 en los bordes. */
private fun asideOf(xDp: Float, widthDp: Float) = ((abs(xDp / widthDp - 0.5f) - 0.12f) / 0.3f).coerceIn(0f, 1f)

/** Une la población con su fondo y llena el centro. */
internal fun ScenePen.drawMiddleRows() {
    val settlement = spec.landscape.settlement
    if (spec.landscape.terrain == Terrain.COAST) {
        if (settlement >= Settlement.CITY) QUAYS.forEachIndexed { i, quay -> drawQuay(quay, spec.randomFor(12 + i)) }
        return
    }
    middleRows(settlement).forEachIndexed { i, row ->
        if (i == 1 && hasLandmark) {
            drawLandmark(width * landmarkX(), groundAt(width * landmarkX()) - 12f * dp, LANDMARK_DP)
        }
        // Las casas sueltas se apoyan en su campo.
        if (row.density < 1f) drawField(row, i)
        for (lot in middleLots(width / dp, row, town.catalog, spec.randomFor(12 + i), treesOf(spec))) {
            drawMiddleLot(lot, row, fieldAt(lot.x * dp, row, i) + if (row.density < 1f) 2f * dp else 0f)
        }
    }
}

/** En las demás ya hay una iglesia entre las casas de delante. */
private val ScenePen.hasLandmark
    get() = spec.landscape.settlement == Settlement.LARGE_VILLAGE || spec.landscape.settlement >= Settlement.MEDIUM_CITY

/** Altura en la que se apoya una hilera: sigue el prado y, si es campo, con sus ondas. */
private fun ScenePen.fieldAt(x: Float, row: MiddleRow, index: Int): Float {
    val wave = if (row.density < 1f) 2.5f * sin(x / width * 9f + index * 2.3f + (spec.decor % 7)) else 0f
    return groundAt(x) + (row.sink + wave) * dp
}

private fun ScenePen.drawField(row: MiddleRow, index: Int) {
    val steps = 48
    val field = Path().apply {
        for (i in 0..steps) {
            val x = width * i / steps
            if (i == 0) moveTo(x, fieldAt(x, row, index)) else lineTo(x, fieldAt(x, row, index))
        }
        lineTo(width, horizon + FIELD_DEPTH_DP * dp)
        lineTo(0f, horizon + FIELD_DEPTH_DP * dp)
        close()
    }
    scope.drawPath(field, misty(light.tint(meadowColors()[0]), row.mistCenter - 0.08f))
}

private fun ScenePen.drawMiddleLot(lot: MiddleLot, row: MiddleRow, y: Float) {
    val base = Offset(lot.x * dp, y)
    val mist = row.mistCenter + (row.mistAside - row.mistCenter) * asideOf(lot.x, width / dp)
    val random = Random(lot.seed)
    if (lot.tree != null) {
        val unit = row.scale * (0.8f + 0.5f * random.nextFloat()) * dp / ART_UNITS_PER_DP
        drawDecor(lot.tree, base, unit, unit, mist = mist)
        return
    }
    val art = lot.model!!.art
    drawArt(
        art, base,
        lamps = art.windows.map { random.nextFloat() },
        wall = lot.wall,
        roof = if (lot.model.tiled) houseRoof() else null,
        inhabited = false, street = false,
        scale = row.scale,
        mist = mist,
    )
}

// ── Costa: la población sigue por los dos lados y el mar queda abierto ──────

/** Tierra que se aleja por los dos lados, cada vez más baja, hasta dejar libre el horizonte. */
internal class Cape(val row: MiddleRow, val left: Float, val right: Float)

/**
 * Los cabos de una población, de lejos a cerca: hasta dónde entran, en fracción del ancho.
 *
 * Nunca se juntan. Con la ciudad de lado a lado, el mar parecía un lago.
 */
internal fun capesOf(settlement: Settlement): List<Cape> {
    val own = middleRows(settlement)
    if (own.isEmpty()) return emptyList()
    val far = own[0]
    val near = own[2]
    val dense = far.density == 1f
    fun row(of: MiddleRow, scale: Float, aside: Float, center: Float) = MiddleRow(
        // En la punta de una ciudad, casas bajas: con bloques acababa en un corte.
        scale, 0f, aside, center, if (dense) 0..1 else of.homes, of.kinds,
        low = 7f * of.tall / 50f, tall = 36f * of.tall / 50f, uneven = 0.35f, density = of.density,
    )
    return listOf(
        Cape(row(far, 0.34f, 0.66f, 0.80f), if (dense) 0.38f else 0.35f, if (dense) 0.285f else 0.27f),
        Cape(row(near, 0.40f, 0.46f, 0.66f), if (dense) 0.33f else 0.30f, if (dense) 0.25f else 0.23f),
    )
}

/** Se dibuja antes que el mar, que le tapa el pie. */
internal fun ScenePen.drawCapes() {
    val widthDp = width / dp
    capesOf(spec.landscape.settlement).forEachIndexed { i, cape ->
        for (left in listOf(true, false)) {
            val reach = (if (left) cape.left else cape.right) * widthDp
            val y = horizon + (SEA_TOP + 2f) * dp
            fun x(fromEdge: Float) = if (left) fromEdge else widthDp - fromEdge

            // La punta sigue un poco más allá de la última casa.
            val tip = reach + CAPE_TIP_DP
            val land = Path().apply {
                moveTo(x(0f) * dp, y)
                for (step in 0..12) {
                    val along = step / 12f
                    lineTo(x(tip * along) * dp, y - CAPE_DP * (1f - along * along) * dp)
                }
                lineTo(x(tip) * dp, y)
                close()
            }
            scope.drawPath(land, misty(light.tint(meadowColors()[0]), cape.row.mistCenter - 0.08f))

            val random = spec.randomFor(14 + i * 2 + if (left) 0 else 1)
            for (lot in middleLots(reach, cape.row, town.catalog, random) { capeHeight(cape, it / reach) }) {
                val half = (lot.model?.art?.widthDp ?: 0f) * cape.row.scale / 2
                if (lot.x + half > reach) continue
                val base = y - if (cape.row.density < 1f) CAPE_DP * 0.5f * (1f - lot.x / tip) * dp else 0f
                drawMiddleLot(MiddleLot(x(lot.x), lot.model, lot.wall, lot.seed, lot.tree), cape.row, base)
            }
        }
    }
}

/** Alto que toca a [along] del borde, de 0 a 1 en la punta. */
private fun capeHeight(cape: Cape, along: Float) = cape.row.tall + (cape.row.low - cape.row.tall) * along

/** Si las casas de un cabo tapan un punto a [above] dp sobre el mar, en [x] de 0 a 1. */
internal fun ScenePen.isBehindCape(x: Float, above: Float): Boolean = capesOf(spec.landscape.settlement).any { cape ->
    val reach = if (x < 0.5f) cape.left else cape.right
    val along = minOf(x, 1f - x) / reach
    cape.row.density == 1f && along < 0.95f && above < capeHeight(cape, along) * (1f - cape.row.uneven)
}

/** Un muelle con edificios que entra en el agua por los dos lados. [top] va en dp desde el horizonte. */
internal class Quay(val row: MiddleRow, val top: Float, val left: Float, val right: Float)

/** Hasta dónde llegan los edificios de un muelle, en dp desde el borde. Por la derecha navega el velero. */
internal fun ScenePen.quayReach(quay: Quay, left: Boolean): Float =
    if (left) limited(quay.left) else minOf(limited(quay.right), sailingLimit - QUAY_MARGIN_DP)

/** Donde acaba lo construido en el agua por la izquierda, en dp: más allá faena el pesquero. */
internal fun ScenePen.leftQuayEnd(): Float =
    if (spec.landscape.settlement < Settlement.CITY) 0f else QUAYS.maxOf { quayReach(it, left = true) } + QUAY_MARGIN_DP

private fun ScenePen.drawQuay(quay: Quay, random: Random) {
    val widthDp = width / dp
    val lots = middleLots(widthDp, quay.row, town.catalog, random)
    val y = horizon + quay.top * dp
    for (left in listOf(true, false)) {
        val reach = quayReach(quay, left)
        fun reachOf(lot: MiddleLot) =
            (if (left) lot.x else widthDp - lot.x) + lot.model!!.art.widthDp * quay.row.scale / 2
        val side = lots.filter { reachOf(it) <= reach }
        val end = (side.maxOfOrNull { reachOf(it) } ?: continue) + QUAY_MARGIN_DP
        side.forEach { drawMiddleLot(it, quay.row, y) }
        val from = if (left) Offset(0f, y) else Offset(width - end * dp, y)
        scope.drawRect(misty(light.tint(PAVEMENT), quay.row.mistAside), from, Size(end * dp, QUAY_DP * dp))
        val edge = misty(light.ink, quay.row.mistAside)
        scope.drawLine(edge, from, from + Offset(end * dp, 0f), dp)
        scope.drawLine(edge, from + Offset(0f, QUAY_DP * dp), from + Offset(end * dp, QUAY_DP * dp), dp)
    }
}

/** De lejos a cerca. */
internal val QUAYS = listOf(
    Quay(
        MiddleRow(0.46f, 0f, 0.42f, 0.62f, kinds = listOf(BlockKind.BLOCK, BlockKind.TOWER), low = 34f, tall = 58f),
        top = -45f, left = 132f, right = 108f,
    ),
    Quay(
        MiddleRow(0.58f, 0f, 0.24f, 0.44f, kinds = listOf(BlockKind.TOWN, BlockKind.BLOCK), low = 34f, tall = 58f),
        top = -31f, left = 127f, right = 104f,
    ),
)

/** El templo, la mezquita o la iglesia de la región, que asoma entre las hileras a un lado del centro. */
private fun ScenePen.drawLandmark(x: Float, y: Float, heightDp: Float) {
    val random = spec.randomFor(20)
    val art = town.catalog.church.art
    drawArt(
        art, Offset(x, y), lamps = art.windows.map { random.nextFloat() },
        inhabited = false, street = false, scale = heightDp / art.heightDp, mist = 0.72f,
    )
}

/** En fracción de pantalla: a un lado del centro, nunca en él. */
private fun ScenePen.landmarkX(): Float {
    val random = spec.randomFor(21)
    val aside = 0.05f + 0.09f * random.nextFloat()
    return if (random.nextBoolean()) 0.5f + aside else 0.5f - aside
}

private const val TREE_SHARE = 0.75f
private const val FIELD_DEPTH_DP = 12f
private const val CAPE_DP = 9f
private const val CAPE_TIP_DP = 14f
private const val QUAY_DP = 5f
internal const val QUAY_MARGIN_DP = 3f
private const val LANDMARK_DP = 62f
internal val PAVEMENT = Color(0xFFC9C0B2)
