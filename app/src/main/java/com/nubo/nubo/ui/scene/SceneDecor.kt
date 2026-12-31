package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.nubo.nubo.domain.landscape.Settlement
import kotlin.random.Random

/** Un adorno de los edificios. Se apoya en el borde inferior de su dibujo, centrado. */
internal class SceneDecor(
    val width: Float,
    val height: Float,
    val drawing: List<ArtShape>,
    /** Lo que brilla con luz artificial. */
    val glow: List<ArtShape> = emptyList(),
    val snow: List<ArtShape> = emptyList(),
) {
    /** Lo que ocupa la pieza, sin el aire de alrededor. */
    val solidWidth get() = width - 2 * DECOR_MARGIN
    val solidHeight get() = height - DECOR_MARGIN
}

/**
 * Pone delante de [art] un escalón bajo la puerta y, a cada lado, algo distinto o nada.
 *
 * Se llama dentro de la transformación de [drawArt]: todo va en unidades del SVG.
 */
internal fun ScenePen.drawStreetDecor(art: SceneArt, random: Random) {
    val wall = art.wall.first().path.getBounds()
    // Los laterales de las piezas acaban en redondo: así no asoman por debajo de la línea del pie.
    val floor = wall.bottom - FOOT
    val street = streetOf(spec.landscape.settlement)
    val stepWidth = art.doorWidth + street.overhang
    val step = street.step
    drawDecor(step, Offset(art.doorX, floor), stepWidth / step.solidWidth)

    // Lo propio de la región, el doble de veces.
    val options = street.sides + light.town.catalog.street + light.town.catalog.street
    val sides = listOf(wall.left to art.doorX - stepWidth / 2, art.doorX + stepWidth / 2 to wall.right)
    var other: SceneDecor? = null
    for ((from, to) in sides) {
        // Se sortea siempre, quepa o no, para que un lado no cambie lo que sale en el otro.
        val present = random.nextFloat() < STREET_SHARE
        val pick = random.nextFloat()
        val fitting = options.filter {
            it !== other && it.solidWidth <= to - from + SPILL && (!art.lowPlanters || it.solidHeight <= LOW)
        }
        if (!present || fitting.isEmpty()) continue
        val chosen = fitting[(pick * fitting.size).toInt()]
        drawDecor(chosen, Offset((from + to) / 2, floor))
        other = chosen
    }
}

/**
 * Pone algo dentro de una ventana, o nada.
 *
 * La gente solo sale con la luz encendida, pero se sortea igual: así cada ventana tiene
 * siempre lo suyo, y al encenderse una no cambian las demás.
 */
internal fun ScenePen.drawWindowDecor(window: Path, lit: Boolean, random: Random) {
    val chance = random.nextFloat()
    val pick = random.nextFloat()
    val hole = window.getBounds()
    val wide = hole.width > hole.height
    val options = when {
        chance < PEOPLE_SHARE -> if (lit) (if (wide) WIDE_PEOPLE else TALL_PEOPLE) else return
        chance < PEOPLE_SHARE + THINGS_SHARE -> if (wide) WIDE_THINGS else TALL_THINGS
        !wide && chance < PEOPLE_SHARE + THINGS_SHARE + CURTAIN_SHARE -> {
            drawCurtain(window, hole)
            return
        }
        else -> return
    }.filter { it.solidWidth <= hole.width && it.solidHeight <= hole.height }
    if (options.isEmpty()) return
    drawDecor(options[(pick * options.size).toInt()], hole.bottomCenter, lit = lit)
}

/** La cortina llena el hueco, sea cual sea, y se recorta con él: algunas ventanas son de arco. */
private fun ScenePen.drawCurtain(window: Path, hole: Rect) = scope.clipPath(window) {
    val curtain = V_CORTINA
    drawDecor(curtain, hole.bottomCenter, hole.width / curtain.solidWidth, hole.height / curtain.solidHeight)
}

