package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.random.Random

/**
 * Lo que rodea al sitio, quieto.
 *
 * En el centro va encima el texto blanco de la cabecera: ahí los tres fondos
 * ponen algo oscuro y sin tinta.
 */
internal fun ScenePen.drawTerrain() {
    drawBackdrop()
    drawRearBuildings()
    drawMeadows()
}

/** Lo que queda detrás del prado. Va aparte porque entre los dos cae la lluvia o la nieve; ver [FallLayer]. */
internal fun ScenePen.drawBackdrop() {
    when (spec.landscape.terrain) {
        Terrain.MOUNTAIN -> PEAKS.forEachIndexed { index, peak -> drawPeak(peak, 41 + index) }
        Terrain.COAST -> drawCoast()
        Terrain.INLAND -> drawHills()
    }
}

internal fun ScenePen.drawMeadows() {
    val snowy = spec.weather.isSnow
    val grass = if (spec.landscape.terrain == Terrain.INLAND) DRY_MEADOW else GREEN_MEADOW
    val colors = when (spec.weather) {
        // Nieve en sombra, no blanca: encima van títulos y tarjetas con texto blanco.
        SceneWeather.SNOW, SceneWeather.HEAVY_SNOW -> SNOWY_MEADOW
        // La débil aún deja ver la hierba.
        SceneWeather.LIGHT_SNOW -> grass.zip(SNOWY_MEADOW) { a, b -> lerp(a, b, 0.4f) }
        else -> when {
            spec.frosted -> grass.zip(SNOWY_MEADOW) { a, b -> lerp(a, b, 0.5f) }
            spec.weather.isFreezing -> grass.zip(SNOWY_MEADOW) { a, b -> lerp(a, b, 0.25f) }
            // Con calor o calima, hierba agostada.
            spec.air == SceneAir.HEAT || spec.air == SceneAir.DUST -> grass.zip(PARCHED) { a, b -> lerp(a, b, 0.55f) }
            else -> when (life.season) {
                Season.SUMMER -> grass.zip(PARCHED) { a, b -> lerp(a, b, 0.22f) }
                Season.AUTUMN -> grass.map { lerp(it, Color(0xFFB08A45), 0.22f) }
                Season.WINTER -> grass.map { lerp(it, Color(0xFF6F8F86), 0.28f) }
                else -> grass
            }
        }
    }

    val first = ridge(ground)
    if (spec.landscape.terrain == Terrain.COAST && !snowy && fits(100f)) {
        // Una franja de arena entre el mar y la hierba. En pantallas
        // estrechas subiría hasta las temperaturas, y no se pone.
        val shore = ridge(SHORE)
        fill(land(shore), SAND)
        ink(shore)
    }
    fill(land(first), colors[0])
    if (snowy) {
        val thickness = when (spec.weather) {
            SceneWeather.LIGHT_SNOW -> 4f
            SceneWeather.HEAVY_SNOW -> 13f
            else -> 9f
        }
        scope.drawPath(first, light.tint(SNOW), style = Stroke(thickness * dp, cap = StrokeCap.Round))
    } else {
        ink(first)
    }

    // De aquí abajo, un solo prado que se oscurece poco a poco. Con más perfiles,
    // el que caía tras «Próximas horas» se leía como otra curva de su gráfica.
    val second = ridge(FRONT_RIDGE)
    scope.drawPath(
        land(second),
        Brush.verticalGradient(
            listOf(light.tint(colors[1]), light.tint(colors[2])),
            startY = horizon,
            endY = horizon + MEADOW_FADE_DP * dp,
        ),
    )
    ink(second)
    drawIcePatches()
    drawGroundcover()
}

// ── Montaña ─────────────────────────────────────────────────────────────────

