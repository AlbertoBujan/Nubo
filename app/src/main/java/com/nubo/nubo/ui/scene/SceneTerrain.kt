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

/** Lo que queda detrás del prado. Va aparte porque entre los dos cae la lluvia o la nieve; ver [FallLayer]. */
internal fun ScenePen.drawBackdrop() {
    when (spec.landscape.terrain) {
        Terrain.MOUNTAIN -> drawMountains()
        Terrain.COAST -> drawCoast()
        Terrain.INLAND -> drawHills()
    }
}

/** Los tres tonos del prado, de lejos a cerca, según el tiempo y la estación. */
internal fun ScenePen.meadowColors(): List<Color> {
    val grass = if (spec.landscape.terrain == Terrain.INLAND) DRY_MEADOW else GREEN_MEADOW
    return when (spec.weather) {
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
}

internal fun ScenePen.drawMeadows() {
    val snowy = spec.weather.isSnow
    val colors = meadowColors()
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
    // Sin tinta: una línea justo al pie de los edificios los cortaba del prado.
    drawMeadowTexture()
    drawIcePatches()
    drawGroundcover()
}

// ── Interior ────────────────────────────────────────────────────────────────

private fun ScenePen.drawHills() {
    val random = spec.randomFor(5)
    val relief = RELIEFS.random(random)
    val mirrored = random.nextBoolean()
    fun turned(offsets: List<Float>) = if (mirrored) offsets.reversed() else offsets
    fill(land(slope(turned(relief.far))), Color(0xFF4C8F98), 1f)
    fill(land(slope(turned(relief.near))), Color(0xFF2B6A74), 0.9f)

    // Campos de labor a los lados, con sus surcos.
    val snowy = spec.weather.isSnow
    val fieldTop = turned(relief.field)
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

/** Las lomas de tierra adentro, de izquierda a derecha y en dp desde el horizonte. */
private class Relief(val far: List<Float>, val near: List<Float>, val field: List<Float>)

/**
 * Ninguna es simétrica: con la cima en el centro parecía una meseta puesta detrás del texto.
 *
 * La cercana no baja de 70 dp en el tercio central: es el fondo oscuro del texto. El campo,
 * que es claro, ahí se esconde.
 */
private val RELIEFS = listOf(
    // Una cima a un lado y una ladera larga.
    Relief(
        far = listOf(-66f, -78f, -88f, -104f, -122f, -108f, -84f),
        near = listOf(-52f, -86f, -118f, -96f, -78f, -60f, -36f),
        field = listOf(-40f, -28f, 4f, 8f, 4f, -52f, -74f),
    ),
    // Cuesta que cruza la pantalla entera.
    Relief(
        far = listOf(-58f, -72f, -96f, -92f, -108f, -124f, -118f),
        near = listOf(-112f, -106f, -92f, -86f, -74f, -52f, -40f),
        field = listOf(-70f, -56f, 4f, 8f, 4f, -26f, -46f),
    ),
    // Dos cimas desiguales con el collado descentrado.
    Relief(
        far = listOf(-96f, -112f, -92f, -86f, -90f, -100f, -76f),
        near = listOf(-44f, -72f, -84f, -76f, -110f, -102f, -58f),
        field = listOf(-64f, -34f, 4f, 8f, 4f, -44f, -52f),
    ),
    // Lomas bajas que se van apagando.
    Relief(
        far = listOf(-104f, -94f, -108f, -98f, -84f, -80f, -64f),
        near = listOf(-30f, -54f, -78f, -92f, -84f, -86f, -72f),
        field = listOf(-52f, -48f, 4f, 8f, 4f, -34f, -72f),
    ),
)

private val FRONT_RIDGE = listOf(-14f, -5f, 5f, -2f, -6f)
private const val MEADOW_FADE_DP = 560f

/** La arena se esconde en el centro, donde rozaría las temperaturas. */
internal val SHORE = listOf(-38f, -20f, 1f, -16f, -32f)
/** El primer prado, y arriba y abajo del segundo. */
internal val GREEN_MEADOW = listOf(
    Color(0xFF8DB866), Color(0xFF74A663), Color(0xFF43785E),
)
private val DRY_MEADOW = listOf(
    Color(0xFFA9B863), Color(0xFF8FA65C), Color(0xFF527657),
)
private val SNOWY_MEADOW = listOf(
    Color(0xFFA9C2D3), Color(0xFF7FA0B8), Color(0xFF547A96),
)
private val PARCHED = listOf(Color(0xFFD9B45F), Color(0xFFB59450), Color(0xFF7D6A42))
internal val SNOW = Color(0xFFF3F4F2)
internal val SNOW_SHADE = Color(0xFFB9BFD6)
private val SAND = Color(0xFFEBCB95)
private val FIELD = Color(0xFFE0B862)
private val FIELD_FURROW = Color(0xFFC9994E)
private val SNOWY_FIELD = Color(0xFFC3D3DE)
