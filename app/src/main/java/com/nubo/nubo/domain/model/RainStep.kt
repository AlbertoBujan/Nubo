package com.nubo.nubo.domain.model

import org.json.JSONObject
import java.time.Duration
import java.time.Instant

/** Lo que cae en el cuarto de hora que acaba en [end]. */
data class RainStep(
    val end: Instant,
    /** En mm; la nieve, en su equivalente en agua. */
    val precipitation: Double,
    /** Si es sobre todo nieve. */
    val snow: Boolean = false,
) {
    val start: Instant get() = end.minus(LENGTH)

    companion object {
        val LENGTH: Duration = Duration.ofMinutes(15)

        /** Milímetros de agua en un centímetro de nieve, según Open-Meteo. */
        private const val WATER_PER_SNOW_CM = 1 / 0.7

        /** Los cuartos de hora sin dato se descartan: no saberlo no es que no llueva. */
        fun fromOpenMeteoJson(json: JSONObject): List<RainStep> {
            val block = json.optJSONObject("minutely_15") ?: return emptyList()
            val time = block.optJSONArray("time") ?: return emptyList()
            val precipitation = block.optJSONArray("precipitation") ?: return emptyList()
            val snowfall = block.optJSONArray("snowfall")

            val clock = ResponseClock(json)
            return (0 until time.length()).mapNotNull { i ->
                val end = clock.at(time.optString(i))?.toInstant() ?: return@mapNotNull null
                val water = precipitation.optDoubleOrNull(i) ?: return@mapNotNull null
                val snowWater = (snowfall?.optDoubleOrNull(i) ?: 0.0) * WATER_PER_SNOW_CM
                RainStep(end, water, snow = snowWater > water / 2)
            }
        }
    }
}
