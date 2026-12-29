package com.nubo.nubo.ui.weather

import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.DailySpread
import com.nubo.nubo.domain.model.TemperatureSpread
import com.nubo.nubo.ui.components.isSimilar
import com.nubo.nubo.ui.components.rangePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** La previsión trae también ayer, solo para compararlo con hoy. */
class YesterdayTest {

    private val today = LocalDate.of(2026, 12, 29)

    private fun day(offset: Long, max: Int?) = DailyForecast(today.plusDays(offset), max, 5, "0", 0)

    private fun city(vararg days: DailyForecast, now: String = "2026-12-29T12:00:00Z", zone: String = "Europe/Madrid") =
        CityWeather("om:1", "A Coruña", daily = days.toList(), timeZone = zone, now = Instant.parse(now))

    @Test
    fun `ayer no sale en los proximos dias ni en el rango de hoy`() {
        val city = city(day(-1, 17), day(0, 13), day(1, 12))
        assertEquals(listOf(today, today.plusDays(1)), city.upcomingDays.map { it.date })
        assertEquals(13 to 5, city.todayRange)
    }

    @Test
    fun `se comparan las maximas de hoy y de ayer`() {
        assertEquals(13 to 17, city(day(-1, 17), day(0, 13)).maxTodayAndYesterday)
    }

    @Test
    fun `sin ayer o sin su maxima no hay comparacion`() {
        assertNull(city(day(0, 13), day(1, 12)).maxTodayAndYesterday)
        assertNull(city(day(-1, null), day(0, 13)).maxTodayAndYesterday)
    }

    @Test
    fun `al pasar la medianoche de la ciudad, hoy pasa a ser ayer`() {
        val days = arrayOf(day(-1, 17), day(0, 13), day(1, 10))
        // En Madrid ya es día 30; en Nueva York, todavía 29.
        assertEquals(10 to 13, city(*days, now = "2026-12-29T23:30:00Z").maxTodayAndYesterday)
        assertEquals(13 to 17, city(*days, now = "2026-12-29T23:30:00Z", zone = "America/New_York").maxTodayAndYesterday)
    }

    @Test
    fun `con todos los dias pasados se ensenan los que haya`() {
        assertEquals(2, city(day(-9, 17), day(-8, 13)).upcomingDays.size)
    }

    @Test
    fun `que venga ayer no alarga la vida de lo incierto`() {
        val wide = TemperatureSpread(-4.0, 4.0)
        fun used(askedOn: LocalDate) = city(day(-1, 17), day(0, 13))
            .copy(
                lastUpdated = Instant.parse("2026-12-29T10:00:00Z"),
                spread = List(7) { DailySpread(askedOn.plusDays(it.toLong()), wide, wide) },
            ).currentSpread.size
        assertEquals(7, used(today.minusDays(1)))
        assertEquals(0, used(today.minusDays(2)))
    }

    @Test
    fun `un grado de diferencia es parecido`() {
        assertTrue(isSimilar(13, 12))
        assertTrue(isSimilar(12, 13))
        assertFalse(isSimilar(13, 15))
    }

    @Test
    fun `el punto no se sale de la barra`() {
        assertEquals(0.5f, rangePosition(11, 9, 13), 0f)
        assertEquals(0f, rangePosition(7, 9, 13), 0f)
        assertEquals(1f, rangePosition(15, 9, 13), 0f)
        assertEquals(0.5f, rangePosition(9, 9, 9), 0f)
    }
}
