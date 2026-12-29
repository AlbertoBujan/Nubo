package com.nubo.nubo.ui.weather

import android.os.Looper
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import com.nubo.nubo.domain.weather.AlertKey
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/** Pulsar la notificación de un aviso lleva a su ciudad, con la app cerrada o abierta. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenAlertTest {

    private val storage = WeatherStorage(RuntimeEnvironment.getApplication())
    private val coruna = city("om:open-1", "A Coruña")
    private val tokyo = city("om:open-2", "Tokio")
    private val wind = AlertKey(AlertType.WIND, AlertLevel.ORANGE)
    private lateinit var vm: WeatherViewModel

    private val state get() = vm.uiState.value
    private fun pending(city: SavedLocation) = state.cities.getValue(city.locationId).openAlert

    @After
    fun tearDown() = vm.closeAndDrain(storage)

    @Test
    fun `con la app cerrada se abre ya en su ciudad`() {
        open(coruna, tokyo) { vm.openAlert(tokyo.locationId, wind) }

        assertEquals(1, state.currentIndex)
        assertEquals(wind, pending(tokyo))
    }

    @Test
    fun `con la app abierta cambia de ciudad, y el aviso se abre una vez`() {
        open(coruna, tokyo)
        vm.openAlert(tokyo.locationId, wind)
        assertEquals(1, state.currentIndex)
        assertEquals(wind, pending(tokyo))

        vm.onAlertOpened(tokyo.locationId)
        assertNull(pending(tokyo))
    }

    @Test
    fun `si no llega a abrirse, no salta al volver a la ciudad`() {
        open(coruna, tokyo)
        vm.openAlert(tokyo.locationId, wind)
        vm.onPageSettled(0)

        assertNull(pending(tokyo))
    }

    @Test
    fun `un aviso que ya no existe deja de esperarse`() {
        open(coruna)
        vm.openAlert(coruna.locationId, wind)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61))

        assertNull(pending(coruna))
    }

    @Test
    fun `una ciudad ya borrada no hace nada`() {
        open(coruna)
        vm.openAlert("om:borrada", wind)

        assertEquals(0, state.currentIndex)
        assertNull(pending(coruna))
    }

    private fun open(vararg cities: SavedLocation, beforeLoading: () -> Unit = {}) {
        val saved = CoroutineScope(Dispatchers.IO).async {
            storage.saveLocations(cities.toList())
            cities.forEach { storage.saveWeather(it.locationId, forecast, emptyList(), null, Instant.now()) }
        }
        waitUntil { saved.isCompleted }
        runBlocking { saved.await() }

        vm = WeatherViewModel(
            weatherRepository = object : WeatherRepository {
                override suspend fun getForecast(location: SavedLocation): WeatherForecastResult {
                    return WeatherForecastResult(
                        DailyForecast.fromOpenMeteoJson(forecast), HourlyForecast.fromOpenMeteoJson(forecast), forecast,
                    )
                }
            },
            alertRepository = object : AlertRepository {
                override suspend fun getAlerts(location: SavedLocation) = AlertsResult.Fetched(emptyList())
            },
            locationRepository = object : LocationRepository {
                override suspend fun searchByName(query: String) = emptyList<SavedLocation>()
                override suspend fun findNearest(lat: Double, lon: Double): SavedLocation? = null
                override suspend fun getCurrentPosition() = Coordinates(43.3, -8.4)
                override suspend fun zonaAvisoFor(location: SavedLocation): String? = null
                override suspend fun resolveLegacy(location: SavedLocation): SavedLocation? = null
            },
            landscapeRepository = object : LandscapeRepository {
                override suspend fun detect(location: SavedLocation): Landscape? = null
            },
            storage = storage,
        )
        beforeLoading()
        waitUntil { vm.uiState.value.isInitialized }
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