/** Una pieza entre dos edificios, de [wideDp] de ancho. Se llama fuera de [drawArt]: [base] va en píxeles. */
internal fun ScenePen.drawGapPiece(piece: SceneDecor, base: Offset, wideDp: Float) {
    val unit = dp / ART_UNITS_PER_DP
    drawDecor(piece, base, unit * wideDp * ART_UNITS_PER_DP / piece.solidWidth, unit)
}

internal fun ScenePen.drawDecor(
    decor: SceneDecor,
    base: Offset,
    stretch: Float = 1f,
    rise: Float = 1f,
    lit: Boolean = light.lampsOn,
    mist: Float = 0f,
) {
    scope.withTransform({
        translate(base.x, base.y)
        scale(stretch, rise, Offset.Zero)
        translate(-decor.width / 2, -decor.height)
    }) {
        drawShapes(decor.drawing, mist = mist)
        drawShapes(decor.glow, lit = lit, mist = mist)
        if (spec.weather.isSnow) drawShapes(decor.snow, mist = mist)
    }
}

private const val DECOR_MARGIN = 10f

/** Media línea de los adornos de calle. */
private const val FOOT = 6f

/** Hasta dónde llega un adorno sin tapar las jardineras. */
private const val LOW = 70f

/** Lo que un adorno puede salirse de la fachada o arrimarse al escalón. */
private const val SPILL = 12f
private const val STREET_SHARE = 0.8f
private const val PEOPLE_SHARE = 0.16f
private const val THINGS_SHARE = 0.16f
private const val CURTAIN_SHARE = 0.14f

/** Lo que hay al pie de los edificios de una población. */
internal class Street(
    val step: SceneDecor,
    /** Lo que el escalón asoma de la puerta, entre los dos lados. */
    val overhang: Float,
    val sides: List<SceneDecor>,
)

internal fun streetOf(settlement: Settlement) = when (settlement) {
    Settlement.WILD, Settlement.SMALL_HAMLET, Settlement.MEDIUM_HAMLET, Settlement.LARGE_HAMLET -> HAMLET_STREET
    Settlement.VILLAGE, Settlement.MEDIUM_VILLAGE, Settlement.LARGE_VILLAGE -> VILLAGE_STREET
    Settlement.TOWN, Settlement.MEDIUM_CITY, Settlement.CITY -> CITY_STREET
    Settlement.METROPOLIS -> METROPOLIS_STREET
}

private val HAMLET_STREET by lazy {
    Street(ESCALON_MADERA, 34f, listOf(ARBUSTO_1, ARBUSTO_FLORES, ARBUSTO_2, LENA, BARRIL, MACETA_FLORES))
}
private val VILLAGE_STREET by lazy {
    Street(ESCALON_PIEDRA, 34f, listOf(ARBUSTO_1, ARBUSTO_FLORES, MACETA_FLORES, MACETA_HOJAS, BANCO, BARRIL, ARBUSTO_2))
}
private val CITY_STREET by lazy {
    Street(
        ESCALON_PIEDRA, 34f,
        listOf(ARBUSTO_1, ARBUSTO_FLORES, MACETA_HOJAS, MACETA_BOLA, MACETA_FLORES, BANCO, BICICLETA, BUZON, FAROLA),
    )
}
private val METROPOLIS_STREET by lazy {
    Street(ESCALON_ANCHO, 50f, listOf(ARBUSTO_1, MACETA_HOJAS, MACETA_BOLA, MACETA_BOLA, BUZON, FAROLA))
}
/** Con el gato y el perro, que de lejos se confunden con ellas, van más veces las personas. */
private val TALL_PEOPLE by lazy { listOf(V_PERSONA_1, V_PERSONA_2, V_PERSONA_3, V_PERSONA_1, V_PERSONA_2, V_PERSONA_3, V_GATO, V_PERRO) }
private val TALL_THINGS by lazy { listOf(V_PLANTA, V_LAMPARA, V_LIBROS, V_FLORES) }
private val WIDE_PEOPLE by lazy { listOf(B_PERSONA_1, B_PERSONA_2, B_PERSONA_3, B_ESCRITORIO, B_REUNION) }
private val WIDE_THINGS by lazy { listOf(B_PLANTA) }