/** Una cima. [x] y los anchos van en fracción de pantalla; [height], en dp. */
private class Peak(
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

// ── Costa ───────────────────────────────────────────────────────────────────

private fun ScenePen.drawCoast() {
    val sea = at(0f, SEA_TOP)
    scope.drawRect(light.tint(SEA_FAR, 0.8f), sea, Size(width, 80 * dp))
    scope.drawRect(light.tint(SEA_NEAR, 0.4f), at(0f, -36f), Size(width, 60 * dp))

    drawHeadland(left = true, reach = limited(LEFT_HEADLAND.first), top = LEFT_HEADLAND.second)
    drawHeadland(left = false, reach = limited(RIGHT_HEADLAND.first), top = RIGHT_HEADLAND.second)
}

/** Alto de los acantilados en [x] píxeles, en dp desde el horizonte. Nulo sobre el mar. */
internal fun ScenePen.headlandTopAt(x: Float): Float? = when {
    x / dp < limited(LEFT_HEADLAND.first) * 0.7f -> -LEFT_HEADLAND.second
    (width - x) / dp < limited(RIGHT_HEADLAND.first) * 0.7f -> -RIGHT_HEADLAND.second
    else -> null
}

/** Acantilado que entra desde un borde: hierba arriba y roca abajo. */
private fun ScenePen.drawHeadland(left: Boolean, reach: Float, top: Float) {
    fun point(x: Float, y: Float) =
        Offset(if (left) x * dp else width - x * dp, horizon - y * dp)

    val rock = polygon(
        listOf(
            point(-4f, top), point(reach * 0.45f, top - 2), point(reach * 0.68f, top - 9),
            point(reach * 0.78f, top * 0.62f), point(reach * 0.9f, top * 0.42f),
            point(reach, 6f), point(reach, -20f), point(-4f, -20f),
        ),
    )
    shape(rock, CLIFF, 0.4f)
    val shade = polygon(
        listOf(
            point(reach * 0.30f, top - 14), point(reach * 0.44f, top * 0.55f),
            point(reach * 0.38f, top * 0.3f), point(reach * 0.52f, -20f), point(-4f, -20f), point(-4f, top - 12),
        ),
    )
    fill(shade, CLIFF_SHADE, 0.4f)
    val snowy = spec.weather.isSnow
    shape(
        polygon(
            listOf(
                point(-4f, top + 3), point(reach * 0.45f, top), point(reach * 0.70f, top - 8),
                point(reach * 0.60f, top - 14), point(reach * 0.44f, top - 10),
                point(reach * 0.30f, top - 16), point(reach * 0.14f, top - 11), point(-4f, top - 15),
            ),
        ),
        if (snowy) SNOW else GREEN_MEADOW[0], 0.3f,
    )
}

// ── Interior ────────────────────────────────────────────────────────────────

private fun ScenePen.drawHills() {
    fill(land(ridge(listOf(-74f, -92f, -80f, -98f, -78f))), Color(0xFF4C8F98), 1f)
    fill(land(ridge(listOf(-40f, -58f, -86f, -62f, -44f))), Color(0xFF2B6A74), 0.9f)

    // Campos de labor a los lados, con sus surcos.
    val snowy = spec.weather.isSnow
    val fieldTop = listOf(-62f, -46f, 4f, 8f, 4f, -42f, -66f)
    val field = ridge(fieldTop)
    fill(land(field), if (snowy) SNOWY_FIELD else FIELD, 0.4f)
    for (row in 1..4) {
        val furrow = ridge(fieldTop.map { it + row * 8f + row * (it + 62f) * 0.02f })
        scope.drawPath(
            furrow, light.tint(if (snowy) SNOWY_MEADOW[0] else FIELD_FURROW, 0.4f),
            style = Stroke(2f * dp),
        )
    }
    ink(field, distance = 0.4f)
}

// ── Paleta ──────────────────────────────────────────────────────────────────

/** De la más lejana a la más cercana. */
private val PEAKS = listOf(
    Peak(0.36f, 74f, 0.30f, 0.30f, Color(0xFF3C8196), Color(0xFF33748B), far = true),
    Peak(0.66f, 82f, 0.30f, 0.32f, Color(0xFF3C8196), Color(0xFF33748B), far = true),
    Peak(0.50f, 78f, 0.42f, 0.42f, Color(0xFF2B667F), Color(0xFF265C75), far = true),
    Peak(0.09f, 114f, 0.30f, 0.30f, Color(0xFFD98F68), Color(0xFF7D6585), snow = true),
    Peak(0.99f, 98f, 0.28f, 0.30f, Color(0xFFDD9A6C), Color(0xFF846A88), snow = true),
    Peak(0.23f, 66f, 0.22f, 0.20f, Color(0xFFC27C62), Color(0xFF6C5A7C)),
    Peak(0.81f, 58f, 0.18f, 0.24f, Color(0xFFC27C62), Color(0xFF6C5A7C)),
)

private val FRONT_RIDGE = listOf(-14f, -5f, 5f, -2f, -6f)
private const val MEADOW_FADE_DP = 560f

/** La arena se esconde en el centro, donde rozaría las temperaturas. */
private val SHORE = listOf(-38f, -20f, 1f, -16f, -32f)
/** El primer prado, y arriba y abajo del segundo. */
private val GREEN_MEADOW = listOf(
    Color(0xFF8DB866), Color(0xFF74A663), Color(0xFF43785E),
)
private val DRY_MEADOW = listOf(
    Color(0xFFA9B863), Color(0xFF8FA65C), Color(0xFF527657),
)
private val SNOWY_MEADOW = listOf(
    Color(0xFFA9C2D3), Color(0xFF7FA0B8), Color(0xFF547A96),
)
private val PARCHED = listOf(Color(0xFFD9B45F), Color(0xFFB59450), Color(0xFF7D6A42))
private val SNOW = Color(0xFFF3F4F2)
private val SNOW_SHADE = Color(0xFFB9BFD6)
private val SAND = Color(0xFFEBCB95)
private val SEA_FAR = Color(0xFF2A7A98)
private val SEA_NEAR = Color(0xFF216683)
private val CLIFF = Color(0xFFB98A6E)
private val CLIFF_SHADE = Color(0xFF7D6680)
private val FIELD = Color(0xFFE0B862)
private val FIELD_FURROW = Color(0xFFC9994E)
private val SNOWY_FIELD = Color(0xFFC3D3DE)
internal const val SEA_TOP = -56f

/** Cuánto entra cada acantilado y su alto, en dp. */
private val LEFT_HEADLAND = 122f to 74f
private val RIGHT_HEADLAND = 74f to 52f
