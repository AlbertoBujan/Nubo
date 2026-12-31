package com.nubo.nubo.ui.scene

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nubo.nubo.domain.astro.MoonPhase
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Region
import com.nubo.nubo.domain.landscape.Terrain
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
    ICY_FOG(0.5f, haze = 0.8f),
    DRIZZLE(0.45f),
    FREEZING_DRIZZLE(0.5f),
    LIGHT_SHOWERS(0.3f),
    SHOWERS(0.42f),
    HEAVY_SHOWERS(0.58f),
    FREEZING_RAIN(0.65f),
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
    val overcast: Boolean get() = this != CLEAR && this != PARTLY && !isFog && !isShower

    val isFog: Boolean get() = this == FOG || this == ICY_FOG

    /** Chubascos: llueve, pero con un claro entre las nubes. */
    val isShower: Boolean
        get() = this == LIGHT_SHOWERS || this == SHOWERS || this == HEAVY_SHOWERS

    /** Lluvia o llovizna que se hiela al caer. */
    val isFreezing: Boolean get() = this == FREEZING_DRIZZLE || this == FREEZING_RAIN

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
                WeatherCodeGroup.FOG -> if (numeric == 48) ICY_FOG else FOG
                WeatherCodeGroup.DRIZZLE -> if (numeric >= 56) FREEZING_DRIZZLE else DRIZZLE
                WeatherCodeGroup.RAIN -> when (numeric) {
                    61 -> LIGHT_RAIN
                    65 -> HEAVY_RAIN
                    66, 67 -> FREEZING_RAIN
                    80 -> LIGHT_SHOWERS
                    81 -> SHOWERS
                    82 -> HEAVY_SHOWERS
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

/** Lo que tiene el aire además del tiempo que hace. */
enum class SceneAir {
    NORMAL, DUST, HEAT, FROST;

    companion object {
        /** De más a menos raro; solo sale uno. [dust] en µg/m³. */
        fun of(weather: SceneWeather, phase: SunPhase, temperature: Int?, dust: Double?): SceneAir {
            // Lloviendo o con niebla ya hay bastante que contar.
            if (weather.isFalling || weather.isFog) return NORMAL
            val open = weather == SceneWeather.CLEAR || weather == SceneWeather.PARTLY
            return when {
                (dust ?: 0.0) >= DUST_LIMIT -> DUST
                open && phase == SunPhase.DAY && temperature != null && temperature >= HEAT_LIMIT -> HEAT
                open && temperature != null && temperature <= 0 -> FROST
                else -> NORMAL
            }
        }

        /** Por encima, el polvo ya se nota en el color del cielo. */
        private const val DUST_LIMIT = 100.0
        private const val HEAT_LIMIT = 35
    }
}

/** Viento fuerte: fuerza 6 sostenida, o rachas que se notan aunque la media no llegue. */
fun isWindy(speed: Int?, gusts: Int?): Boolean = (speed ?: 0) >= 40 || (gusts ?: 0) >= 60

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
    val air: SceneAir = SceneAir.NORMAL,
    val windy: Boolean = false,
    /**
     * Hacia dónde dobla las cosas el viento fuerte. Va aquí para que, si rola, se
     * funda un dibujo con otro en vez de saltar los árboles de lado.
     */
    val windToLeft: Boolean = false,
    val life: SceneLife = SceneLife(),
    /** Hay un aviso costero en vigor: mar revuelto y nadie navegando. */
    val roughSea: Boolean = false,
    /**
     * De qué lado están el sol o la luna, y por tanto el claro de las nubes.
     *
     * A mediodía cambian de lado: va aquí, y no solo en [SkyPosition], para que se funda.
     */
    val lightOnRight: Boolean = true,
    /** Qué combinación de adornos llevan los edificios: cada ciudad tiene la suya. */
    val decor: Int = 0,
    /** Decide el estilo de los edificios. */
    val region: Region = Region.EUROPE,
) {
    /** Si hay algo que a 15 fotogramas por segundo iría a tirones. */
    val needsFastClock: Boolean
        get() = weather.isFalling || windy || life.fireworks

    /** Escarcha en la hierba y los árboles, sin haber nevado. */
    val frosted: Boolean get() = air == SceneAir.FROST || weather == SceneWeather.ICY_FOG
}

