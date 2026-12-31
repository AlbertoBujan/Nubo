package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Forma de un saliente de costa. */
internal enum class Shape {
    /** Pared de roca con hierba encima. */
    CLIFF,
    /** Loma de hierba que baja hasta el agua. */
    HILL,
    /** Acantilado con un escalón a media altura. */
    STEPS;

    /** Hasta dónde llega lo alto antes de caer, en fracción de lo que entra. */
    val brink get() = when (this) {
        CLIFF -> 0.68f
        STEPS -> 0.46f
        HILL -> 1f
    }
}

/** Tierra que entra desde un borde: cuánto y su alto, en dp. */
internal class Headland(val reach: Float, val top: Float, val shape: Shape)

/** Tierra al otro lado del agua: fracción del ancho y dp sobre el mar, de izquierda a derecha. */
internal class FarShore(vararg val points: Pair<Float, Float>) {

    /** Alto en [x], de 0 a 1; cero donde no llega. */
    fun heightAt(x: Float): Float {
        if (x < points.first().first || x > points.last().first) return 0f
        val next = points.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (x0, y0) = points[next - 1]
        val (x1, y1) = points[next]
        return y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    }
}

/** La costa de una ciudad. */
internal class Coast(val left: Headland, val right: Headland, val far: List<FarShore> = emptyList())

/** La costa de cada ciudad, siempre la misma. */
internal fun coastOf(spec: SceneSpec): Coast = COASTS.random(spec.randomFor(10))

/**
 * No se espejan: por la derecha navega el velero y a la izquierda está el faro.
 *
 * La tierra lejana no cierra el horizonte: de lado a lado, el mar parecía un lago.
 * Por el velero, la izquierda no entra más de [MAX_LEFT_REACH] y la derecha, de [MAX_RIGHT_REACH].
 */
internal val COASTS = listOf(
    // Acantilados y mar abierto.
    Coast(Headland(122f, 74f, Shape.CLIFF), Headland(74f, 52f, Shape.CLIFF)),
    // Ría: lomas verdes y la otra orilla a la derecha.
    Coast(
        Headland(116f, 60f, Shape.HILL), Headland(74f, 46f, Shape.HILL),
        listOf(FarShore(0.70f to 0f, 0.78f to 18f, 0.88f to 24f, 1.02f to 40f)),
    ),
    // Islas.
    Coast(
        Headland(104f, 50f, Shape.CLIFF), Headland(72f, 68f, Shape.STEPS),
        listOf(
            FarShore(0.44f to 0f, 0.48f to 12f, 0.52f to 16f, 0.57f to 0f),
            FarShore(0.61f to 0f, 0.635f to 7f, 0.66f to 0f),
        ),
    ),
    // Costa brava, con montes al otro lado de la bahía.
    Coast(
        Headland(122f, 90f, Shape.STEPS), Headland(66f, 38f, Shape.HILL),
        listOf(
            FarShore(-0.02f to 40f, 0.12f to 60f, 0.26f to 34f, 0.38f to 0f),
        ),
    ),
    // Costa baja, con un cabo largo.
    Coast(
        Headland(92f, 40f, Shape.HILL), Headland(70f, 34f, Shape.CLIFF),
        listOf(FarShore(0.70f to 0f, 0.80f to 9f, 0.90f to 15f, 1.02f to 21f)),
    ),
)

internal fun ScenePen.drawCoast() {
    val coast = light.coast
    // Oscura y sin tinta: tiene el texto encima. El mar le tapa la base.
    for (shore in coast.far) fill(outline(shore), if (spec.weather.isSnow) SNOWY_FAR_LAND else FAR_LAND, 0.45f)
    drawCapes()

    val sea = at(0f, SEA_TOP)
    scope.drawRect(light.tint(if (spec.roughSea) ROUGH_FAR else SEA_FAR, 0.8f), sea, Size(width, 80 * dp))
    scope.drawRect(light.tint(if (spec.roughSea) ROUGH_NEAR else SEA_NEAR, 0.4f), at(0f, -36f), Size(width, 60 * dp))

    // Donde el agua toca la otra orilla: de noche y con mal tiempo los dos tonos casi se igualan.
    val shoreline = light.tint(Color(0xFF8FD0D6)).copy(alpha = 0.35f)
    scope.drawLine(shoreline, sea, sea + Offset(width, 0f), 1.2f * dp)
}

