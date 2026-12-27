package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nubo.nubo.ui.components.MAX_FLASH_ALPHA
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Lo que cae: cuántas partículas, a cuántas pantallas por segundo y de qué tamaño. */
internal enum class Fall(
    val count: Int,
    val speed: Float,
    /** Largo de la gota en dp, o radio del copo mayor. */
    val size: Float,
    /** Charcos con ondas en el prado. */
    val ripples: Int = 0,
) {
    DRIZZLE(22, 0.42f, 8f, ripples = 3),
    LIGHT_RAIN(34, 0.62f, 11f, ripples = 5),
    RAIN(54, 0.82f, 15f, ripples = 8),
    HEAVY_RAIN(88, 1.12f, 22f, ripples = 13),
    HAIL(80, 1.12f, 20f, ripples = 10),
    LIGHT_SNOW(24, 0.06f, 2.6f),
    SNOW(52, 0.09f, 3.6f),
    HEAVY_SNOW(110, 0.15f, 4.4f),
}

internal val SceneWeather.fall: Fall?
    get() = when (this) {
        SceneWeather.DRIZZLE -> Fall.DRIZZLE
        SceneWeather.FREEZING_DRIZZLE -> Fall.DRIZZLE
        SceneWeather.LIGHT_RAIN, SceneWeather.LIGHT_SHOWERS -> Fall.LIGHT_RAIN
        SceneWeather.RAIN, SceneWeather.SHOWERS, SceneWeather.FREEZING_RAIN -> Fall.RAIN
        SceneWeather.HEAVY_RAIN, SceneWeather.HEAVY_SHOWERS, SceneWeather.THUNDER -> Fall.HEAVY_RAIN
        SceneWeather.HAIL -> Fall.HAIL
        SceneWeather.LIGHT_SNOW -> Fall.LIGHT_SNOW
        SceneWeather.SNOW -> Fall.SNOW
        SceneWeather.HEAVY_SNOW -> Fall.HEAVY_SNOW
        else -> null
    }

/** Si cae algo del cielo. */
val SceneWeather.isFalling: Boolean get() = fall != null

/**
 * Inclinación de lo que cae, en anchos por pantalla recorrida.
 *
 * El grado dice de **dónde** viene el viento, así que empuja al lado contrario.
 */
internal fun windSlant(windSpeed: Int?, windDegrees: Int?): Float {
    val speed = (windSpeed ?: 0).coerceIn(0, 60) / 60f
    val degrees = windDegrees ?: return 0f
    return -sin(Math.toRadians(degrees.toDouble())).toFloat() * speed * 0.6f
}

internal fun ScenePen.drawPrecipitation(elapsed: Float) {
    val fall = spec.weather.fall ?: return
    val random = Random(7)
    val reach = height + 40 * dp
    repeat(fall.count) { index ->
        val x0 = random.nextFloat()
        val phase = random.nextFloat()
        val depth = 0.6f + random.nextFloat() * 0.4f
        // Pasadas enteras por ciclo: así no salta cuando el reloj vuelve a cero.
        val passes = (fall.speed * depth * SCENE_CYCLE_SECONDS).roundToInt()
        val travel = (phase + elapsed / SCENE_CYCLE_SECONDS * passes).mod(1f)
        val y = travel * reach - 20 * dp
        val x = (x0 + slant * travel).mod(1f) * width

        if (spec.weather.isSnow) {
            val sway = sin(travel * 3 * TWO_PI + phase * TWO_PI) * 9 * dp
            drawFlake(Offset(x + sway, y), fall.size * depth * dp, index % 4 == 0)
        } else if (fall == Fall.HAIL && index % 3 == 0) {
            // Entre la lluvia, bolitas de hielo con su contorno.
            scope.drawCircle(CREAM, 2.9f * depth * dp, Offset(x, y))
            scope.drawCircle(light.ink.copy(alpha = 0.5f), 2.9f * depth * dp, Offset(x, y), style = Stroke(0.8f * dp))
        } else {
            // Gotas cortas y gordas: rayas finas serían lluvia de verdad, y triste.
            val length = fall.size * depth * dp
            scope.drawLine(
                RAINDROP.copy(alpha = 0.62f * depth),
                Offset(x, y),
                Offset(x + slant * width / reach * length, y + length),
                strokeWidth = 2.9f * depth * dp,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun ScenePen.drawFlake(center: Offset, radius: Float, star: Boolean) {
    // Por debajo del paisaje están los datos: ahí los copos se apartan.
    val color = CREAM.copy(alpha = if (center.y > horizon) 0.5f else 0.85f)
    if (!star) {
        scope.drawCircle(color, radius, center)
        return
    }
    for (arm in 0 until 3) {
        val angle = TWO_PI * arm / 6
        val tip = Offset(cos(angle), sin(angle)) * (radius * 1.7f)
        scope.drawLine(color, center - tip, center + tip, 1.4f * dp, StrokeCap.Round)
    }
}

/** Ondas de los charcos en el prado, a los lados. */
internal fun ScenePen.drawRipples(elapsed: Float) {
    // Sobre el hielo no hay charcos.
    if (spec.weather.isFreezing) return
    val ripples = spec.weather.fall?.ripples ?: return
    val random = Random(17)
    repeat(ripples) { index ->
        val x = random.nextFloat() * width
        val t = (elapsed / SCENE_CYCLE_SECONDS * 420 + random.nextFloat() + index * 0.13f).mod(1f)
        val size = Size((4 + 13 * t) * dp, (1.6f + 4.5f * t) * dp)
        val center = Offset(x, groundAt(x) + 7 * dp)
        scope.drawOval(
            RAINDROP.copy(alpha = 0.7f * (1f - t)),
            center - Offset(size.width / 2, size.height / 2), size,
            style = Stroke(1.4f * dp),
        )
    }
}

/** Destello y rayo de dibujo. [strength] sigue la curva de `flashAlphaAt`. */
internal fun ScenePen.drawLightning(strength: Float, seed: Int) {
    if (strength <= 0f) return
    scope.drawRect(Color(0xFFEAF2FF).copy(alpha = strength * MAX_FLASH_ALPHA))
    // Alterna de lado y nunca cae en el centro, donde está el texto.
    val base = fromTop(if (seed % 2 == 0) 0.17f else 0.83f, 92f)
    val bolt = poly(base, 2f, 0f, -11f, 30f, -2f, 28f, -9f, 58f, 11f, 21f, 2f, 22f, 10f, 0f)
    scope.drawPath(bolt, Color(0xFFFFD766).copy(alpha = strength))
    scope.drawPath(bolt, light.ink.copy(alpha = strength), style = outline)
}

private val RAINDROP = Color(0xFFC4E6F0)
