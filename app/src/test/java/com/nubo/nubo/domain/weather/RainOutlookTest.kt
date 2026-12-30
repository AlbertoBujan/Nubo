package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.RainStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class RainOutlookTest {

    private val ten: ZonedDateTime = ZonedDateTime.of(2027, 1, 10, 10, 0, 0, 0, ZoneId.of("Europe/Madrid"))

    private fun at(minutes: Long): Instant = ten.plusMinutes(minutes).toInstant()

    /** Cuartos de hora desde las 10:00: el primero va de 10:00 a 10:15. */
    private fun steps(vararg mm: Double, snow: Boolean = false) =
        mm.mapIndexed { i, water -> RainStep(at(15L * (i + 1)), water, snow) }

    private fun dryThen(quarters: Int, mm: Double = 0.4) =
        steps(*DoubleArray(16) { if (it < quarters) 0.0 else mm })

    private fun wetThen(quarters: Int) = steps(*DoubleArray(16) { if (it < quarters) 0.4 else 0.0 })

    /** Horas desde las 10:00: la segunda, las 11:00, lleva lo caído de 10:00 a 11:00. */
    private fun hours(vararg mm: Double?, probability: Int? = 80, code: String = "61") =
        mm.mapIndexed { i, water ->
            HourlyForecast(
                dateTime = ten.plusHours(i.toLong()), temperature = 10, skyStateCode = code,
                precipitationProbability = probability, humidity = null, windSpeed = null,
                windDirection = null, windDirectionDegrees = null, dewPoint = null, precipitation = water,
            )
        }

    private fun quarters(steps: List<RainStep>, minute: Long = 0, wetNow: Boolean = false) =
        rainOutlook(steps, emptyList(), at(minute), wetNow)

    private fun hourly(hours: List<HourlyForecast>, minute: Long = 0, wetNow: Boolean = false) =
        rainOutlook(emptyList(), hours, at(minute), wetNow)

    // ── Con cuartos de hora ─────────────────────────────────────────────────

    @Test
    fun `dice cuanto falta para que empiece`() {
        assertEquals(RainOutlook.StartsIn(30, false), quarters(dryThen(2)))
        assertEquals(RainOutlook.StartsIn(15, false), quarters(dryThen(2), minute = 12))
        assertEquals(RainOutlook.StartsIn(0, false), quarters(dryThen(2), minute = 28))
    }

    @Test
    fun `desde la hora se redondea a medias horas`() {
        assertEquals(RainOutlook.StartsIn(60, false), quarters(dryThen(4)))
        assertEquals(RainOutlook.StartsIn(90, false), quarters(dryThen(6)))
        assertEquals(RainOutlook.StartsIn(60, false), quarters(dryThen(4), minute = 5))
        assertEquals(RainOutlook.StartsIn(120, false), quarters(dryThen(7)))
    }

    @Test
    fun `mas alla de dos horas o con menos de una decima no se avisa`() {
        assertNull(quarters(dryThen(8)))
        assertNull(quarters(dryThen(2, mm = 0.09)))
        assertEquals(RainOutlook.StartsIn(30, false), quarters(dryThen(2, mm = 0.1)))
    }

    @Test
    fun `dice cuando para si la cabecera tambien ve llover`() {
        assertEquals(RainOutlook.StopsIn(45, false), quarters(wetThen(3), wetNow = true))
        assertEquals(RainOutlook.StopsIn(15, false), quarters(wetThen(3), minute = 44, wetNow = true))
        assertNull(quarters(wetThen(12), wetNow = true))
    }

    @Test
    fun `una pausa de un cuarto de hora no es que pare`() {
        val pause = steps(*DoubleArray(16) { if (it == 1 || it >= 5) 0.0 else 0.4 })
        assertEquals(RainOutlook.StopsIn(90, false), quarters(pause, wetNow = true))
    }

    @Test
    fun `si la cabecera y el dato no concuerdan se calla`() {
        assertNull(quarters(dryThen(2), wetNow = true))
        assertNull(quarters(wetThen(3), wetNow = false))
    }

    @Test
    fun `la nieve se distingue`() {
        val snow = steps(*DoubleArray(16) { if (it < 2) 0.0 else 0.4 }, snow = true)
        assertEquals(RainOutlook.StartsIn(30, true), quarters(snow))
    }

    // ── Qué dato manda ──────────────────────────────────────────────────────

    @Test
    fun `los cuartos de hora mandan aunque las horas digan lluvia`() {
        assertNull(rainOutlook(steps(*DoubleArray(16)), hours(0.0, 0.0, 2.0, 2.0), at(0), false))
    }

    @Test
    fun `si no cubren las dos horas valen las horas`() {
        val hours = hours(0.0, 0.0, 2.0, 2.0)
        val expected = RainOutlook.StartsAt(ten.plusHours(1), false)
        val full = steps(*DoubleArray(16))

        assertEquals("agotados", expected, rainOutlook(full.take(7), hours, at(0), false))
        assertEquals("con un hueco", expected, rainOutlook(full - full[3], hours, at(0), false))
        assertEquals("sin el actual", expected, rainOutlook(full.drop(1), hours, at(0), false))
        assertNull("justos", rainOutlook(full.take(8), hours, at(0), false))
    }

    // ── Con horas ───────────────────────────────────────────────────────────

    @Test
    fun `la lluvia de una hora ha caido en la anterior`() {
        assertEquals(RainOutlook.StartsAt(ten.plusHours(1), false), hourly(hours(0.0, 0.0, 1.0, 1.0)))
        assertEquals(RainOutlook.StopsAt(ten.plusHours(1), false), hourly(hours(1.0, 1.0, 0.0), wetNow = true))
    }

    @Test
    fun `si es la hora en curso solo se sabe antes de cuando`() {
        assertEquals(RainOutlook.StartsBefore(ten.plusHours(1), false), hourly(hours(0.0, 1.0, 1.0), minute = 20))
    }

    @Test
    fun `una hora poco probable, lejana o sin dato no avisa`() {
        assertNull(hourly(hours(0.0, 0.0, 1.0, probability = 49)))
        assertNull(hourly(hours(0.0, 0.0, 1.0, probability = null)))
        assertNull(hourly(hours(0.0, 0.0, 0.0, 1.0)))
        assertNull(hourly(hours(null, null, null)))
        assertNull(hourly(emptyList()))
        // Que falte el dato no es que pare.
        assertNull(hourly(hours(1.0, 1.0, null, 0.0), wetNow = true))
    }

    @Test
    fun `con horas la nieve sale del codigo`() {
        assertEquals(RainOutlook.StartsAt(ten.plusHours(1), true), hourly(hours(0.0, 0.0, 1.0, code = "73n")))
    }

    @Test
    fun `el cambio de hora no descuadra lo que falta`() {
        // La madrugada del 28 de marzo de 2027 se pasa de las 2:00 a las 3:00.
        val before = ZonedDateTime.of(2027, 3, 28, 1, 30, 0, 0, ZoneId.of("Europe/Madrid"))
        val steps = (1..12).map {
            RainStep(before.toInstant().plus(Duration.ofMinutes(15L * it)), if (it > 3) 1.0 else 0.0)
        }
        assertEquals(RainOutlook.StartsIn(45, false), rainOutlook(steps, emptyList(), before.toInstant(), false))
    }
}
