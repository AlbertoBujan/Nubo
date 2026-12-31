package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.random.Random

internal fun ScenePen.drawMountains() {
    val sierra = light.sierra
    sierra.peaks.forEachIndexed { index, peak -> drawPeak(peak, 41 + index) }
    sierra.foothills?.let {
        val top = slope(it)
        fill(land(top), if (spec.weather.isSnow) SNOWY_FOREST else FOREST, 0.4f)
        ink(top, distance = 0.4f)
    }
}

/** Una cima. [x] y los anchos van en fracción de pantalla; [height], en dp. */
internal class Peak(
    val x: Float,
    val height: Float,
    val left: Float,
    val right: Float,
    val lit: Color,
    val shade: Color,
    val snow: Boolean = false,
    /** Las lejanas van sin tinta ni grietas: tienen el texto encima. */
    val far: Boolean = false,
)

private fun ScenePen.drawPeak(peak: Peak, seed: Int) {
    val random = Random(seed)
    val summit = at(peak.x, -peak.height)
    val rise = horizon + 40 * dp - summit.y

    fun edge(toX: Float): List<Offset> = (1..6).map { step ->
        val t = step / 6f
        val wobble = if (step == 6) 0f else (random.nextFloat() - 0.5f) * 13f * dp
        Offset(summit.x + (toX - summit.x) * t + wobble, summit.y + rise * t + wobble * 0.5f)
    }

    val leftEdge = edge(summit.x - peak.left * width)
    val rightEdge = edge(summit.x + peak.right * width)
    // La arista que parte la luz de la sombra.
    val spine = (1..7).map { step ->
        val t = step / 7f
        val zigzag = (if (step % 2 == 0) -1f else 1f) * (3f + 5f * t) * dp
        Offset(summit.x + zigzag - 0.02f * width * t, summit.y + rise * t)
    }

    fun along(edge: List<Offset>, t: Float): Offset {
        val points = listOf(summit) + edge
        val at = t * edge.size
        val from = at.toInt().coerceAtMost(edge.size - 1)
        return points[from] + (points[from + 1] - points[from]) * (at - from)
    }

    val distance = if (peak.far) 1f else 0.5f
    val body = polygon(leftEdge.reversed() + summit + rightEdge)
    fill(body, peak.lit, distance)
    fill(polygon(leftEdge.reversed() + summit + spine), peak.shade, distance)

    if (peak.snow || (spec.weather.isSnow && !peak.far)) {
        val left = along(leftEdge, 0.26f)
        val right = along(rightEdge, 0.24f)
        val middle = along(spine, 0.32f)
        val leftTip = Offset((left.x + middle.x) / 2, left.y - rise * 0.06f)
        val rightTip = Offset((right.x + middle.x) / 2, right.y - rise * 0.05f)
        val shoulder = along(leftEdge, 0.166f)
        fill(
            polygon(listOf(summit, shoulder, left, leftTip, middle, rightTip, right, along(rightEdge, 0.166f))),
            CREAM, distance,
        )
        fill(
            polygon(
                listOf(summit, shoulder, left, leftTip, middle) +
                    spine.filter { it.y < middle.y }.reversed(),
            ),
            SNOW_SHADE, distance,
        )
    }
    if (peak.far) return

    // Unas pocas grietas a mano alzada en la cara iluminada.
    val cracks = Path()
    for (crack in 0 until 5) {
        val inner = along(spine, 0.38f + crack * 0.11f)
        val outer = along(rightEdge, 0.38f + crack * 0.11f)
        val from = inner + (outer - inner) * (0.25f + random.nextFloat() * 0.4f)
        val length = (9 + random.nextFloat() * 10) * dp
        cracks.moveTo(from.x, from.y)
        cracks.lineTo(from.x + length * 0.35f, from.y + length * 0.5f)
        cracks.lineTo(from.x + length * 0.25f, from.y + length)
    }
    ink(cracks, alpha = 0.4f)
    ink(body, distance = distance)
}

/** Las montañas de una ciudad: cimas, de la más lejana a la más cercana, y las lomas de su pie. */
internal class Sierra(val peaks: List<Peak>, val foothills: List<Float>? = null) {

