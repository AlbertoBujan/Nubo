package com.nubo.nubo.domain.model

import java.util.Locale
import kotlin.math.roundToInt

/** En qué unidad se enseña la temperatura. */
enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
    ;

    /**
     * Pasa a esta unidad un valor que viene en grados Celsius.
     *
     * La predicción se pide **siempre** en unidades métricas y se convierte al
     * pintarla, no al descargarla. Así cambiar de unidad es inmediato y no
     * invalida lo que hay en caché: pedirlo en otra unidad obligaría a volver a
     * bajar todas las ciudades para ver el mismo dato escrito de otra forma.
     *
     * A cambio se convierte un valor ya redondeado, y eso puede desviar hasta
     * un grado Fahrenheit respecto a convertir el original. Es el precio de no
     * tocar la caché, y a la resolución a la que se enseña el tiempo no cambia
     * ninguna decisión.
     */
    fun fromCelsius(celsius: Int): Int = when (this) {
        CELSIUS -> celsius
        FAHRENHEIT -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
    }
}

/** En qué unidad se enseña la velocidad del viento. */
enum class SpeedUnit {
    KMH,
    MPH,
    ;

    fun fromKmh(kmh: Int): Int = when (this) {
        KMH -> kmh
        MPH -> (kmh * MILES_PER_KILOMETRE).roundToInt()
    }

    private companion object {
        const val MILES_PER_KILOMETRE = 0.621371
    }
}

/** En qué unidad se enseñan las distancias de la búsqueda. */
enum class DistanceUnit {
    KILOMETRES,
    MILES,
    ;

    fun fromKm(km: Double): Double = when (this) {
        KILOMETRES -> km
        MILES -> km * MILES_PER_KILOMETRE
    }

    private companion object {
        const val MILES_PER_KILOMETRE = 0.621371
    }
}

/** En qué unidad se enseña la cantidad de precipitación. */
enum class PrecipitationUnit {
    MILLIMETRES,
    INCHES,
    ;

    fun fromMm(mm: Double): Double = when (this) {
        MILLIMETRES -> mm
        INCHES -> mm / MM_PER_INCH
    }

    private companion object {
        const val MM_PER_INCH = 25.4
    }
}

/**
 * Cantidad de precipitación tal como se enseña, con el decimal del idioma del
 * teléfono.
 *
 * Los milímetros llevan un decimal hasta diez. Las pulgadas llevan siempre dos, porque un día de lluvia normal no llega a una.
 */
fun formatPrecipitation(
    mm: Double,
    unit: PrecipitationUnit = PrecipitationUnit.MILLIMETRES,
): String {
    val value = unit.fromMm(mm)
    val locale = Locale.getDefault()
    return when (unit) {
        PrecipitationUnit.MILLIMETRES -> when {
            mm <= 0.0 -> "0 mm"
            value >= 9.95 -> "${value.roundToInt()} mm"
            else -> "%.1f mm".format(locale, value)
        }

        PrecipitationUnit.INCHES -> when {
            mm <= 0.0 -> "0 in"
            // Una décima de milímetro redondearía a cero, y ha llovido.
            value < 0.01 -> "<%.2f in".format(locale, 0.01)
            else -> "%.2f in".format(locale, value)
        }
    }
}

/** Las unidades elegidas, que viajan juntas por la interfaz. */
data class Units(
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS,
    val speed: SpeedUnit = SpeedUnit.KMH,
    val distance: DistanceUnit = DistanceUnit.KILOMETRES,
    val precipitation: PrecipitationUnit = PrecipitationUnit.MILLIMETRES,
) {
    fun temperature(celsius: Int): Int = temperature.fromCelsius(celsius)

    fun speed(kmh: Int): Int = speed.fromKmh(kmh)

    fun precipitation(mm: Double): String = formatPrecipitation(mm, precipitation)
}
