package com.nubo.nubo.ui.weather

import android.os.Looper
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.R
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.WeatherAlert
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** La hora avanza con la app abierta y sin que llegue ningún dato nuevo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CityClockTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val storage = WeatherStorage(context)
    private val zone = ZoneId.of("Asia/Tokyo")

    /** La hora en punto siguiente: al leer la caché se descartan las horas ya pasadas. */
    private val opened: Instant = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(1))
    private var instant = opened
    private lateinit var vm: WeatherViewModel

    private val tokyo = SavedLocation(
        locationId = "om:reloj",
        nombre = "Tokio",
        lat = 35.68,
        lon = 139.69,
        timeZone = zone.id,
        countryCode = "JP",
    )

    @Before
    fun abreLaApp() {
        val first = LocalDateTime.ofInstant(opened, zone)
        val alert = WeatherAlert(
            "rojo", "", "", "", "", "", null, first.plusMinutes(30), "", AlertType.WIND,
        )
        runBlocking {
            storage.saveLocations(listOf(tokyo))
            storage.saveWeather(tokyo.locationId, forecast(first), listOf(alert), null, LocalDateTime.now())
        }
        vm = WeatherViewModel(
            weatherRepository = object : WeatherRepository {
                override suspend fun getForecast(location: SavedLocation): WeatherForecastResult =
                    error("La caché es reciente")
            },
            alertRepository = object : AlertRepository {
                override suspend fun getAlerts(location: SavedLocation) = AlertsResult.Unavailable
            },
            locationRepository = object : LocationRepository {
                override suspend fun searchByName(query: String) = emptyList<SavedLocation>()
                override suspend fun findNearest(lat: Double, lon: Double): SavedLocation? = null
                override suspend fun getCurrentPosition(): Coordinates = error("No se usa")
                override suspend fun zonaAvisoFor(location: SavedLocation): String? = null
                override suspend fun resolveLegacy(location: SavedLocation): SavedLocation? = null
            },
            landscapeRepository = object : LandscapeRepository {
                override suspend fun detect(location: SavedLocation): Landscape? = null
            },
            storage = storage,
            instant = { instant },
        )
        val deadline = System.nanoTime() + 10_000_000_000
        while (!vm.uiState.value.isInitialized) {
            shadowOf(Looper.getMainLooper()).idle()
            check(System.nanoTime() < deadline) { "La app no ha llegado a abrir" }
            Thread.yield()
        }
    }

    @After
    fun cierraLaApp() = vm.viewModelScope.cancel()

    private val city get() = vm.uiState.value.cities.getValue(tokyo.locationId)

    @Test
    fun `solo se dice que no se han comprobado los avisos si ha fallado`() {
        var shown by mutableStateOf(city)
        show { shown }
        val message = context.getString(R.string.alerts_unchecked)
        compose.onNodeWithText(message).assertDoesNotExist()

        shown = city.copy(alertsFailed = true)
        compose.onNodeWithText(message).assertIsDisplayed()
    }

    private fun show(shown: @Composable () -> CityWeather) =
        compose.setContent {
            CityPage(
                city = shown(),
                scrollState = ScrollState(0),
                collapse = 0f,
                animateFrom = null,
                onAnimated = {},
                onNameBounds = {},
                hideName = false,
                onRetry = {},
            )
        }

    @Test
    fun `al pasar de hora cambian solas la temperatura y Ahora`() {
        show { vm.uiState.collectAsState().value.cities.getValue(tokyo.locationId) }
        val now = context.getString(R.string.now)
        compose.onNodeWithText("11°").assertIsDisplayed()
        val before = compose.onNodeWithText(now).getUnclippedBoundsInRoot().left

        instant = opened.plus(Duration.ofHours(1))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        compose.waitForIdle()

        compose.onNodeWithText("22°").assertIsDisplayed()
        assertTrue(compose.onNodeWithText(now).getUnclippedBoundsInRoot().left > before)
    }

    @Test
    fun `un aviso que caduca con la app abierta desaparece`() {
        assertEquals(1, city.activeAlerts.size)

        instant = opened.plus(Duration.ofMinutes(31))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))

        assertEquals(0, city.activeAlerts.size)
    }

    @Test
    fun `al volver a la app la hora se pone al dia sin esperar al minuto`() {
        instant = opened.plus(Duration.ofHours(1))
        vm.onAppVisible()

        assertEquals(instant, city.now)
        assertEquals(22, city.currentTemperature)
    }

    /** 11° en la primera hora y 22° en las demás. */
    private fun forecast(first: LocalDateTime): JSONObject {
        val hours = (0L..23L).joinToString { "\"${first.plusHours(it)}\"" }
        val temperatures = (0..23).joinToString { if (it == 0) "11" else "22" }
        val codes = (0..23).joinToString { "0" }
        return JSONObject(
            """
            {"timezone": "$zone",
             "hourly": {"time": [$hours], "temperature_2m": [$temperatures], "weather_code": [$codes]},
             "daily": {"time": ["${first.toLocalDate()}"], "weather_code": [0],
                       "temperature_2m_max": [30], "temperature_2m_min": [5]}}
            """,
        )
    }
}
