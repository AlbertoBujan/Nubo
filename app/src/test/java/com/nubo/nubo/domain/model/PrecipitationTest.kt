package com.nubo.nubo.domain.model

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrecipitationTest {

    private val previous = Locale.getDefault()

    @Before
    fun spanish() = Locale.setDefault(Locale.forLanguageTag("es-ES"))

    @After
    fun restore() = Locale.setDefault(previous)

    private val now = Instant.parse("2026-12-29T12:00:00Z")

    private fun payload(hourlyExtra: String = "", dailyExtra: String = "") = JSONObject(
        """
        {"timezone":"UTC",
         "hourly":{"time":["2026-12-29T12:00","2026-12-29T13:00"],
                   "temperature_2m":[10,11]$hourlyExtra},
         "daily":{"time":["2026-12-29"],"temperature_2m_max":[12]$dailyExtra}}
        """,
    )

    @Test
    fun `lee el agua de horas y dias y la racha del dia`() {
        val json = payload(
            ""","precipitation":[0.3,null]""",
            ""","precipitation_sum":[14.5],"wind_gusts_10m_max":[53.6]""",
        )
        val hours = HourlyForecast.fromOpenMeteoJson(json, now)
        val day = DailyForecast.fromOpenMeteoJson(json).single()

        assertEquals(listOf(0.3, null), hours.map { it.precipitation })
        assertEquals(14.5, day.precipitationSum!!, 0.0)
        assertEquals(54, day.windGustsMax)
    }

    @Test
    fun `una cache sin estos campos se sigue leyendo`() {
        val hours = HourlyForecast.fromOpenMeteoJson(payload(), now)
        val day = DailyForecast.fromOpenMeteoJson(payload()).single()

        assertEquals(listOf(10, 11), hours.map { it.temperature })
        assertNull(hours.first().precipitation)
        assertEquals(12, day.tempMax)
        assertNull(day.precipitationSum)
        assertNull(day.windGustsMax)
    }

    @Test
    fun `los milimetros llevan decimal hasta diez`() {
        assertEquals("0 mm", formatPrecipitation(0.0))
        assertEquals("0,3 mm", formatPrecipitation(0.3))
        assertEquals("9,9 mm", formatPrecipitation(9.9))
        assertEquals("10 mm", formatPrecipitation(9.96))
        assertEquals("15 mm", formatPrecipitation(14.5))
    }

    @Test
    fun `una pulgada son 25,4 milimetros`() {
        val inches = PrecipitationUnit.INCHES
        assertEquals("1,00 in", formatPrecipitation(25.4, inches))
        assertEquals("0,50 in", formatPrecipitation(12.7, inches))
        assertEquals("<0,01 in", formatPrecipitation(0.1, inches))
        assertEquals("0 in", formatPrecipitation(0.0, inches))
    }
}