/**
 * La luz de una escena.
 *
 * Los dibujos usan siempre los colores de mediodía y [tint] los lleva a la hora
 * y al tiempo que haga. Con una paleta por combinación serían más de 50 por paisaje.
 */
class SceneLight(val spec: SceneSpec) {
    /** Los edificios que le han tocado. Aquí y no en el lápiz, que se crea en cada fotograma. */
    internal val town by lazy { SceneTown(spec) }
    /** Lo que hay en el centro, tierra adentro; nulo en la costa y en los sitios aislados. */
    internal val promenade by lazy { if (spec.landscape.terrain == Terrain.COAST) null else promenadeOf(spec) }
    internal val coast by lazy { coastOf(spec) }
    internal val sierra by lazy { sierraOf(spec) }

    private val gloom = spec.weather.gloom
    private val dusty = spec.air == SceneAir.DUST
    private val haze = if (dusty) DUST_HAZE else spec.weather.haze

    /** Cielo de arriba abajo, hasta el horizonte. */
    val sky: List<Color> = if (spec.weather.isFog) {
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
        val open = clear.zip(grey) { a, b -> lerp(a, b, gloom) }
        when (spec.air) {
            // La calima tiñe todo de ocre; de noche apenas se nota.
            SceneAir.DUST -> open.zip(DUST_SKY) { a, b ->
                lerp(a, b, if (spec.phase == SunPhase.NIGHT) 0.2f else 0.85f)
            }
            SceneAir.HEAT -> open.zip(DUST_SKY) { a, b -> lerp(a, b, 0.22f) }
            else -> open
        }
    }

    private val ambient = when (spec.phase) {
        SunPhase.DAY -> Triple(1f, 1f, 1f)
        SunPhase.SUNRISE -> Triple(0.96f, 0.77f, 0.82f)
        SunPhase.SUNSET -> Triple(1f, 0.71f, 0.64f)
        SunPhase.NIGHT -> Triple(0.32f, 0.40f, 0.64f)
    }

    /** Faros y faroles encendidos. Las ventanas van además por horas; ver [SceneLife.lights]. */
    val lampsOn: Boolean = needsLamps(spec.phase, spec.weather)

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
            channel(color.blue, ambient.third * if (dusty) 0.9f else 1f),
            color.alpha,
        )
        return lerp(lit, sky.last().copy(alpha = color.alpha), haze * distance)
    }

    /** Cuánto se funde la tinta con el cielo a esa distancia. */
    fun inkFade(distance: Float): Float = haze * distance

    private companion object {
        fun sky(vararg rgb: Long) = rgb.map { Color(it) }

        // El texto de la cabecera es blanco: ninguno puede ser claro donde va.
        val DAY_SKY = sky(0xFF2580AB, 0xFF2F8DB0, 0xFF489CAB)
        val DAY_GREY = sky(0xFF3B6C87, 0xFF477B92, 0xFF5E929F)
        val SUNRISE_SKY = sky(0xFF4B4787, 0xFFA3567F, 0xFFEA775C)
        val SUNRISE_GREY = sky(0xFF4D4A72, 0xFF7C5878, 0xFFB07070)
        val SUNSET_SKY = sky(0xFF56326E, 0xFFB9425C, 0xFFF0663A)
        val SUNSET_GREY = sky(0xFF4C3960, 0xFF864A62, 0xFFB96358)
        val NIGHT_SKY = sky(0xFF131B3C, 0xFF1D2D5A, 0xFF335080)
        const val DUST_HAZE = 0.22f
        val DUST_SKY = sky(0xFF8C7352, 0xFF97794F, 0xFFA8824F)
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
