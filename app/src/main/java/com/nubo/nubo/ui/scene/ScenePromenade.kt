package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nubo.nubo.domain.landscape.Region
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.random.Random

/** Lo que hay en el centro de una población de tierra adentro, entre las casas de los dos lados. */
internal enum class Promenade {
    // De ciudad.
    TREES, SQUARE, MARKET, PARK, CANAL, TRAM,
    // De pueblo y de parroquia.
    WELL, HERITAGE, BROOK, ORCHARD, FLOCK, FIELDS,
}

/** Entre qué se sortea el centro de cada tamaño. */
internal fun promenadesOf(settlement: Settlement, dry: Boolean): List<Promenade> = when (settlement) {
    Settlement.WILD -> emptyList()
    Settlement.SMALL_HAMLET, Settlement.MEDIUM_HAMLET, Settlement.LARGE_HAMLET ->
        listOf(Promenade.FIELDS, Promenade.FLOCK, Promenade.ORCHARD, Promenade.HERITAGE, Promenade.BROOK)
    Settlement.VILLAGE, Settlement.MEDIUM_VILLAGE ->
        listOf(Promenade.WELL, Promenade.HERITAGE, Promenade.ORCHARD, Promenade.FLOCK, Promenade.BROOK)
    Settlement.LARGE_VILLAGE ->
        listOf(Promenade.WELL, Promenade.HERITAGE, Promenade.MARKET, Promenade.SQUARE, Promenade.PARK, Promenade.BROOK)
    Settlement.TOWN -> listOf(Promenade.TREES, Promenade.SQUARE, Promenade.MARKET, Promenade.PARK, Promenade.CANAL)
    Settlement.MEDIUM_CITY, Settlement.CITY, Settlement.METROPOLIS ->
        listOf(Promenade.TREES, Promenade.SQUARE, Promenade.MARKET, Promenade.PARK, Promenade.CANAL, Promenade.TRAM)
    // En tierra seca no hay canales ni arroyos.
}.filterNot { dry && (it == Promenade.CANAL || it == Promenade.BROOK) }

/** El de una población: siempre el mismo. */
internal fun promenadeOf(spec: SceneSpec): Promenade? =
    promenadesOf(spec.landscape.settlement, spec.region.isDry).randomOrNull(spec.randomFor(18))

/** Lo que hay en la orilla de una población de costa. */
internal enum class Seafront { FISHING, HUTS, JETTY, BALUSTRADE }

internal fun seafrontOf(spec: SceneSpec): Seafront? = when (spec.landscape.settlement) {
    Settlement.WILD -> null
    in Settlement.SMALL_HAMLET..Settlement.MEDIUM_VILLAGE -> listOf(Seafront.FISHING, Seafront.JETTY).random(spec.randomFor(18))
    in Settlement.LARGE_VILLAGE..Settlement.MEDIUM_CITY ->
        listOf(Seafront.FISHING, Seafront.HUTS, Seafront.JETTY, Seafront.BALUSTRADE).random(spec.randomFor(18))
    else -> listOf(Seafront.HUTS, Seafront.BALUSTRADE, Seafront.JETTY).random(spec.randomFor(18))
}

/** Una pieza del centro: [x] es su sitio, en dp desde donde empieza. */
internal class PromenadePiece(val x: Float, val decor: SceneDecor)

/** Los árboles del sitio: en la montaña, abetos, salvo donde es seco. */
internal fun treesOf(spec: SceneSpec): List<SceneDecor> {
    val own = catalogOf(spec.region).promenade
    return if (spec.landscape.terrain == Terrain.MOUNTAIN && !spec.region.isDry) listOf(PASEO_ABETO, PASEO_ABETO, own.first()) else own
}