/** Las dos orillas de delante, que tapan lo que haya en el agua. */
internal fun ScenePen.drawHeadlands() {
    drawHeadland(light.coast.left, left = true)
    drawHeadland(light.coast.right, left = false)
}

/**
 * Lo que se mueve en el agua: olas, rayas de calma y el reflejo del sol o la luna.
 *
 * Va entre el agua y las orillas. Delante de todo había que cortarlo antes de llegar a los
 * edificios, y se notaba.
 */
internal fun ScenePen.drawWater(elapsed: Float) {
    if (spec.roughSea || spec.windy) {
        // De lejos a cerca: cada plano tapa el pie del anterior.
        for (plane in WAVE_PLANES) {
            if (spec.roughSea) drawSwell(plane, elapsed)
            drawWhitecaps(plane, elapsed)
        }
    }
    if (!spec.roughSea) drawCalmLines(elapsed)
    drawGlitter(elapsed)
}

/** Las rayas del agua en calma. */
private fun ScenePen.drawCalmLines(elapsed: Float) {
    val color = light.tint(Color(0xFF8FD0D6)).copy(alpha = 0.32f)
    val random = Random(5)
    repeat(11) { index ->
        val x = 0.30f + random.nextFloat() * 0.5f
        val y = SEA_TOP + 7f + random.nextFloat() * 40f
        val center = at(x, y) + Offset(sin(cycleAngle(elapsed, 90) + index) * 4 * dp, 0f)
        val half = (5f + random.nextFloat() * 7f) * dp
        scope.drawLine(color, center - Offset(half, 0f), center + Offset(half, 0f), 1.8f * dp, StrokeCap.Round)
    }
}

/**
 * Un plano de olas: cuanto más cerca, mayores, más separadas y más rápidas.
 *
 * [top] va en dp bajo el horizonte del mar, y [laps] son las pantallas que recorre por ciclo:
 * enteras, para que al dar la vuelta el reloj no salten.
 */
private class WavePlane(
    val top: Float,
    val height: Float,
    val length: Float,
    val stroke: Float,
    val crest: Float,
    val crestGap: Float,
    val laps: Int,
    val water: Color,
    val distance: Float,
)

/** Lomos de un plano con aviso costero: una línea que ondula y, debajo, su agua. */
private fun ScenePen.drawSwell(plane: WavePlane, elapsed: Float) {
    val line = Path()
    val turn = cycleAngle(elapsed, 70 + plane.laps * 4) * -windward + plane.top
    val steps = (width / (3 * dp)).toInt() + 1
    for (step in 0..steps) {
        val x = step * 3 * dp
        val y = horizon + (SEA_TOP + plane.top + sin(x / (plane.length * dp) * TWO_PI + turn) * plane.height) * dp
        if (step == 0) line.moveTo(x, y) else line.lineTo(x, y)
    }
    val body = Path().apply {
        addPath(line)
        lineTo(steps * 3 * dp, horizon + 24 * dp)
        lineTo(0f, horizon + 24 * dp)
        close()
    }
    scope.drawPath(body, light.tint(plane.water, plane.distance))
    val foam = light.tint(Color(0xFF8FD0D6)).copy(alpha = 0.42f)
    scope.drawPath(line, foam, style = Stroke(plane.stroke * dp, cap = StrokeCap.Round))
}

