package com.nubo.nubo.ui.weather

import android.os.Looper
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.location.LocationException
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.model.CityError
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/** Los fallos de refresco, ubicación y búsqueda se cuentan, y una búsqueda cancelada no toca nada. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportedErrorsTest {

    private val storage = WeatherStorage(RuntimeEnvironment.getApplication())
    private val coruna = city("om:err-1", "A Coruña")
    private val tokyo = city("om:err-2", "Tokio")

    /** Ciudades cuya descarga falla. */
    private val failing = mutableSetOf<String>()
    private var position: () -> Coordinates = { Coordinates(43.3, -8.4) }
    private var place: () -> SavedLocation? = { null }
    private val searches = mutableMapOf<String, CompletableDeferred<List<SavedLocation>>>()

    private val messages = mutableListOf<UserMessage>()
    private val listener = CoroutineScope(Dispatchers.Main)
    private lateinit var vm: WeatherViewModel

    @After
    fun tearDown() {
        listener.cancel()
        vm.closeAndDrain(storage)
    }

    @Test
    fun `un refresco fallido se avisa y conserva los datos`() {
        open(coruna)
        failing += coruna.locationId
        refresh()

        assertEquals(listOf(UserMessage.RefreshFailed(NO_NETWORK)), messages)
        assertEquals(11, vm.uiState.value.cities.getValue(coruna.locationId).hourly.first().temperature)
    }

    @Test
    fun `el aviso se conserva hasta que se ha visto`() {
        open(coruna)
        failing += coruna.locationId
        refresh()

        val pending = vm.message.value!!
        vm.onMessageShown(UserMessage.LocationFailed(NO_NETWORK))
        assertEquals(pending, vm.message.value)
        vm.onMessageShown(pending)
        assertNull(vm.message.value)
    }

    @Test
    fun `si solo fallan algunas ciudades se dice cuales`() {
        open(coruna, tokyo)
        failing += tokyo.locationId
        refresh()

        assertEquals(listOf(UserMessage.RefreshFailed(NO_NETWORK, listOf("Tokio"))), messages)
    }

    @Test
    fun `un refresco que va bien no dice nada`() {
        open(coruna)
        refresh()

        assertEquals(emptyList<UserMessage>(), messages)
    }

    @Test
    fun `cada fallo de ubicacion tiene su mensaje, tambien sin ciudades`() {
        open()
        position = { throw LocationException(ErrorReason.LOCATION_DISABLED) }
        locate()
        position = { throw LocationException(ErrorReason.LOCATION_TIMEOUT) }
        locate()
        position = { Coordinates(43.3, -8.4) }
        place = { throw LocationException(ErrorReason.NETWORK) }
        locate()
        place = { null }
        locate()
        vm.onLocationDenied()
        waitUntil { messages.size == 5 }

        assertEquals(
            listOf(
                ErrorReason.LOCATION_DISABLED,
                ErrorReason.LOCATION_TIMEOUT,
                ErrorReason.NETWORK,
                ErrorReason.PLACE_UNKNOWN,
                ErrorReason.LOCATION_PERMISSION,
            ).map { UserMessage.LocationFailed(CityError(it)) },
            messages,
        )
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals(5, messages.map { it.text(resources) }.toSet().size)
    }

    @Test
    fun `un fallo de ubicacion no marca como fallida la ciudad que se ve`() {
        open(coruna)
        position = { throw LocationException(ErrorReason.LOCATION_TIMEOUT) }
        locate()
        waitUntil { messages.size == 1 }

        assertNull(vm.uiState.value.cities.getValue(coruna.locationId).error)
    }

    @Test
    fun `volver a ubicarse cerca no duplica la ciudad`() {
        open()
        fun here(lat: Double, name: String = "A Coruña") =
            city("geo:$lat,-8.40", name).copy(lat = lat)
        for (found in listOf(here(43.36), here(43.38), here(43.38, "Oleiros"), here(43.90))) {
            place = { found }
            locate()
        }

        assertEquals(
            listOf("geo:43.36,-8.40", "geo:43.38,-8.40", "geo:43.9,-8.40"),
            vm.uiState.value.locations.map { it.locationId },
        )
    }

    @Test
    fun `una busqueda cancelada no toca los resultados de la nueva`() {
        open()
        search("cor")
        search("coru")
        searches.getValue("coru").complete(listOf(coruna))
        waitUntil { found() == listOf(coruna) }

        // La vieja contesta después, vacía.
        searches.getValue("cor").complete(emptyList())
        repeat(20) { idle(); Thread.sleep(5) }
        assertEquals(listOf(coruna), found())
    }

    @Test
    fun `una busqueda cancelada que falla no da por terminada la nueva`() {
        open()
        search("cor")
        search("coru")
        searches.getValue("cor").completeExceptionally(CancellationException())
        repeat(20) { idle(); Thread.sleep(5) }

        assertEquals(SearchState.Loading, vm.uiState.value.search)
    }

    @Test
    fun `buscar sin conexion no es lo mismo que no encontrar nada`() {
        open()
        search("nada")
        searches.getValue("nada").complete(emptyList())
        waitUntil { found() == emptyList<SavedLocation>() }

        search("coru")
        searches.getValue("coru").completeExceptionally(OpenMeteoException(ErrorReason.NETWORK))
        waitUntil { vm.uiState.value.search == SearchState.Error(NO_NETWORK) }

        // Marcar «cerca de mí» no convierte el fallo en una lista vacía.
        vm.setSearchNearby(true)
        idle()
        assertEquals(SearchState.Error(NO_NETWORK), vm.uiState.value.search)

        vm.clearSearch()
        assertEquals(SearchState.Idle, vm.uiState.value.search)
    }

    // ── Montaje ─────────────────────────────────────────────────────────────

    private fun found() = (vm.uiState.value.search as? SearchState.Results)?.items?.map { it.location }

    /** Escribe en el buscador y espera a que la petición haya salido. */
    private fun search(query: String) {
        vm.search(query)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        assertTrue(query in searches)
    }

    private fun refresh() {
        vm.refreshAll()
        idle()
        waitUntil { !vm.uiState.value.isRefreshing }
        idle()
    }

    private fun locate() {
        vm.addCurrentLocation()
        idle()
        waitUntil { !vm.uiState.value.isLocating }
    }

    private fun open(vararg cities: SavedLocation) {
        val saved = CoroutineScope(Dispatchers.IO).async {
            storage.saveLocations(cities.toList())
            cities.forEach { storage.saveWeather(it.locationId, forecast, emptyList(), null, Instant.now()) }
        }
        waitUntil { saved.isCompleted }
        runBlocking { saved.await() }

        vm = WeatherViewModel(
            weatherRepository = object : WeatherRepository {
                override suspend fun getForecast(location: SavedLocation): WeatherForecastResult {
                    if (location.locationId in failing) throw OpenMeteoException(ErrorReason.NETWORK)
                    return WeatherForecastResult(
                        DailyForecast.fromOpenMeteoJson(forecast), HourlyForecast.fromOpenMeteoJson(forecast), forecast,
                    )
                }
            },
            alertRepository = object : AlertRepository {
                override suspend fun getAlerts(location: SavedLocation) = AlertsResult.Fetched(emptyList())
            },
            locationRepository = object : LocationRepository {
                // Cancelada, acaba igualmente cuando le parece, como la red.
                override suspend fun searchByName(query: String) = withContext(NonCancellable) {
                    CompletableDeferred<List<SavedLocation>>().also { searches[query] = it }.await()
                }
                override suspend fun findNearest(lat: Double, lon: Double) = place()
                override suspend fun getCurrentPosition() = position()
                override suspend fun zonaAvisoFor(location: SavedLocation): String? = null
                override suspend fun resolveLegacy(location: SavedLocation): SavedLocation? = null
            },
            landscapeRepository = object : LandscapeRepository {
                override suspend fun detect(location: SavedLocation): Landscape? = null
            },
            storage = storage,
        )
        listener.launch { vm.message.filterNotNull().collect { messages += it } }
        waitUntil { vm.uiState.value.isInitialized }
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (true) {
            idle()
            if (condition()) return
            check(System.nanoTime() < deadline) { "No ha llegado a tiempo" }
            Thread.yield()
        }
    }

    private companion object {
        val NO_NETWORK = CityError(ErrorReason.NETWORK)

        fun city(id: String, name: String) = SavedLocation(
            id, name, lat = 43.3, lon = -8.4, timeZone = "Europe/Madrid", countryCode = "ES",
        )

        val forecast = JSONObject(
            """
            {"timezone": "Europe/Madrid",
             "hourly": {"time": ["2099-01-01T00:00"], "temperature_2m": [11], "weather_code": [0]},
             "daily": {"time": ["2099-01-01"], "weather_code": [0],
                       "temperature_2m_max": [11], "temperature_2m_min": [9]}}
            """,
        )
    }
}
