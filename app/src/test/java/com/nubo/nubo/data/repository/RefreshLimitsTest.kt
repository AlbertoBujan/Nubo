package com.nubo.nubo.data.repository

import com.nubo.nubo.data.location.LocationService
import com.nubo.nubo.data.remote.AemetFixtures
import com.nubo.nubo.data.remote.AemetZoneService
import com.nubo.nubo.data.remote.AirQualityApi
import com.nubo.nubo.data.remote.EnsembleApi
import com.nubo.nubo.data.remote.AlertService
import com.nubo.nubo.data.remote.GeocodingApi
import com.nubo.nubo.data.remote.HttpClient
import com.nubo.nubo.data.remote.MeteoAlarmService
import com.nubo.nubo.data.remote.MeteoAlarmZones
import com.nubo.nubo.data.remote.OpenMeteoApi
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.remote.ReverseGeocodingApi
import com.nubo.nubo.data.remote.catchAllClient
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Qué se pide a AEMET en un refresco y cuánto se le espera.
 *
 * Un servidor de mentira hace de AEMET y de Open-Meteo: cualquier petición
 * acaba en él, y apunta las rutas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RefreshLimitsTest {

    private val paths = CopyOnWriteArrayList<String>()
    private val silent = CopyOnWriteArrayList<String>()
    private val remembered = CopyOnWriteArrayList<Pair<String, String>>()
    private lateinit var server: MockWebServer
    private lateinit var http: HttpClient

    @Before
    fun arrancaServidor() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                paths += path
                return when {
                    silent.any { it in path } ->
                        MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
                    path.endsWith("_RSS.xml") -> body(AemetFixtures.galiciaRss)
                    // Los de Madrid: sin avisos, sea cual sea el día en que corra el test.
                    path.endsWith(".tar.gz") -> body(AemetFixtures.madrid)
                    path.endsWith("/forecast") -> MockResponse().setBody(
                        """
                        {"hourly":{"time":["2099-01-01T00:00"],"temperature_2m":[11]},
                         "daily":{"time":["2099-01-01"],"temperature_2m_max":[12]}}
                        """,
                    )
                    else -> MockResponse().setBody("{}")
                }
            }

            private fun body(bytes: ByteArray) = MockResponse().setBody(Buffer().write(bytes))
        }
        server.start()

        http = server.catchAllClient()
    }

    @After
    fun paraServidor() {
        server.shutdown()
    }

    private var municipiosRead = 0

    private val locations by lazy {
        LocationRepositoryImpl(
            geocoding = GeocodingApi(http),
            reverseGeocoding = ReverseGeocodingApi(http),
            zoneService = AemetZoneService {
                municipiosRead++
                File("src/main/assets/${AemetZoneService.ASSET}").inputStream()
            },
            locationService = LocationService(RuntimeEnvironment.getApplication()),
            rememberZone = { id, zone -> remembered += id to zone },
        )
    }

    private fun alerts(limitMillis: Long = 20_000) =
        AlertRepositoryImpl(
            locations,
            AlertService(http),
            MeteoAlarmService(http, MeteoAlarmZones { error("no se usa") }),
            limitMillis,
        )

    private fun city(id: String, zone: String?) = SavedLocation(
        locationId = id,
        nombre = id,
        lat = 43.3713,
        lon = -8.3960,
        timeZone = "Europe/Madrid",
        countryCode = "ES",
        zonaAviso = zone,
    )

    @Test
    fun `una ciudad con zona conocida no lee los municipios`() = runBlocking {
        val result = alerts().getAlerts(city("om:1", "711501"))

        assertEquals(AlertsResult.Fetched(emptyList()), result)
        assertEquals(0, municipiosRead)
    }

    @Test
    fun `la zona recien resuelta se recuerda`() = runBlocking {
        alerts().getAlerts(city("om:1", null))

        assertEquals(listOf("om:1" to "711501"), remembered.toList())
    }

    @Test
    fun `una ciudad guardada con su codigo INE se completa y recibe sus avisos sin mas red`() = runBlocking {
        // Adeje: en Canarias la zona no lleva los dígitos de provincia del INE.
        val legacy = SavedLocation(locationId = "38001", nombre = "Adeje")

        val completed = locations.resolveLegacy(legacy)!!

        assertEquals(28.12, completed.lat!!, 0.01)
        assertEquals(-16.72, completed.lon!!, 0.01)
        assertEquals("Atlantic/Canary", completed.timeZone)
        assertEquals("659603", locations.zonaAvisoFor(completed))
        assertEquals(listOf("38001" to "659603"), remembered.toList())
        assertEquals(1, municipiosRead)
        assertTrue(paths.isEmpty())
    }

    @Test
    fun `varias ciudades de la misma area piden sus avisos una vez`() = runBlocking {
        val repository = alerts()
        listOf("711501", "711503", "711504")
            .map { async { repository.getAlerts(city("om:$it", it)) } }
            .awaitAll()
        // Y también si llegan después, como en la tarea de fondo.
        repository.getAlerts(city("om:9", "711502"))

        assertEquals(1, paths.count { it.endsWith("CAP_AFAC71_RSS.xml") })
        assertEquals(1, paths.count { it.endsWith("_AFAC71.tar.gz") })
        assertEquals(2, paths.size)
    }

    @Test
    fun `si AEMET no contesta se deja de esperar`() = runBlocking {
        silent += "/avisos/"

        val result = alerts(limitMillis = 300).getAlerts(city("om:1", "711501"))

        assertEquals(AlertsResult.Unavailable, result)
    }

    @Test
    fun `una prevision que no llega acaba en error de red`() {
        silent += "/forecast"
        val repository = WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), EnsembleApi(http), 300)

        val error = assertThrows(OpenMeteoException::class.java) {
            runBlocking { repository.getForecast(city("om:1", null)) }
        }
        assertEquals(ErrorReason.NETWORK, error.reason)
    }

    @Test
    fun `sin calidad del aire la prevision llega igual`() = runBlocking {
        silent += "/air-quality"
        val repository = WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), EnsembleApi(http), 2_000)

        val result = repository.getForecast(city("om:1", null))

        assertTrue(result.airQuality.isEmpty())
    }

    @Test
    fun `sin el ensemble la prevision llega igual`() = runBlocking {
        silent += "/ensemble"
        val repository =
            WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), EnsembleApi(http), 20_000)

        // Bastante menos que el tope: la previsión ya está y no se queda esperando.
        val result = withTimeout(6_000) { repository.getForecast(city("om:1", null)) }

        assertEquals(1, result.daily.size)
        assertTrue(result.spread.isEmpty())
        assertEquals(null, result.spreadRawJson)
    }
}