/** Crestas de espuma de un plano; por el centro, donde va el texto, casi no se ven. */
private fun ScenePen.drawWhitecaps(plane: WavePlane, elapsed: Float) {
    // Con aviso costero, olas más altas que con viento solo.
    val size = plane.crest * if (spec.roughSea) 1f else 0.75f
    // Entran y salen por fuera de la pantalla.
    val margin = 12 * size * dp
    val span = width + 2 * margin
    val crests = (span / (plane.crestGap * dp)).toInt().coerceAtLeast(1)
    for (step in 0 until crests) {
        val travel = ((step + plane.top * 0.03f) / crests + windward * elapsed / SCENE_CYCLE_SECONDS * plane.laps).mod(1f)
        val x = travel * span - margin
        // Repartidas en el agua de su plano, no en fila.
        val row = (step * 0.62f).mod(1f) * plane.height * 3f
        val bob = 1.4f * size * sin(cycleAngle(elapsed, 170) + step * 1.7f)
        val y = horizon + (SEA_TOP + plane.top + 1f + row + bob) * dp
        val aside = (abs(x / width - 0.5f) / 0.24f).coerceIn(0f, 1f)
        val half = 9 * dp * size
        val wave = Path().apply {
            moveTo(x - half, y + 3 * dp * size)
            quadraticTo(x - 2 * dp * size * windward, y - 6 * dp * size, x + half, y + 3 * dp * size)
            quadraticTo(x, y - 0.5f * dp * size, x - half, y + 3 * dp * size)
            close()
        }
        scope.drawPath(wave, light.tint(CREAM).copy(alpha = 0.07f + 0.75f * aside * aside * aside))
    }
}

private fun ScenePen.outline(shore: FarShore) = Path().apply {
    val spots = shore.points.map { (x, y) -> at(x, SEA_TOP - y) }
    moveTo(spots.first().x, horizon + (SEA_TOP + 4f) * dp)
    lineTo(spots.first().x, spots.first().y)
    for (i in 1 until spots.size - 1) {
        val end = if (i == spots.size - 2) spots.last() else (spots[i] + spots[i + 1]) / 2f
        quadraticTo(spots[i].x, spots[i].y, end.x, end.y)
    }
    lineTo(spots.last().x, horizon + (SEA_TOP + 4f) * dp)
    close()
}

/** Si un astro en [center] queda detrás de la otra orilla: entonces tampoco hay reflejo. */
internal fun ScenePen.isBehindFarShore(center: Offset): Boolean {
    val above = (horizon + SEA_TOP * dp - center.y) / dp
    if (isBehindCape(center.x / width, above)) return true
    return light.coast.far.any { shore -> shore.heightAt(center.x / width).let { it > 0f && above < it } }
}

/** Alto de la tierra en [x] píxeles, en dp desde el horizonte (negativo, hacia arriba). Nulo sobre el mar. */
internal fun ScenePen.headlandTopAt(x: Float): Float? {
    fun topOf(land: Headland, fromEdge: Float): Float? {
        val along = fromEdge / dp / limited(land.reach)
        return if (along < 0.7f) -land.heightAt(along) else null
    }
    return topOf(light.coast.left, x) ?: topOf(light.coast.right, width - x)
}

/** Alto en dp a [along] del borde, de 0 a 1 donde toca el agua. */
internal fun Headland.heightAt(along: Float): Float {
    val profile = profile()
    val next = profile.indexOfFirst { it.first >= along }
    if (next < 0) return profile.last().second
    if (next == 0) return profile.first().second
    val (x0, y0) = profile[next - 1]
    val (x1, y1) = profile[next]
    return y0 + (y1 - y0) * (along - x0) / (x1 - x0)
}

/** El borde de arriba: fracción de lo que entra y dp de alto. */
private fun Headland.profile(): List<Pair<Float, Float>> = when (shape) {
    Shape.CLIFF -> listOf(
        0f to top, 0.45f to top - 2, 0.68f to top - 9, 0.78f to top * 0.62f, 0.9f to top * 0.42f, 1f to 6f,
    )
    Shape.STEPS -> listOf(
        0f to top, 0.36f to top - 2, 0.46f to top - 8, 0.52f to top * 0.60f, 0.74f to top * 0.55f,
        0.82f to top * 0.34f, 0.93f to top * 0.26f, 1f to 6f,
    )
    Shape.HILL -> (0..HILL_STEPS).map { step ->
        val t = step / HILL_STEPS.toFloat()
        // Media campana: casi llana arriba y tendida al llegar al agua.
        t to 6f + (top - 6f) * (1f - t * t * (3 - 2 * t))
    }
}

