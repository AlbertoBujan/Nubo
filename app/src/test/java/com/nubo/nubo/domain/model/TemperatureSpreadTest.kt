package com.nubo.nubo.domain.model

import com.nubo.nubo.ui.components.rangeFade
import com.nubo.nubo.ui.components.uncertainRange
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TemperatureSpreadTest {

    /** Once cálculos de un grado en un grado: el 80 % central va de 1 a 9. */
    private val wide = (0..10).map { it.toDouble() }

    @Test
    fun `se queda con el 80 por ciento central`() {
        assertEquals(TemperatureSpread(-4.0, 4.0), TemperatureSpread.of(wide.shuffled()))
    }

    @Test
    fun `un ensemble corrido varios grados da el mismo desvio`() {
        assertEquals(TemperatureSpread.of(wide), TemperatureSpread.of(wide.map { it - 8 }))
    }

    @Test
    fun `el rango incluye siempre la temperatura prevista`() {
        val lopsided = TemperatureSpread.of(List(9) { 10.0 } + listOf(16.0, 18.0))!!
        assertTrue(10 in lopsided.around(10))
        assertEquals(16..24, TemperatureSpread(-4.0, 4.0).around(20))
    }

    @Test
    fun `con pocos calculos no se dice nada`() {
        assertNull(TemperatureSpread.of(listOf(1.0, 20.0)))
    }

    @Test
    fun `solo es incierto a partir de cuatro grados`() {
        assertFalse(TemperatureSpread(-1.9, 2.0).isUncertain)
        assertTrue(TemperatureSpread(-2.0, 2.0).isUncertain)
        assertNull(uncertainRange(15, TemperatureSpread(-1.0, 1.0)))
        assertNull(uncertainRange(null, TemperatureSpread(-4.0, 4.0)))
        assertNull(uncertainRange(15, null))
    }

    @Test
    fun `la barra se difumina sin que los extremos se pisen`() {
        assertEquals(0f, rangeFade(null, 10))
        assertEquals(0f, rangeFade(TemperatureSpread(-1.0, 1.0), 10))
        assertEquals(0.4f, rangeFade(TemperatureSpread(-2.0, 2.0), 10), 0.001f)
        assertEquals(0.3f, rangeFade(TemperatureSpread(-2.0, 2.0), 40))
        assertEquals(0.5f, rangeFade(TemperatureSpread(-9.0, 9.0), 0))
    }

    @Test
    fun `lee una serie por calculo y separa maxima y minima`() {
        val daily = JSONObject().put("time", JSONArray(listOf("2026-12-29", "2026-12-30")))
        wide.forEachIndexed { i, value ->
            val suffix = if (i == 0) "" else "_member%02d".format(i)
            daily.put("temperature_2m_max$suffix", JSONArray().put(value).put(JSONObject.NULL))
            daily.put("temperature_2m_min$suffix", JSONArray().put(3.0).put(JSONObject.NULL))
        }

        // El segundo día viene vacío y se descarta.
        assertEquals(
            listOf(
                DailySpread(
                    LocalDate.of(2026, 12, 29),
                    max = TemperatureSpread(-4.0, 4.0),
                    min = TemperatureSpread(0.0, 0.0),
                ),
            ),
            DailySpread.fromOpenMeteoJson(JSONObject().put("daily", daily)),
        )
    }

    @Test
    fun `sin bloque diario no hay nada`() {
        assertTrue(DailySpread.fromOpenMeteoJson(JSONObject()).isEmpty())
    }
}
