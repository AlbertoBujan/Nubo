package com.nubo.nubo.ui.scene

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nubo.nubo.domain.astro.MoonPhase
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.weather.SunPhase
import com.nubo.nubo.domain.weather.WeatherCodeGroup

/** El tiempo, en lo que le importa al dibujo. */
enum class SceneWeather(
    /** Cuánto apaga la luz y los colores, de 0 a 1. */
    val gloom: Float,
    /** Niebla que se come lo lejano. */
    val haze: Float = 0f,
) {
    CLEAR(0f),
    PARTLY(0.18f),
    CLOUDY(0.55f),
    FOG(0.5f, haze = 0.8f),
    DRIZZLE(0.45f),
    LIGHT_RAIN(0.55f),
    RAIN(0.68f),
    HEAVY_RAIN(0.85f, haze = 0.08f),
    THUNDER(0.95f, haze = 0.1f),
    HAIL(0.95f, haze = 0.1f),
    LIGHT_SNOW(0.35f),
    SNOW(0.45f, haze = 0.06f),
    HEAVY_SNOW(0.65f, haze = 0.08f),
    ;

    /** Si las nubes cubren el cielo y tapan sol, luna y estrellas. */
    val overcast: Boolean get() = this != CLEAR && this != PARTLY && this != FOG

    val isSnow: Boolean get() = this == LIGHT_SNOW || this == SNOW || this == HEAVY_SNOW

    val isStorm: Boolean get() = this == THUNDER || this == HAIL

    companion object {
        fun fromSkyCode(code: String?): SceneWeather {
            val numeric = WeatherCodeGroup.numericValue(code) ?: return CLEAR
            return when (WeatherCodeGroup.fromCode(code)) {
                WeatherCodeGroup.CLEAR -> CLEAR
                // El 1 es «poco nuboso»: sigue siendo un día de sol.
                WeatherCodeGroup.PARTLY_CLOUDY -> if (numeric <= 1) CLEAR else PARTLY
                WeatherCodeGroup.CLOUDY -> CLOUDY
                WeatherCodeGroup.FOG -> FOG
                WeatherCodeGroup.DRIZZLE -> DRIZZLE
                WeatherCodeGroup.RAIN -> when (numeric) {
                    61, 66, 80 -> LIGHT_RAIN
                    65, 67, 82 -> HEAVY_RAIN
                    else -> RAIN
                }
                WeatherCodeGroup.SNOW -> when (numeric) {
                    71, 77, 85 -> LIGHT_SNOW
                    75, 86 -> HEAVY_SNOW
                    else -> SNOW
                }
                WeatherCodeGroup.THUNDER -> if (numeric >= 96) HAIL else THUNDER
            }
        }
    }
}

/** La luna del fondo, en cuatro fases: a este tamaño más matices no se distinguen. */
enum class SceneMoon {
    NEW, LIT_RIGHT, FULL, LIT_LEFT;

    companion object {
        /** La creciente se ilumina por la derecha; desde el sur se ve al revés. */
        fun of(phase: MoonPhase?, southernSky: Boolean): SceneMoon = when (phase) {
            null, MoonPhase.FULL -> FULL
            MoonPhase.NEW -> NEW
            MoonPhase.WAXING_CRESCENT, MoonPhase.FIRST_QUARTER, MoonPhase.WAXING_GIBBOUS ->
                if (southernSky) LIT_LEFT else LIT_RIGHT
            MoonPhase.WANING_GIBBOUS, MoonPhase.LAST_QUARTER, MoonPhase.WANING_CRESCENT ->
                if (southernSky) LIT_RIGHT else LIT_LEFT
        }
    }
}

/** Todo lo que decide qué se dibuja. Dos iguales son la misma imagen. */
data class SceneSpec(
    val landscape: Landscape = Landscape.DEFAULT,
    val phase: SunPhase = SunPhase.DAY,
    val weather: SceneWeather = SceneWeather.CLEAR,
    val moon: SceneMoon = SceneMoon.FULL,
)

/**
 * La luz de una escena.
 *
 * Los dibujos usan siempre los colores de mediodía y [tint] los lleva a la hora
 * y al tiempo que haga. Con una paleta por combinación serían más de 50 por paisaje.
 */
class SceneLight(val spec: SceneSpec) {
    private val gloom = spec.weather.gloom

