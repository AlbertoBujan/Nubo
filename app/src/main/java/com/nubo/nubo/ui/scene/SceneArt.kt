package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser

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
    /** Boca de la chimenea y punta de la antena, si las tiene: de ahí salen el humo y la luz roja. */
    val chimney: Offset? = null,
    val antenna: Offset? = null,
    val wall: List<ArtShape>,
    val shade: List<ArtShape>,
    val roof: List<ArtShape>,
    val details: List<ArtShape>,
    val outline: List<ArtShape>,
    val windows: List<ArtShape>,
    val snow: List<ArtShape>,
) {
    /** Ancho de la fachada con su tinta y alto desde el suelo, en dp. */
    val widthDp by lazy { wall.first().path.getBounds().width / ART_UNITS_PER_DP + INK_DP }
    val heightDp get() = groundY / ART_UNITS_PER_DP

    /** Un punto del dibujo, en dp desde donde se apoya. */
    fun fromBase(point: Offset) = (point - Offset(centerX, groundY)) / ART_UNITS_PER_DP
}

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
    /** Tamaño y bruma de los que están lejos. */
    scale: Float = 1f,
    mist: Float = 0f,
) {
    // La lista de lámparas es distinta en cada edificio y siempre la misma: hace de número suyo.
    val decor = spec.randomFor(lamps.hashCode())
    val unit = dp * scale / ART_UNITS_PER_DP
    scope.withTransform({
        translate(base.x, base.y)
        scale(unit * stretch, unit, Offset.Zero)
        translate(-art.centerX, -art.groundY)
    }) {
        drawShapes(art.wall, wall, mist = mist)
        drawShapes(art.shade, mist = mist)
        drawShapes(art.roof, roof, mist = mist)
        drawShapes(art.details, mist = mist)
        drawShapes(art.outline, mist = mist)
        // El dibujo no cierra la fachada por abajo: ahí el terreno es irregular.
        art.wall.forEach {
            val wall = it.path.getBounds()
            scope.drawLine(misty(light.ink, inkMist(mist)), wall.bottomLeft, wall.bottomRight, INK_DP * ART_UNITS_PER_DP, StrokeCap.Round)
        }
        art.windows.forEachIndexed { i, window ->
            val lit = lit(lamps[i])
            drawShapes(listOf(window), lit = lit, mist = mist)
            // Ni en el reloj del ayuntamiento ni en la linterna del faro vive nadie.
            if (inhabited && lamps[i] != ALWAYS_LIT) drawWindowDecor(window.path, lit, decor)
        }
        if (spec.weather.isSnow) drawShapes(art.snow, mist = mist)
        if (street) drawStreetDecor(art, decor)
    }
    // De lejos no se ven.
    if (scale < 1f) return
    art.eaves.forEachIndexed { i, eave ->
        val hung = (eave - Offset(art.centerX, art.groundY)) / ART_UNITS_PER_DP
        drawIcicle(base, i, hung.x * stretch, hung.y + INK_DP / 2)
    }
}

/** Dibuja unas formas con la luz del momento; con [lit], encendidas y sin teñir. */
internal fun ScenePen.drawShapes(shapes: List<ArtShape>, repaint: Color? = null, lit: Boolean = false, mist: Float = 0f) {
    // La tinta tiene su propio color de noche; lo demás se tiñe.
    fun lightOn(color: Color) =
        // La tinta se pierde antes que el color: si no, de lejos es una maraña de rayas.
        if (color.copy(alpha = 1f) == INK) misty(light.ink.copy(alpha = color.alpha), inkMist(mist)) else misty(light.tint(color), mist)

    for (shape in shapes) {
        shape.fill?.let { scope.drawPath(shape.path, if (lit) misty(LAMP, mist * LAMP_MIST) else lightOn(repaint ?: it)) }
        shape.stroke?.let { scope.drawPath(shape.path, lightOn(it), style = shape.style) }
    }
}

/** El color visto a través de la bruma, que es del tono de las torres del fondo. */
internal fun ScenePen.misty(color: Color, mist: Float): Color =
    if (mist == 0f) color else lerp(color, light.tint(NEAR_TOWERS, 0.7f).copy(alpha = color.alpha), mist)

private fun inkMist(mist: Float) = mist + (1f - mist) * mist * 0.8f

/** Las luces atraviesan la bruma mejor que las paredes. */
private const val LAMP_MIST = 0.8f
internal const val ART_UNITS_PER_DP = 10f