    /** La misma, vista al revés. */
    fun mirrored() = Sierra(
        peaks.map { Peak(1f - it.x, it.height, it.right, it.left, it.lit, it.shade, it.snow, it.far) },
        foothills?.reversed(),
    )
}

/** La sierra de cada ciudad, siempre la misma. */
internal fun sierraOf(spec: SceneSpec): Sierra {
    val random = spec.randomFor(9)
    val sierra = SIERRAS.random(random)
    return if (random.nextBoolean()) sierra.mirrored() else sierra
}

private fun haze(x: Float, height: Float, left: Float, right: Float) =
    Peak(x, height, left, right, Color(0xFF3C8196), Color(0xFF33748B), far = true)

/** El fondo oscuro del texto: tapa el centro. */
private fun backdrop(x: Float, height: Float, left: Float, right: Float) =
    Peak(x, height, left, right, Color(0xFF2B667F), Color(0xFF265C75), far = true)

private fun summit(x: Float, height: Float, left: Float, right: Float) =
    Peak(x, height, left, right, Color(0xFFD98F68), Color(0xFF7D6585), snow = true)

private fun crag(x: Float, height: Float, left: Float, right: Float) =
    Peak(x, height, left, right, Color(0xFFC27C62), Color(0xFF6C5A7C))

/**
 * Ninguna tiene la cima lejana en el centro justo ni los dos lados iguales: parecía un decorado.
 *
 * Las cimas claras van a los lados y las lomas se esconden en el centro, donde va el texto.
 */
internal val SIERRAS = listOf(
    // Dos nevadas con el valle abierto.
    Sierra(
        listOf(
            haze(0.30f, 84f, 0.30f, 0.34f), haze(0.69f, 72f, 0.28f, 0.32f), backdrop(0.44f, 82f, 0.42f, 0.50f),
            summit(0.09f, 114f, 0.30f, 0.30f), summit(0.99f, 98f, 0.28f, 0.30f),
            crag(0.23f, 66f, 0.22f, 0.20f), crag(0.81f, 58f, 0.18f, 0.24f),
        ),
    ),
    // Un gigante solo, y lo demás bajo.
    Sierra(
        listOf(
            haze(0.36f, 66f, 0.30f, 0.30f), haze(0.76f, 88f, 0.32f, 0.36f), backdrop(0.58f, 80f, 0.52f, 0.46f),
            summit(0.05f, 142f, 0.34f, 0.35f),
            crag(0.27f, 52f, 0.18f, 0.15f), crag(0.95f, 62f, 0.24f, 0.30f),
        ),
    ),
    // Cordal de muchas puntas.
    Sierra(
        listOf(
            haze(0.22f, 92f, 0.24f, 0.26f), haze(0.53f, 98f, 0.26f, 0.24f), haze(0.80f, 84f, 0.24f, 0.26f),
            backdrop(0.38f, 74f, 0.36f, 0.36f), backdrop(0.62f, 82f, 0.38f, 0.38f),
            summit(0.97f, 120f, 0.26f, 0.30f), crag(0.13f, 92f, 0.24f, 0.18f),
            crag(0.02f, 76f, 0.20f, 0.16f), crag(0.82f, 60f, 0.15f, 0.18f),
        ),
    ),
    // Montes viejos y boscosos con una nevada detrás.
    Sierra(
        listOf(
            haze(0.33f, 90f, 0.38f, 0.36f), backdrop(0.57f, 80f, 0.54f, 0.50f),
            summit(0.90f, 116f, 0.30f, 0.34f),
        ),
        foothills = listOf(-92f, -84f, -40f, 8f, 8f, -18f, -58f),
    ),
    // Desfiladero: dos paredes desiguales sobre el bosque.
    Sierra(
        listOf(
            haze(0.61f, 90f, 0.30f, 0.32f), backdrop(0.42f, 78f, 0.46f, 0.52f),
            summit(0.13f, 128f, 0.30f, 0.24f), summit(0.88f, 88f, 0.20f, 0.34f),
        ),
        foothills = listOf(-34f, -46f, -14f, 8f, 8f, -26f, -52f),
    ),
)

private val FOREST = Color(0xFF4F7F5C)
private val SNOWY_FOREST = Color(0xFFB4C8D3)
