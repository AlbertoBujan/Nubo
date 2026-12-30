package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.random.Random

/** Una forma de un edificio ilustrado, en las unidades de su SVG. */
internal class ArtShape(
    data: String,
    val fill: Color?,
    val stroke: Color? = null,
    strokeWidth: Float = 0f,
) {
    val path by lazy { PathParser().parsePathString(data).toPath() }
    val style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

/**
 * Un edificio ilustrado, por capas.
 *
 * Lleva los colores de mediodía, como todo lo demás. Va por capas y no como una
 * imagen porque cada ventana se enciende a su hora y la nieve solo sale nevando.
 */
internal class SceneArt(
    /** Centro y suelo del dibujo: el punto que se apoya en el terreno. */
    val centerX: Float,
    val groundY: Float,
    /** De dónde cuelgan los carámbanos. */
    val eaves: List<Offset>,
    /** Centro y ancho de la puerta, que se apoya en el suelo. */
    val doorX: Float,
    val doorWidth: Float,
    /** Si hay jardineras en la planta baja, que algo alto delante taparía. */
    val lowPlanters: Boolean,
    val wall: List<ArtShape>,
    val shade: List<ArtShape>,
    val roof: List<ArtShape>,
    val details: List<ArtShape>,
    val outline: List<ArtShape>,
    val windows: List<ArtShape>,
    val snow: List<ArtShape>,
)

/**
 * Dibuja [art] apoyado en [base].
 *
 * [lamps] dice cuándo se apaga cada ventana, en el orden del SVG; lo que no
 * se ilumina, como las agujas de un reloj, también cuenta; ver [ScenePen.lit].
 */
internal fun ScenePen.drawArt(
    art: SceneArt,
    base: Offset,
    lamps: List<Float>,
    /** Cuánto se ensancha: las casas no miden todas lo mismo. */
    stretch: Float = 1f,
    /** Color de la pared y del tejado, si no son los del dibujo. */
    wall: Color? = null,
    roof: Color? = null,
    /** Con gente y cosas en las ventanas. */
    inhabited: Boolean = true,
    /** Con escalón y adornos al pie; los de atrás lo tienen tapado por el prado. */
    street: Boolean = true,
) {
    // La lista de lámparas es distinta en cada edificio y siempre la misma: hace de número suyo.
    val decor = Random(spec.decor * 31 + lamps.hashCode())
    val unit = dp / ART_UNITS_PER_DP
    scope.withTransform({
        translate(base.x, base.y)
        scale(unit * stretch, unit, Offset.Zero)
        translate(-art.centerX, -art.groundY)
    }) {
        drawShapes(art.wall, wall)
        drawShapes(art.shade)
        drawShapes(art.roof, roof)
        drawShapes(art.details)
        drawShapes(art.outline)
        // El dibujo no cierra la fachada por abajo: ahí el terreno es irregular.
        art.wall.forEach {
            val wall = it.path.getBounds()
            scope.drawLine(light.ink, wall.bottomLeft, wall.bottomRight, INK_DP * ART_UNITS_PER_DP, StrokeCap.Round)
        }
        art.windows.forEachIndexed { i, window ->
            val lit = lit(lamps[i])
            drawShapes(listOf(window), lit = lit)
            // Ni en el reloj del ayuntamiento ni en la linterna del faro vive nadie.
            if (inhabited && lamps[i] != ALWAYS_LIT) drawWindowDecor(window.path, lit, decor)
        }
        if (spec.weather.isSnow) drawShapes(art.snow)
        if (street) drawStreetDecor(art, decor)
    }
    art.eaves.forEachIndexed { i, eave ->
        val hung = (eave - Offset(art.centerX, art.groundY)) / ART_UNITS_PER_DP
        drawIcicle(base, i, hung.x * stretch, hung.y + INK_DP / 2)
    }
}

/** Dibuja unas formas con la luz del momento; con [lit], encendidas y sin teñir. */
internal fun ScenePen.drawShapes(shapes: List<ArtShape>, repaint: Color? = null, lit: Boolean = false) {
    // La tinta tiene su propio color de noche; lo demás se tiñe.
    fun lightOn(color: Color) =
        if (color.copy(alpha = 1f) == INK) light.ink.copy(alpha = color.alpha) else light.tint(color)

    for (shape in shapes) {
        shape.fill?.let { scope.drawPath(shape.path, if (lit) LAMP else lightOn(repaint ?: it)) }
        shape.stroke?.let { scope.drawPath(shape.path, lightOn(it), style = shape.style) }
    }
}

internal const val ART_UNITS_PER_DP = 10f
