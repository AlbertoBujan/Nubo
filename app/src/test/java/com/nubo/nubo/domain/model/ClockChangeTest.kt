package com.nubo.nubo.domain.model

import com.nubo.nubo.ui.weather.CityWeather
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Previsiones que cruzan un cambio de hora.
 *
 * Open-Meteo aplica a toda la respuesta el desfase que rige al pedirla, así que
 * las horas posteriores al cambio no son las del reloj de allí.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClockChangeTest {

    /** Pedida el 27 de marzo de 2027, en horario de invierno. Se adelanta el 28 a las 2. */
    private val march = response(LocalDate.of(2027, 3, 27), offsetSeconds = 3600)

    /** Pedida el 30 de octubre de 2027, en horario de verano. Se atrasa el 31 a las 3. */
    private val october = response(LocalDate.of(2027, 10, 30), offsetSeconds = 7200)

    private fun localHours(json: JSONObject, now: String) =
        HourlyForecast.fromOpenMeteoJson(json, Instant.parse(now)).map { it.dateTime.toLocalDateTime().toString() }

    @Test
    fun `en marzo se salta la hora que no existe`() {
        assertEquals(
            listOf("2027-03-28T00:00", "2027-03-28T01:00", "2027-03-28T03:00", "2027-03-28T04:00"),
            localHours(march, "2027-03-27T23:30:00Z").take(4),
        )
    }

    @Test
    fun `en octubre se repite la hora que se vive dos veces`() {
        assertEquals(
            listOf("2027-10-31T01:00", "2027-10-31T02:00", "2027-10-31T02:00", "2027-10-31T03:00"),
            localHours(october, "2027-10-30T23:30:00Z").take(4),
        )
    }

    @Test
    fun `Ahora es la hora en curso despues del cambio`() {
        // La temperatura de cada hora es su posición en la respuesta.
        assertEquals(30, temperatureAt(march, "2027-03-28T05:00:00Z"))
        assertEquals(LocalDateTime.of(2027, 3, 28, 7, 0), hourAt(march, "2027-03-28T05:00:00Z"))

        assertEquals(32, temperatureAt(october, "2027-10-31T06:00:00Z"))
        assertEquals(LocalDateTime.of(2027, 10, 31, 7, 0), hourAt(october, "2027-10-31T06:00:00Z"))
    }

    @Test
    fun `las dos horas repetidas de octubre no se confunden`() {
        assertEquals(26, temperatureAt(october, "2027-10-31T00:00:00Z"))
        assertEquals(27, temperatureAt(october, "2027-10-31T01:00:00Z"))
    }

    @Test
    fun `la calidad del aire tambien se corrige`() {
        val air = AirQualityForecast.fromOpenMeteoJson(march)
        assertEquals(LocalDateTime.of(2027, 3, 28, 7, 0), air[30].dateTime.toLocalDateTime())
    }

    @Test
    fun `los dias conservan su fecha y agrupan sus horas de verdad`() {
        listOf(march to LocalDate.of(2027, 3, 27), october to LocalDate.of(2027, 10, 30)).forEach { (json, first) ->
            assertEquals((0L..2L).map { first.plusDays(it) }, DailyForecast.fromOpenMeteoJson(json).map { it.date })
        }

        // Nieve en las tres últimas horas del 29 según la respuesta: allí la última
        // es ya del 30, y con dos horas de nieve no basta para definir el día.
        val codes = march.getJSONObject("hourly").getJSONArray("weather_code")
        (69..71).forEach { codes.put(it, 73) }
        assertEquals("0", DailyForecast.fromOpenMeteoJson(march)[2].skyStateCode)
    }

    private fun city(json: JSONObject, now: String) = CityWeather(
        locationId = "x",
        name = "Madrid",
        timeZone = "Europe/Madrid",
        hourly = HourlyForecast.fromOpenMeteoJson(json, Instant.parse(now)),
        now = Instant.parse(now),
    )

    private fun temperatureAt(json: JSONObject, now: String) = city(json, now).currentTemperature

    private fun hourAt(json: JSONObject, now: String) = city(json, now).let { city ->
        city.hourly.first { it.temperature == city.currentTemperature }.dateTime.toLocalDateTime()
    }

    /** Tres días con la forma de Open-Meteo: horas seguidas, sin saltos ni repeticiones. */
    private fun response(first: LocalDate, offsetSeconds: Int): JSONObject {
        fun hourly(value: (Int) -> Any) = JSONArray((0 until 72).map(value))
        fun daily(value: Any) = JSONArray(List(3) { value })
        return JSONObject()
            .put("timezone", "Europe/Madrid")
            .put("utc_offset_seconds", offsetSeconds)
            .put(
                "hourly",
                JSONObject()
                    .put("time", hourly { first.atStartOfDay().plusHours(it.toLong()).toString() })
                    .put("temperature_2m", hourly { it })
                    .put("european_aqi", hourly { it })
                    .put("weather_code", hourly { 0 }),
            )
            .put(
                "daily",
                JSONObject()
                    .put("time", JSONArray((0L..2L).map { first.plusDays(it).toString() }))
                    .put("weather_code", daily(0))
                    .put("temperature_2m_max", daily(20))
                    .put("temperature_2m_min", daily(10)),
            )
    }
}