    /** Cielo de arriba abajo, hasta el horizonte. */
    val sky: List<Color> = if (spec.weather == SceneWeather.FOG) {
        // Con niebla no hay degradado: todo es del mismo tono, y no muy claro
        // porque lo lejano se funde con él justo detrás del texto.
        when (spec.phase) {
            SunPhase.DAY -> DAY_FOG
            SunPhase.SUNRISE -> SUNRISE_FOG
            SunPhase.SUNSET -> SUNSET_FOG
            SunPhase.NIGHT -> NIGHT_FOG
        }
    } else {
        val (clear, grey) = when (spec.phase) {
            SunPhase.DAY -> DAY_SKY to DAY_GREY
            SunPhase.SUNRISE -> SUNRISE_SKY to SUNRISE_GREY
            SunPhase.SUNSET -> SUNSET_SKY to SUNSET_GREY
            SunPhase.NIGHT -> NIGHT_SKY to NIGHT_GREY
        }
        clear.zip(grey) { a, b -> lerp(a, b, gloom) }
    }

    private val ambient = when (spec.phase) {
        SunPhase.DAY -> Triple(1f, 1f, 1f)
        SunPhase.SUNRISE -> Triple(0.92f, 0.78f, 0.88f)
        SunPhase.SUNSET -> Triple(0.98f, 0.74f, 0.70f)
        SunPhase.NIGHT -> Triple(0.32f, 0.40f, 0.64f)
    }

    /** Ventanas y faroles encendidos: de noche, al caer el sol o si está oscuro. */
    val lampsOn: Boolean =
        spec.phase == SunPhase.NIGHT || spec.phase == SunPhase.SUNSET || gloom >= 0.45f

    val ink: Color = if (spec.phase == SunPhase.NIGHT) INK_NIGHT else INK

    /** [distance]: 0 en primer plano, 1 en el horizonte; lo lejano pierde color. */
    fun tint(color: Color, distance: Float = 0f): Color {
        val grey = color.red * 0.3f + color.green * 0.59f + color.blue * 0.11f
        // Apaga poco a propósito: un día de lluvia tiene que seguir siendo alegre.
        val fade = gloom * 0.28f
        val dim = 1f - gloom * 0.2f
        fun channel(value: Float, light: Float) =
            ((value + (grey - value) * fade) * dim * light).coerceIn(0f, 1f)

        val lit = Color(
            channel(color.red, ambient.first),
            channel(color.green, ambient.second),
            channel(color.blue, ambient.third),
            color.alpha,
        )
        return lerp(lit, sky.last().copy(alpha = color.alpha), spec.weather.haze * distance)
    }

    private companion object {
        fun sky(vararg rgb: Long) = rgb.map { Color(it) }

        // El texto de la cabecera es blanco: ninguno puede ser claro donde va.
        val DAY_SKY = sky(0xFF2580AB, 0xFF2F8DB0, 0xFF4DA3B2)
        val DAY_GREY = sky(0xFF3B6C87, 0xFF477B92, 0xFF5E929F)
        val SUNRISE_SKY = sky(0xFF45518F, 0xFF87639E, 0xFFDE8E84)
        val SUNRISE_GREY = sky(0xFF4A5078, 0xFF6C6488, 0xFFA27C8B)
        val SUNSET_SKY = sky(0xFF4A3E7E, 0xFFA2527C, 0xFFE98A58)
        val SUNSET_GREY = sky(0xFF463F68, 0xFF735577, 0xFFAB7470)
        val NIGHT_SKY = sky(0xFF131B3C, 0xFF1D2D5A, 0xFF335080)
        val DAY_FOG = sky(0xFF5B7F8F, 0xFF547686, 0xFF4B6B7B)
        val SUNRISE_FOG = sky(0xFF67607F, 0xFF6C637F, 0xFF6E6079)
        val SUNSET_FOG = sky(0xFF665272, 0xFF6E5674, 0xFF70586C)
        val NIGHT_FOG = sky(0xFF1E2846, 0xFF243050, 0xFF2A3857)
        val NIGHT_GREY = sky(0xFF151B31, 0xFF1E2948, 0xFF2D3C5B)
    }
}

/** Tinta: azul muy oscuro, que contra los tonos cálidos cansa menos que el negro. */
internal val INK = Color(0xFF22304A)
private val INK_NIGHT = Color(0xFF0C1226)
