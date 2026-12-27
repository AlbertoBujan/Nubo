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
 * Lo que hace la gente del sitio a esa hora.
 *
 * Va por escalones y no de forma continua: cada cambio funde un dibujo con otro,
 * y con un valor nuevo por minuto se estaría fundiendo siempre.
 */
data class SceneLife(
    /** Ventanas encendidas, de 0 a 100. */
    val lights: Int = 70,
    /** Humo de las chimeneas, de 0 a 3. */
    val smoke: Int = 0,
    val people: Boolean = false,
    /** Coches a la vez, de 0 a 3. */
    val traffic: Int = 0,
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
            val inhabited = place != Settlement.WILD
            val coast = landscape.terrain == Terrain.COAST
            val dark = needsLamps(phase, weather)
            return SceneLife(
                lights = if (dark) lightsAt(hour, place) else 0,
                smoke = if (place == Settlement.VILLAGE || place == Settlement.TOWN) {
                    smokeAt(hour, temperature)
                } else {
                    0
                },
                // Con tormenta o nevada fuerte no hay nadie fuera.
                people = inhabited && hour in 8f..23f &&
                    !weather.isStorm && weather != SceneWeather.HEAVY_SNOW,
                traffic = trafficAt(hour, place),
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

/** Porcentaje de ventanas encendidas a esa hora. Una metrópolis nunca duerme del todo. */
internal fun lightsAt(hour: Float, place: Settlement): Int {
    val share = when {
        hour < 0.5f -> 42
        hour < 2f -> 20
        hour < 5f -> 6
        hour < 6f -> 14
        hour < 7f -> 36
        hour < 9f -> 62
        hour < 17f -> 50
        hour < 22.5f -> 82
        hour < 23.5f -> 62
        else -> 50
    }
    return if (place == Settlement.METROPOLIS) maxOf(share, 24) else share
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

internal fun trafficAt(hour: Float, place: Settlement): Int {
    val most = when (place) {
        Settlement.METROPOLIS -> 3
        Settlement.CITY -> 2
        Settlement.TOWN -> 1
        else -> return 0
    }
    return when {
        hour < 1f || hour >= 23f -> (most - 1).coerceAtLeast(0)
        hour < 6f -> if (most == 3) 1 else 0
        else -> most
    }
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
internal data class SkySpot(val x: Float, val y: Float, val alpha: Float)

/**
 * Sitio aproximado de un astro según lo que lleve recorrido.
 *
 * Sube por la izquierda y baja por la derecha. El arco de verdad pasaría a mediodía
 * por detrás del nombre y la temperatura, que son blancos: por eso el centro se
 * cruza deprisa, por arriba y casi transparente.
 */
internal fun skySpot(progress: Float, mirrored: Boolean = false): SkySpot {
    val p = progress.coerceIn(-0.1f, 1.1f)
    val near = if (p <= 0.5f) p else 1f - p
    val climb = near / SIDE_SHARE
    val spot = if (climb <= 1f) {
        val rise = if (climb < 0f) climb * 1.5f else kotlin.math.sin(climb * TWO_PI / 4)
        SkySpot(x = 0.27f - 0.045f * rise, y = 198f - 66f * rise, alpha = 1f)
    } else {
        val t = (near - SIDE_SHARE) / (0.5f - SIDE_SHARE)
        SkySpot(
            x = 0.225f + 0.275f * t,
            y = 132f - 78f * kotlin.math.sin(t * TWO_PI / 4),
            alpha = (1f - 3f * t).coerceAtLeast(0.12f),
        )
    }
    val rightSide = (p > 0.5f) != mirrored
    return if (rightSide) spot.copy(x = 1f - spot.x) else spot
}

/** Parte del recorrido que se pasa a cada lado; el resto es el cruce. */
private const val SIDE_SHARE = 0.46f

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