/** Reparte las piezas en [roomDp]: la principal, si cabe, hacia el centro, y las demás a los lados. */
internal fun promenadePieces(
    kind: Promenade, roomDp: Float, catalog: Catalog, random: Random, trees: List<SceneDecor> = catalog.promenade,
): List<PromenadePiece> {
    val (tree, other) = trees.shuffled(random).let { it.first() to it.last() }
    val feature = when (kind) {
        Promenade.TREES, Promenade.MARKET, Promenade.FIELDS -> null
        Promenade.SQUARE -> if (random.nextFloat() < 0.65f) catalog.monument else PASEO_FUENTE
        Promenade.PARK -> PASEO_QUIOSCO
        Promenade.CANAL -> PASEO_PUENTE
        Promenade.TRAM -> PASEO_TRANVIA
        Promenade.WELL -> CAMPO_POZO
        Promenade.HERITAGE -> catalog.heritage
        Promenade.BROOK -> CAMPO_PASARELA
        Promenade.ORCHARD -> CAMPO_HUERTA
        Promenade.FLOCK -> if (random.nextBoolean()) CAMPO_OVEJAS else CAMPO_VACA
    }
    val fillers = when (kind) {
        Promenade.TREES -> listOf(tree, PASEO_FAROLA, other, PASEO_FAROLA)
        Promenade.SQUARE -> listOf(PASEO_FAROLA, BANCO, tree)
        Promenade.MARKET -> listOf(PASEO_PUESTO_1, tree, PASEO_PUESTO_2, PASEO_FAROLA).shuffled(random)
        Promenade.PARK -> listOf(tree, PASEO_SETO, other, PASEO_FAROLA)
        Promenade.CANAL -> listOf(tree, PASEO_FAROLA)
        Promenade.TRAM -> listOf(PASEO_PARADA, PASEO_FAROLA, tree)
        Promenade.WELL -> listOf(tree, BANCO, other)
        Promenade.HERITAGE -> listOf(tree, CAMPO_MURO, other)
        Promenade.BROOK -> listOf(tree, other)
        Promenade.ORCHARD -> listOf(CAMPO_VALLA, tree, CAMPO_PAJAR)
        Promenade.FLOCK -> listOf(CAMPO_VALLA, tree, CAMPO_MURO)
        Promenade.FIELDS -> listOf(CAMPO_BALAS, tree, CAMPO_MURO, CAMPO_PAJAR).shuffled(random)
    }
    return spread(roomDp, feature, fillers, random)
}

/** Las piezas de la orilla. El espigón va aparte, porque entra en el agua; ver [drawJetty]. */
internal fun seafrontPieces(kind: Seafront, roomDp: Float, random: Random): List<PromenadePiece> = when (kind) {
    Seafront.FISHING -> spread(roomDp, MAR_BARCA, listOf(MAR_NASAS, MAR_BARCA), random)
    Seafront.HUTS -> spread(roomDp, MAR_CASETAS, listOf(MAR_BARCA, BANCO), random)
    Seafront.JETTY -> spread(roomDp, null, listOf(MAR_NASAS, MAR_BARCA), random).filterIndexed { i, _ -> i % 2 == 0 }
    Seafront.BALUSTRADE -> {
        // Seguida, sin huecos entre tramos.
        val step = MAR_BALAUSTRADA.solidWidth / ART_UNITS_PER_DP
        val count = (roomDp / step).toInt()
        List(count) { PromenadePiece(roomDp / 2 + (it - (count - 1) / 2f) * step, MAR_BALAUSTRADA) }
    }
}

private fun spread(roomDp: Float, feature: SceneDecor?, fillers: List<SceneDecor>, random: Random): List<PromenadePiece> {
    fun filled(from: Float, to: Float, first: Int): List<PromenadePiece> {
        val count = ((to - from) / PIECE_STEP_DP).toInt().coerceAtLeast(0)
        return List(count) { i ->
            PromenadePiece(from + (to - from) * (i + 0.5f) / count, fillers[(first + i) % fillers.size])
        }
    }

    val half = (feature?.solidWidth ?: 0f) / ART_UNITS_PER_DP / 2
    if (feature == null || 2 * half > roomDp) return filled(0f, roomDp, 0)
    // Algo descentrada: en el eje justo parece puesta con regla.
    val spare = roomDp / 2 - half
    val center = roomDp / 2 + spare * 0.45f * (2 * random.nextFloat() - 1f)
    val left = filled(0f, center - half, 0)
    return left + PromenadePiece(center, feature) + filled(center + half, roomDp, left.size)
}

/** Lo que baja el pie de los árboles sueltos: con arroyo, hasta la orilla de acá. */
internal val ScenePen.treeSink get() = if (light.promenade == Promenade.BROOK) CANAL_DP + 2f else 4f

/** Hasta dónde llegan por un lado las casas y los árboles que ya hay, en dp desde el borde. */
internal fun ScenePen.takenReach(left: Boolean): Float {
    val settlement = spec.landscape.settlement
    val trees = when {
        settlement <= Settlement.LARGE_HAMLET -> if (left) 91f else 77f
        spec.landscape.terrain == Terrain.COAST && settlement != Settlement.METROPOLIS -> 139f
        else -> 0f
    }
    return maxOf(builtReach(left), limited(trees)) + 2f
}

