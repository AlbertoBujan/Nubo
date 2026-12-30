package com.nubo.nubo.data.repository

import com.nubo.nubo.data.remote.AirQualityApi
import com.nubo.nubo.data.remote.EnsembleApi
import com.nubo.nubo.data.remote.HttpClient
import com.nubo.nubo.data.remote.OpenMeteoApi
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.remote.catchAllClient
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Open-Meteo contesta un 200 al que le falta algo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PartialForecastTest {

    private var forecast = "{}"
    private var air = "{}"
    private var rain = MockResponse().setBody("{}")
    private lateinit var server: MockWebServer
    private lateinit var http: HttpClient

    @Before
    fun arrancaServidor() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.requestUrl!!.queryParameter("minutely_15") != null -> rain
                "air-quality" in request.requestUrl!!.encodedPath -> MockResponse().setBody(air)
                else -> MockResponse().setBody(forecast)
            }
        }
        server.start()
        http = server.catchAllClient()
    }

    @After
    fun paraServidor() {
        server.shutdown()
    }

    private fun ask() = runBlocking {
        WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), EnsembleApi(http)).getForecast(
            SavedLocation(locationId = "om:1", nombre = "A Coruña", lat = 43.37, lon = -8.4),
        )
    }

    @Test
    fun `una prevision sin horas, sin dias o sin temperaturas es ilegible`() {
        mapOf(
            "vacía" to "{}",
            "sin días" to """{$HOURLY}""",
            "sin horas" to """{$DAILY}""",
            "series vacías" to """{"hourly":{"time":[]},"daily":{"time":[]}}""",
            "horas sin temperatura" to """{"hourly":{"time":["2099-01-01T00:00"]},$DAILY}""",
            "horas a null" to
                """{"hourly":{"time":["2099-01-01T00:00"],"temperature_2m":[null]},$DAILY}""",
            "días sin temperatura" to """{$HOURLY,"daily":{"time":["2099-01-01"]}}""",
            "solo días pasados" to
                """{$HOURLY,"daily":{"time":["2020-01-01"],"temperature_2m_max":[12]}}""",
        ).forEach { (name, body) ->
            forecast = body
            val error = assertThrows(name, OpenMeteoException::class.java) { ask() }
            assertEquals(name, ErrorReason.UNREADABLE, error.reason)
        }
    }

    @Test
    fun `un hueco suelto no invalida la prevision`() {
        forecast = """
            {"hourly":{"time":["2099-01-01T00:00","2099-01-01T01:00"],"temperature_2m":[null,11]},
             "daily":{"time":["2099-01-01","2099-01-02"],"temperature_2m_max":[12,null]}}
        """
        val result = ask()

        assertEquals(listOf(null, 11), result.hourly.map { it.temperature })
        assertEquals(listOf(12, null), result.daily.map { it.tempMax })
    }

    @Test
    fun `una respuesta del aire sin datos cuenta como fallo del aire`() {
        forecast = """{$HOURLY,$DAILY}"""
        listOf("{}", """{"hourly":{"time":["2099-01-01T00:00"],"european_aqi":[null]}}""").forEach {
            air = it
            assertNull(it, ask().airQualityRawJson)
        }

        air = """{"hourly":{"time":["2099-01-01T00:00"],"european_aqi":[20]}}"""
        assertNotNull(ask().airQualityRawJson)
    }

    @Test
    fun `fuera de la zona del modelo de lluvia la prevision llega igual`() {
        forecast = """{$HOURLY,$DAILY}"""
        listOf(
            MockResponse().setResponseCode(400)
                .setBody("""{"reason":"No data is available for this location","error":true}"""),
            MockResponse()
                .setBody("""{"minutely_15":{"time":["2099-01-01T00:15"],"precipitation":[null]}}"""),
        ).forEach {
            rain = it
            val result = ask()
            assertEquals(1, result.hourly.size)
            assertEquals(emptyList<Any>(), result.rain)
            assertNull(result.rainRawJson)
        }

        rain = MockResponse()
            .setBody("""{"minutely_15":{"time":["2099-01-01T00:15"],"precipitation":[0.2]}}""")
        assertEquals(0.2, ask().rain.single().precipitation, 0.0)
        assertNotNull(ask().rainRawJson)
    }

    private companion object {
        const val HOURLY = """"hourly":{"time":["2099-01-01T00:00"],"temperature_2m":[11]}"""
        const val DAILY = """"daily":{"time":["2099-01-01"],"temperature_2m_max":[12],"temperature_2m_min":[9]}"""
    }
}
