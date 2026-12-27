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

/** Lo que cae: cuántas partículas y cuántas pantallas recorren por segundo. */
internal enum class Fall(val count: Int, val speed: Float, val length: Float) {
    DRIZZLE(26, 0.45f, 9f),
    RAIN(44, 0.75f, 14f),
    HEAVY(66, 1.05f, 20f),
    SNOW(46, 0.09f, 0f),
}

internal val SceneWeather.fall: Fall?
    get() = when (this) {
        SceneWeather.DRIZZLE -> Fall.DRIZZLE
        SceneWeather.RAIN -> Fall.RAIN
        SceneWeather.HEAVY_RAIN, SceneWeather.THUNDER -> Fall.HEAVY
        SceneWeather.SNOW -> Fall.SNOW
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

internal fun ScenePen.drawPrecipitation(elapsed: Float, slant: Float) {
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

        if (fall == Fall.SNOW) {
            val sway = sin(travel * 3 * TWO_PI + phase * TWO_PI) * 9 * dp
            drawFlake(Offset(x + sway, y), (1.4f + depth * 2.2f) * dp, index % 4 == 0)
        } else {
            // Gotas cortas y gordas: rayas finas serían lluvia de verdad, y triste.
            val length = fall.length * depth * dp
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
    val color = CREAM.copy(alpha = 0.85f)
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
    if (spec.weather.fall == null || spec.weather == SceneWeather.SNOW) return
    val random = Random(17)
    repeat(8) { index ->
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
