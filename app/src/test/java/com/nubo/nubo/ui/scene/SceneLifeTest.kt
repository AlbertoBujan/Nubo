package com.nubo.nubo.ui.scene

import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.Month
import kotlin.math.abs

class SceneLifeTest {

    private fun life(
        time: String,
        place: Settlement = Settlement.VILLAGE,
        terrain: Terrain = Terrain.COAST,
        phase: SunPhase = SunPhase.NIGHT,
        weather: SceneWeather = SceneWeather.CLEAR,
        temperature: Int? = 15,
    ) = SceneLife.of(LocalDateTime.parse(time), Landscape(terrain, place), phase, weather, temperature, 43.0)

    @Test
    fun `de madrugada hay pocas luces y al anochecer muchas`() {
        val evening = life("2026-12-28T20:00").lights
        val late = life("2026-12-28T23:00").lights
        val small = life("2026-12-28T03:00").lights
        assertTrue("$evening > $late > $small", evening > late && late > small)
        assertTrue(small < 10)
        // La metrópolis no duerme del todo.
        assertTrue(life("2026-12-28T03:00", Settlement.METROPOLIS).lights > small)
    }

    @Test
    fun `en el pueblo la proporcion de luces se nota aunque haya ocho ventanas`() {
        val lamps = VILLAGE_LAMPS.flatMap { listOf(it.first, it.second) }
        fun lit(hour: Float) = lamps.count { it * 100 < lightsAt(hour, Settlement.VILLAGE) }
        // Ni a la hora de cenar parecen todas encendidas.
        assertEquals(4, lit(20f))
        assertEquals(3, lit(23f))
        assertEquals(1, lit(3f))
    }

    @Test
    fun `de dia no hay ventanas encendidas salvo que este muy oscuro`() {
        assertEquals(0, life("2026-06-28T12:00", phase = SunPhase.DAY).lights)
        assertTrue(life("2026-06-28T12:00", phase = SunPhase.DAY, weather = SceneWeather.RAIN).lights > 0)
    }

    @Test
    fun `las chimeneas echan humo a la hora de comer o con frio`() {
        assertEquals(0, smokeAt(17f, 20))
        assertTrue(smokeAt(14f, 20) > 0)
        assertTrue(smokeAt(21f, null) > 0)
        assertTrue(smokeAt(17f, 8) < smokeAt(17f, 3) && smokeAt(17f, 3) < smokeAt(17f, -2))
        assertTrue(smokeAt(4f, -2) < smokeAt(17f, -2))
        // Hay chimeneas hasta la ciudad pequeña.
        val smoky = Settlement.entries.filter { life("2026-12-28T14:00", it, temperature = -5).smoke > 0 }
        assertEquals(Settlement.entries.subList(1, 8), smoky)
        assertEquals(Settlement.TOWN, smoky.last())
    }

    @Test
    fun `cada hemisferio va en su estacion y el tropico en ninguna`() {
        assertEquals(Season.WINTER, Season.of(Month.DECEMBER, 43.0))
        assertEquals(Season.SUMMER, Season.of(Month.DECEMBER, -33.0))
        assertEquals(Season.SPRING, Season.of(Month.OCTOBER, -33.0))
        assertEquals(Season.AUTUMN, Season.of(Month.OCTOBER, 43.0))
        assertEquals(Season.NONE, Season.of(Month.OCTOBER, 4.6))
        assertEquals(Season.NONE, Season.of(Month.OCTOBER, null))
    }

    @Test
    fun `los fuegos son a medianoche de la ciudad y duran un rato`() {
        fun at(time: String) = isNewYear(LocalDateTime.parse(time))
        assertTrue(at("2027-01-01T00:00") && at("2027-01-01T00:19"))
        assertFalse(at("2026-12-31T23:59") || at("2027-01-01T00:20") || at("2027-01-01T12:05"))
    }
}

class SkyPositionTest {

    private val day = SkyPass(LocalDateTime.parse("2026-06-28T07:00"), LocalDateTime.parse("2026-06-28T21:00"))

    @Test
    fun `lo recorrido va de la salida a la puesta`() {
        assertEquals(0f, day.progressAt(day.rise)!!, 1e-4f)
        assertEquals(0.5f, day.progressAt(LocalDateTime.parse("2026-06-28T14:00"))!!, 1e-4f)
        assertEquals(1f, day.progressAt(day.set)!!, 1e-4f)
        assertNull(day.progressAt(day.set.plusMinutes(5)))
        assertTrue(day.progressAt(day.set.plusMinutes(5), margin = 30)!! > 1f)
    }

    @Test
    fun `sale por la izquierda y se pone por la derecha, y al reves en el sur`() {
        assertTrue(skySpot(0.1f).x < 0.5f && skySpot(0.9f).x > 0.5f)
        assertTrue(skySpot(0.1f, mirrored = true).x > 0.5f && skySpot(0.9f, mirrored = true).x < 0.5f)
        // Más alto a media mañana que recién salido.
        assertTrue(skySpot(0.4f).y < skySpot(0.02f).y)
    }

    @Test
    fun `nunca pasa por detras del texto y solo salta a mediodia, a la misma altura`() {
        for (step in 1..1000) {
            val a = skySpot((step - 1) / 1000f)
            val b = skySpot(step / 1000f)
            assertTrue("tras el texto en $step", abs(b.x - 0.5f) > 0.2f)
            assertTrue("sube o baja de golpe en $step", abs(a.y - b.y) < 4f)
            val jumps = abs(a.x - b.x) > 0.01f
            assertEquals("salto en $step", step == 501, jumps)
        }
    }
}
