package com.nubo.nubo.ui.weather

import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.DailySpread
import com.nubo.nubo.domain.model.TemperatureSpread
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Lo incierto que era un día visto desde lejos no se aplica cuando ya está encima. */
class CurrentSpreadTest {

    private val today = LocalDate.of(2026, 12, 29)

    private fun daysUsed(askedOn: LocalDate): Int {
        val wide = TemperatureSpread(-4.0, 4.0)
        return CityWeather(
            locationId = "om:1",
            name = "Madrid",
            daily = listOf(DailyForecast(today, 15, 3, "0", 0)),
            spread = List(7) { DailySpread(askedOn.plusDays(it.toLong()), wide, wide) },
        ).currentSpread.size
    }

    @Test
    fun `vale la del dia y la de la vispera`() {
        assertEquals(7, daysUsed(today))
        assertEquals(7, daysUsed(today.minusDays(1)))
    }

    @Test
    fun `una mas antigua se descarta`() {
        assertEquals(0, daysUsed(today.minusDays(2)))
    }
}
