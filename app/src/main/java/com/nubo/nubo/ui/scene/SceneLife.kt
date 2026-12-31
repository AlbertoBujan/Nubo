package com.nubo.nubo.ui.scene

import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import java.time.LocalDateTime
import java.time.Month
import kotlin.math.abs

/** Estación del sitio. En los trópicos no hay cuatro, y se queda en [NONE]. */
enum class Season {
    NONE, SPRING, SUMMER, AUTUMN, WINTER;

    companion object {
        fun of(month: Month, latitude: Double?): Season {
            if (latitude == null || abs(latitude) < TROPIC) return NONE
            // Por meses completos, que es como se cuentan en meteorología.
            val north = when (month) {
                Month.MARCH, Month.APRIL, Month.MAY -> SPRING
                Month.JUNE, Month.JULY, Month.AUGUST -> SUMMER
                Month.SEPTEMBER, Month.OCTOBER, Month.NOVEMBER -> AUTUMN
                else -> WINTER
            }
            if (latitude > 0) return north
            return when (north) {
                SPRING -> AUTUMN
                SUMMER -> WINTER
                AUTUMN -> SPRING
                else -> SUMMER
            }
        }

        private const val TROPIC = 23.4
    }
}

/** Si es Nochevieja en la ciudad: cada una entra en el año a su medianoche. */
internal fun isNewYear(now: LocalDateTime): Boolean =
    now.dayOfYear == 1 && now.hour == 0 && now.minute < FIREWORKS_MINUTES

private const val FIREWORKS_MINUTES = 20

/**
 * Lo que cambia en el sitio con la hora y la fecha.
 *
 * Va por escalones y no de forma continua: cada cambio funde un dibujo con otro,
 * y con un valor nuevo por minuto se estaría fundiendo siempre.
 */
data class SceneLife(
    /** Ventanas encendidas, de 0 a 100. */
    val lights: Int = 50,
    /** Humo de las chimeneas, de 0 a 3. */
    val smoke: Int = 0,
    /** Sombrillas en la playa. */
    val beach: Boolean = false,
    /** Barcos de pesca faenando de madrugada. */
    val fishing: Boolean = false,
    val season: Season = Season.NONE,
    /** Fuegos artificiales de Año Nuevo. */
    val fireworks: Boolean = false,
) {
    companion object {
        fun of(
            now: LocalDateTime,
            landscape: Landscape,
            phase: SunPhase,
            weather: SceneWeather,
            temperature: Int?,
            latitude: Double?,
        ): SceneLife {
            val hour = now.hour + now.minute / 60f
            val place = landscape.settlement
            val coast = landscape.terrain == Terrain.COAST
            val dark = needsLamps(phase, weather)
            return SceneLife(
                lights = if (dark) lightsAt(hour, place) else 0,
                smoke = if (place in Settlement.SMALL_HAMLET..Settlement.TOWN) {
                    smokeAt(hour, temperature)
                } else {
                    0
                },
                beach = coast && phase == SunPhase.DAY && (temperature ?: 0) >= BEACH_DEGREES &&
                    (weather == SceneWeather.CLEAR || weather == SceneWeather.PARTLY),
                fishing = coast && dark && hour in 4f..9f && !weather.isStorm,
                season = Season.of(now.month, latitude),
                fireworks = isNewYear(now),
            )
        }

        private const val BEACH_DEGREES = 26
    }
}

/** Si hace falta luz artificial: no es de día, o está muy oscuro. */
internal fun needsLamps(phase: SunPhase, weather: SceneWeather): Boolean =
    phase != SunPhase.DAY || weather.gloom >= 0.45f

/**
 * Porcentaje de ventanas encendidas a esa hora. Una metrópolis nunca duerme del todo.
 *
 * Ni a la hora de cenar pasa de la mitad: con el 82 % parecían todas encendidas.
 */
internal fun lightsAt(hour: Float, place: Settlement): Int {
    val share = when {
        hour < 0.5f -> 26
        hour < 2f -> 14
        hour < 5f -> 6
        hour < 6f -> 10
        hour < 7f -> 24
        hour < 9f -> 38
        hour < 17f -> 32
        hour < 19f -> 42
        hour < 22.5f -> 50
        hour < 23.5f -> 38
        else -> 32
    }
    return if (place == Settlement.METROPOLIS) maxOf(share, 16) else share
}

/** Sin temperatura conocida solo cuentan las comidas. */
internal fun smokeAt(hour: Float, temperature: Int?): Int {
    val cold = when {
        temperature == null || temperature > 10 -> 0
        temperature > 5 -> 1
        temperature > 0 -> 2
        else -> 3
    }
    // De madrugada el fuego se queda en brasas.
    if (hour < 6f) return (cold - 1).coerceAtLeast(0)
    val cooking = hour in 13f..15.5f || hour in 20f..22f
    return if (cooking) maxOf(cold, 2) else cold
}

// ── Sol y luna ──────────────────────────────────────────────────────────────

/** Por dónde van el sol y la luna, de 0 (salida) a 1 (puesta). Nulo si no están. */
data class SkyPosition(
    val sun: Float? = 0.74f,
    val moon: Float? = 0.74f,
    /** En el hemisferio sur cruzan el cielo de derecha a izquierda. */
    val mirrored: Boolean = false,
) {
    fun isLightOnRight(night: Boolean): Boolean =
        (if (night) moon else sun)?.let { skySpot(it, mirrored).x > 0.5f } ?: true
}

/** Sitio de un astro: [x] en fracción de ancho, [y] en dp bajo la barra de estado. */
internal data class SkySpot(val x: Float, val y: Float)

/**
 * Sitio aproximado de un astro según lo que lleve recorrido.
 *
 * Sube por la izquierda y baja por la derecha. El arco de verdad pasaría a mediodía por
 * detrás del nombre y la temperatura, que son blancos: por eso no cruza, y a mitad del
 * recorrido cambia de lado. Antes cruzaba casi transparente y parecía un fallo. El cambio
 * se funde porque va también en la escena; ver [SceneSpec.lightOnRight].
 */
internal fun skySpot(progress: Float, mirrored: Boolean = false): SkySpot {
    val p = progress.coerceIn(-0.1f, 1.1f)
    val climb = (if (p <= 0.5f) p else 1f - p) / 0.5f
    val rise = if (climb < 0f) climb * 1.5f else kotlin.math.sin(climb * TWO_PI / 4)
    val x = 0.27f - 0.045f * rise
    val rightSide = (p > 0.5f) != mirrored
    return SkySpot(x = if (rightSide) 1f - x else x, y = 198f - 66f * rise)
}

/** Un paso por el cielo, de la salida a la puesta. */
data class SkyPass(val rise: LocalDateTime, val set: LocalDateTime) {

    /** Lo recorrido en [now]. Con [margin] minutos se cuenta también justo antes y después. */
    fun progressAt(now: LocalDateTime, margin: Long = 0): Float? {
        if (now < rise.minusMinutes(margin) || now > set.plusMinutes(margin)) return null
        val total = java.time.Duration.between(rise, set).seconds.toFloat()
        if (total <= 0f) return null
        return java.time.Duration.between(rise, now).seconds / total
    }
}
