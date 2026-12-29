package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class AlertTimingTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun timing(now: String, onset: String?, expires: String?) = alertTiming(
        WeatherAlert(
            "amarillo", "", "", "", "", "",
            onset?.let(LocalDateTime::parse), expires?.let(LocalDateTime::parse), "",
        ),
        LocalDateTime.parse(now).atZone(madrid),
    )

    private fun startsIn(amount: Int, unit: ChronoUnit) = AlertTiming.StartsIn(amount, unit)

    @Test
    fun `antes de empezar dice cuanto falta`() {
        val end = "2026-12-31T21:00"
        assertEquals(startsIn(1, ChronoUnit.MINUTES), timing("2026-12-29T17:59:30", "2026-12-29T18:00", end))
        assertEquals(startsIn(45, ChronoUnit.MINUTES), timing("2026-12-29T17:15", "2026-12-29T18:00", end))
        assertEquals(startsIn(3, ChronoUnit.HOURS), timing("2026-12-29T15:10", "2026-12-29T18:00", end))
        assertEquals(startsIn(2, ChronoUnit.DAYS), timing("2026-12-29T15:00", "2026-12-31T18:00", end))
    }

    @Test
    fun `empezado dice cuando acaba`() {
        val end = LocalDateTime.parse("2026-12-30T21:00")
        assertEquals(AlertTiming.EndsAt(end, 0), timing("2026-12-30T12:00", "2026-12-30T12:00", "$end"))
        assertEquals(AlertTiming.EndsAt(end, 1), timing("2026-12-29T23:59", null, "$end"))
        assertEquals(AlertTiming.EndsAt(end, 2), timing("2026-12-28T10:00", "2026-12-28T00:00", "$end"))
    }

    @Test
    fun `sin horas o ya acabado no dice nada`() {
        assertNull(timing("2026-12-29T12:00", null, null))
        assertNull(timing("2026-12-29T12:00", "2026-12-29T00:00", null))
        assertNull(timing("2026-12-29T12:00", "2026-12-29T00:00", "2026-12-29T11:00"))
    }

    @Test
    fun `la noche del cambio de hora cuenta las horas que pasan de verdad`() {
        // El 28 de marzo de 2027, de las 2:00 se pasa a las 3:00.
        assertEquals(
            startsIn(4, ChronoUnit.HOURS),
            timing("2027-03-28T00:00", "2027-03-28T05:00", "2027-03-28T10:00"),
        )
        // Y el 25 de octubre de 2026 tuvo 25: nada de «en 0 días».
        assertEquals(
            startsIn(25, ChronoUnit.HOURS),
            timing("2026-10-25T00:00", "2026-10-25T23:30", "2026-10-26T10:00"),
        )
    }
}
