package com.nubo.nubo.data.repository

import com.nubo.nubo.data.location.LocationService
import com.nubo.nubo.data.remote.AemetApi
import com.nubo.nubo.data.remote.AemetZoneService
import com.nubo.nubo.data.remote.AirQualityApi
import com.nubo.nubo.data.remote.AlertService
import com.nubo.nubo.data.remote.GeocodingApi
import com.nubo.nubo.data.remote.HttpClient
import com.nubo.nubo.data.remote.MeteoAlarmService
import com.nubo.nubo.data.remote.MeteoAlarmZones
import com.nubo.nubo.data.remote.OpenMeteoApi
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.remote.ReverseGeocodingApi
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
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
                    path.startsWith("/datos/maestro") -> MockResponse().setBody(MAESTRO)
                    path.startsWith("/datos/") -> MockResponse().setBody("")
                    "maestro" in path -> datos("maestro")
                    else -> datos("avisos")
                }
            }

            private fun datos(what: String) =
                MockResponse().setBody("""{"datos":"https://aemet.test/datos/$what"}""")
        }
        server.start()

        val target = server.url("/")
        http = HttpClient(
            client = OkHttpClient.Builder().addInterceptor { chain ->
                val url = chain.request().url.newBuilder()
                    .scheme("http").host(target.host).port(target.port).build()
                chain.proceed(chain.request().newBuilder().url(url).build())
            }.build(),
        )
    }

    @After
    fun paraServidor() {
        server.shutdown()
    }

    private val aemet by lazy { AemetApi(http) }

    private val locations by lazy {
        LocationRepositoryImpl(
            geocoding = GeocodingApi(http),
            reverseGeocoding = ReverseGeocodingApi(http),
            zoneService = AemetZoneService(aemet),
            locationService = LocationService(RuntimeEnvironment.getApplication()),
            rememberZone = { id, zone -> remembered += id to zone },
        )
    }

    private fun alerts(limitMillis: Long = 20_000) =
        AlertRepositoryImpl(
            locations,
            AlertService(aemet),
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
    fun `una ciudad con zona conocida no descarga el maestro`() = runBlocking {
        val result = alerts().getAlerts(city("om:1", "711501"))

        assertEquals(AlertsResult.Fetched(emptyList()), result)
        assertTrue(paths.none { "maestro" in it })
    }

    @Test
    fun `la zona recien resuelta se recuerda`() = runBlocking {
        alerts().getAlerts(city("om:1", null))

        assertEquals(listOf("om:1" to "711501"), remembered.toList())
    }

    @Test
    fun `varias ciudades de la misma area piden sus avisos una vez`() = runBlocking {
        val repository = alerts()
        listOf("711501", "711503", "711504")
            .map { async { repository.getAlerts(city("om:$it", it)) } }
            .awaitAll()
        // Y también si llegan después, como en la tarea de fondo.
        repository.getAlerts(city("om:9", "711502"))

        assertEquals(1, paths.count { it.endsWith("/area/71") })
    }

    @Test
    fun `si AEMET no contesta se deja de esperar`() = runBlocking {
        silent += "avisos_cap"

        val result = alerts(limitMillis = 300).getAlerts(city("om:1", "711501"))

        assertEquals(AlertsResult.Unavailable, result)
    }

    @Test
    fun `una prevision que no llega acaba en error de red`() {
        silent += "/forecast"
        val repository = WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), 300)

        val error = assertThrows(OpenMeteoException::class.java) {
            runBlocking { repository.getForecast(city("om:1", null)) }
        }
        assertEquals(ErrorReason.NETWORK, error.reason)
    }

    @Test
    fun `sin calidad del aire la prevision llega igual`() = runBlocking {
        silent += "/air-quality"
        val repository = WeatherRepositoryImpl(OpenMeteoApi(http), AirQualityApi(http), 2_000)

        val result = repository.getForecast(city("om:1", null))

        assertTrue(result.airQuality.isEmpty())
    }

    private companion object {
        const val MAESTRO =
            """[{"id":"id15030","latitud_dec":"43,3713","longitud_dec":"-8,3960","zona_comarcal":"711501"}]"""
    }
}
