package com.nubo.nubo.domain.model

import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt

/**
 * Cuánto puede desviarse una temperatura prevista, en grados Celsius.
 *
 * Son **desvíos y no temperaturas** a propósito: el ensemble usa una malla más
 * gruesa que la predicción y en la montaña sale varios grados corrido. Lo que
 * vale de él es la separación entre sus cálculos, no la cifra.
 */
data class TemperatureSpread(
    /** Hacia abajo; cero o negativo. */
    val below: Double,
    /** Hacia arriba; cero o positivo. */
    val above: Double,
) {
    val width: Double get() = above - below

    val isUncertain: Boolean get() = width >= UNCERTAIN_WIDTH

    /** Entre qué valores puede quedar una temperatura prevista de [celsius]. */
    fun around(celsius: Int): IntRange =
        (celsius + below).roundToInt()..(celsius + above).roundToInt()

    companion object {
        /** Dos grados arriba o abajo es el error normal de una previsión buena. */
        const val UNCERTAIN_WIDTH = 4.0

        /** Con menos cálculos los percentiles no dicen nada. */
        private const val MIN_MEMBERS = 10

        /**
         * De los valores que da cada cálculo del ensemble. Se queda con el 80 %
         * central: los extremos los marca un solo cálculo raro.
         */
        fun of(members: List<Double>): TemperatureSpread? {
            if (members.size < MIN_MEMBERS) return null
            val sorted = members.sorted()
            val median = sorted.percentile(0.5)
            return TemperatureSpread(
                below = sorted.percentile(0.1) - median,
                above = sorted.percentile(0.9) - median,
            )
        }

        private fun List<Double>.percentile(fraction: Double): Double {
            val position = (size - 1) * fraction
            val index = position.toInt()
            val next = minOf(index + 1, size - 1)
            return this[index] + (this[next] - this[index]) * (position - index)
        }
    }
}

/** Lo inciertas que son la máxima y la mínima de un día. */
data class DailySpread(
    val date: LocalDate,
    val max: TemperatureSpread?,
    val min: TemperatureSpread?,
) {
    companion object {

        /** Parsea el bloque `daily` del ensemble: una serie por cálculo y variable. */
        fun fromOpenMeteoJson(json: JSONObject): List<DailySpread> {
            val daily = json.optJSONObject("daily") ?: return emptyList()
            val time = daily.optJSONArray("time") ?: return emptyList()

            fun series(variable: String) = daily.keys().asSequence()
                .filter { it.startsWith(variable) }
                .mapNotNull { daily.optJSONArray(it) }
                .toList()

            val max = series("temperature_2m_max")
            val min = series("temperature_2m_min")

            return (0 until time.length()).mapNotNull { i ->
                val date = try {
                    LocalDate.parse(time.optString(i))
                } catch (_: DateTimeParseException) {
                    return@mapNotNull null
                }
                val spread = DailySpread(
                    date = date,
                    max = TemperatureSpread.of(max.mapNotNull { it.optDoubleOrNull(i) }),
                    min = TemperatureSpread.of(min.mapNotNull { it.optDoubleOrNull(i) }),
                )
                spread.takeIf { it.max != null || it.min != null }
            }
        }
    }
}