/** Lo que hay en el centro, delante de las hileras. */
internal fun ScenePen.drawPromenade() {
    val from = takenReach(true)
    val room = width / dp - takenReach(false) - from
    if (room <= 0f) return
    val unit = dp / ART_UNITS_PER_DP
    if (spec.landscape.terrain == Terrain.COAST) {
        val kind = seafrontOf(spec) ?: return
        // En las pantallas estrechas no hay arena.
        if (!fits(100f)) return
        val parasols = parasolSpots().map { it.second }
        for (piece in seafrontPieces(kind, room, spec.randomFor(19))) {
            val x = (from + piece.x) * dp
            if (parasols.any { abs(it - x) < (PARASOL_ROOM_DP + piece.decor.solidWidth / ART_UNITS_PER_DP / 2) * dp }) continue
            if (kind != Seafront.BALUSTRADE) {
                drawDecor(piece.decor, Offset(x, sandAt(x).y + dp), unit, unit)
                continue
            }
            // Cada tramo va de un punto a otro de la orilla: rectos, quedaban a escalones.
            val half = piece.decor.solidWidth / 2 * unit
            val start = groundAt(x - half)
            val end = groundAt(x + half)
            val base = Offset(x, (start + end) / 2 + 2f * dp)
            rotate(scope, Math.toDegrees(atan2(end - start, 2 * half).toDouble()).toFloat(), base) {
                drawDecor(piece.decor, base, unit, unit)
            }
        }
        return
    }
    val kind = light.promenade ?: return
    drawPromenadeFloor(kind)
    for (piece in promenadePieces(kind, room, town.catalog, spec.randomFor(19), treesOf(spec))) {
        val x = (from + piece.x) * dp
        // El puente se apoya en la orilla de acá, y lo demás, en la de allá.
        val sink = when {
            piece.decor === PASEO_PUENTE || piece.decor === CAMPO_PASARELA -> CANAL_DP + 1f
            kind == Promenade.CANAL || kind == Promenade.BROOK -> 1f
            else -> 3f
        }
        drawDecor(piece.decor, Offset(x, groundAt(x) + sink * dp), unit, unit)
    }
}

/** El espigón entra en el agua: se dibuja antes que la arena, que le tapa el pie. */
internal fun ScenePen.drawJetty() {
    if (spec.landscape.terrain != Terrain.COAST || !fits(100f) || seafrontOf(spec) != Seafront.JETTY) return
    val random = spec.randomFor(22)
    val x = width * (0.44f + 0.12f * random.nextFloat())
    val unit = dp / ART_UNITS_PER_DP
    drawDecor(MAR_ESPIGON, Offset(x, ridgeAt(SHORE, x) - 2.5f * dp), unit, unit)
}

private fun ScenePen.drawPromenadeFloor(kind: Promenade) {
    val snowy = spec.weather.isSnow
    val edge = ridge(ground)
    when (kind) {
        // El parque y el campo están en la hierba.
        Promenade.PARK, Promenade.WELL, Promenade.HERITAGE, Promenade.ORCHARD, Promenade.FLOCK, Promenade.FIELDS -> return
        Promenade.CANAL, Promenade.BROOK -> {
            fill(strip(0f, CANAL_DP), CANAL)
            scope.drawPath(lowered(CANAL_DP * 0.45f), light.tint(CANAL_SHINE).copy(alpha = 0.5f), style = Stroke(dp))
            // El arroyo no tiene muro.
            if (!snowy && kind == Promenade.CANAL) fill(strip(CANAL_DP, CANAL_DP + 2.5f), PAVEMENT)
        }
        else -> {
            // Nevado no se ve el suelo.
            if (snowy) return
            fill(strip(0f, PAVEMENT_DP), if (spec.region.isDry) SANDSTONE else PAVEMENT)
            if (kind == Promenade.TRAM) for (rail in listOf(2.4f, 4.4f)) {
                scope.drawPath(lowered(rail), light.ink.copy(alpha = 0.55f), style = Stroke(0.8f * dp))
            }
        }
    }
    ink(edge)
}

/** El borde del prado, [down] dp más abajo. */
private fun ScenePen.lowered(down: Float) = Path().apply { addPath(ridge(ground), Offset(0f, down * dp)) }

/** Una franja que sigue el borde del prado, de [top] a [bottom] dp por debajo. */
private fun ScenePen.strip(top: Float, bottom: Float) = Path().apply {
    val steps = 40
    for (i in 0..steps) {
        val x = width * i / steps
        val y = groundAt(x) + top * dp
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    for (i in steps downTo 0) {
        val x = width * i / steps
        lineTo(x, groundAt(x) + bottom * dp)
    }
    close()
}

internal val Region.isDry get() = this == Region.AFRICA || this == Region.MIDDLE_EAST

private const val PAVEMENT_DP = 5f
private const val CANAL_DP = 7f
private const val PIECE_STEP_DP = 22f
/** Media sombrilla con su toalla. */
private const val PARASOL_ROOM_DP = 14f
private val SANDSTONE = Color(0xFFDDBB88)
private val CANAL = Color(0xFF2F7F9C)
private val CANAL_SHINE = Color(0xFF8FD0D6)