private fun ScenePen.drawHeadland(land: Headland, left: Boolean) {
    val reach = limited(land.reach)
    val top = land.top
    fun point(along: Float, y: Float) =
        Offset(if (left) along * reach * dp else width - along * reach * dp, horizon - y * dp)
    // Fuera de la pantalla, para que no se vea la tinta del borde.
    fun edge(y: Float) = Offset(if (left) -4 * dp else width + 4 * dp, horizon - y * dp)
    fun rock(vararg spots: Pair<Float, Float>) = spots.map { (x, y) -> point(x, y) }

    val grass = if (spec.weather.isSnow) SNOW else GREEN_MEADOW[0]
    val profile = land.profile()
    val body = listOf(edge(top)) + profile.map { (x, y) -> point(x, y) } + point(1f, -20f) + edge(-20f)
    shape(polygon(body), CLIFF, 0.4f)

    when (land.shape) {
        Shape.CLIFF -> {
            fill(
                polygon(
                    rock(0.30f to top - 14, 0.44f to top * 0.55f, 0.38f to top * 0.3f, 0.52f to -20f) +
                        edge(-20f) + edge(top - 12),
                ),
                CLIFF_SHADE, 0.4f,
            )
            shape(
                polygon(
                    listOf(edge(top + 3)) + rock(
                        0.45f to top, 0.70f to top - 8, 0.60f to top - 14, 0.44f to top - 10,
                        0.30f to top - 16, 0.14f to top - 11,
                    ) + edge(top - 15),
                ),
                grass, 0.3f,
            )
        }
        Shape.STEPS -> {
            fill(
                polygon(
                    rock(0.22f to top - 12, 0.34f to top * 0.62f, 0.28f to top * 0.36f, 0.44f to top * 0.2f, 0.40f to -20f) +
                        edge(-20f) + edge(top - 12),
                ),
                CLIFF_SHADE, 0.4f,
            )
            shape(
                polygon(
                    rock(
                        0.50f to top * 0.60f + 1, 0.62f to top * 0.58f + 1, 0.76f to top * 0.55f, 0.70f to top * 0.45f,
                        0.60f to top * 0.50f, 0.52f to top * 0.44f, 0.44f to top * 0.50f,
                    ),
                ),
                grass, 0.3f,
            )
            shape(
                polygon(
                    listOf(edge(top + 3)) + rock(
                        0.36f to top, 0.48f to top - 7, 0.42f to top - 14, 0.30f to top - 10, 0.16f to top - 16,
                    ) + edge(top - 12),
                ),
                grass, 0.3f,
            )
        }
        Shape.HILL -> {
            // La hierba baja casi hasta el agua y deja un pie de roca.
            val cover = profile.filter { it.first <= 0.86f }.map { (x, y) -> point(x, y) }
            val hem = rock(0.80f to top * 0.10f, 0.72f to top * 0.17f, 0.62f to top * 0.05f, 0.52f to -20f)
            shape(polygon(listOf(edge(top)) + cover + hem + edge(-20f)), grass, 0.3f)
        }
    }
}

internal const val SEA_TOP = -56f
internal const val MAX_LEFT_REACH = 122f
internal const val MAX_RIGHT_REACH = 74f
// Con aviso costero, más oscuro y verdoso.
private val ROUGH_FAR = Color(0xFF2F6672)
private val ROUGH_NEAR = Color(0xFF244F5E)
private val WAVE_PLANES = listOf(
    WavePlane(6f, 1.2f, 17f, 1.1f, 0.55f, 23f, 8, Color(0xFF2B5F6C), 0.7f),
    WavePlane(16f, 3.2f, 34f, 1.8f, 1.15f, 31f, 14, Color(0xFF265463), 0.45f),
    WavePlane(31f, 5.4f, 60f, 2.6f, 1.9f, 52f, 22, Color(0xFF1F4655), 0.25f),
)
private const val HILL_STEPS = 16

private val SEA_FAR = Color(0xFF2A7A98)
private val SEA_NEAR = Color(0xFF216683)
private val SNOWY_FAR_LAND = Color(0xFF6F93A6)
private val FAR_LAND = Color(0xFF4F8A5C)
private val CLIFF = Color(0xFFB98A6E)
private val CLIFF_SHADE = Color(0xFF7D6680)
