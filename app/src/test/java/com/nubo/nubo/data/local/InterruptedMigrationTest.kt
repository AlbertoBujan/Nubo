package com.nubo.nubo.data.local

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.FLUTTER_LOCATIONS_KEY
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.FLUTTER_PREFS
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.LIST_PREFIX
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.data.repository.WeatherRepositoryException
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.ui.weather.WeatherViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** Un corte a mitad de la migración desde Flutter no puede costar las ciudades. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InterruptedMigrationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val migration = FlutterPreferencesMigration(context)

    /** Un disco que falla al escribir mientras [broken] sea cierto. */
    private inner class FlakyStore(name: String = "test") : DataStore<Preferences> {
        var broken = true
        private val real =
            PreferenceDataStoreFactory.create { folder.root.resolve("$name.preferences_pb") }

        override val data get() = real.data

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            if (broken) throw IOException("disco lleno")
            return real.updateData(transform)
        }
    }

    @Test
    fun `si falla el guardado, el siguiente arranque lo reintenta`() = runBlocking {
        context.getSharedPreferences(FLUTTER_PREFS, Context.MODE_PRIVATE).edit()
            .putString(FLUTTER_LOCATIONS_KEY, """$LIST_PREFIX!["15030|A Coruña","28079|Madrid"]""")
            .commit()
        val store = FlakyStore()
        val names = listOf("A Coruña", "Madrid")

        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
        assertEquals(false, migration.isDone())

        store.broken = false
        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
        assertTrue(migration.isDone())
        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
    }

    @Test
    fun `con el disco lleno la app abre con las ciudades completadas`() {
        val landscape = Landscape(Terrain.COAST, Settlement.MEDIUM_CITY)
        withFullDisk(landscape, { throw WeatherRepositoryException(ErrorReason.NETWORK) }, AlertsResult.Unavailable) { vm ->
            waitUntil { vm.uiState.value.cities["15030"]?.landscape?.detected == landscape }

            assertEquals(43.37, vm.uiState.value.locations.single().lat!!, 0.0)
            assertEquals(false, migration.isDone())
        }
    }

    @Test
    fun `con el disco lleno se pregunta igual por los avisos`() {
        val alert = WeatherAlert("rojo", "", "", "", "", "", null, null, "", AlertType.WIND)
        val forecast = WeatherForecastResult(emptyList(), emptyList(), JSONObject(), timeZone = "Atlantic/Canary")
        withFullDisk(null, { forecast }, AlertsResult.Fetched(listOf(alert))) { vm ->
            waitUntil { vm.uiState.value.cities["15030"]?.alerts == listOf(alert) }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            // Una escritura sin proteger lanzaría aquí, que es donde se cerraba la app.
            shadowOf(Looper.getMainLooper()).idle()
            check(System.nanoTime() < deadline) { "No ha llegado a tiempo" }
            Thread.yield()
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Abre la app con A Coruña rescatada de Flutter y sin poder escribir nada. */
    private fun withFullDisk(
        landscape: Landscape?,
        forecast: () -> WeatherForecastResult,
        alerts: AlertsResult,
        check: (WeatherViewModel) -> Unit,
    ) {
        context.getSharedPreferences(FLUTTER_PREFS, Context.MODE_PRIVATE).edit()
            .putString(FLUTTER_LOCATIONS_KEY, """$LIST_PREFIX!["15030|A Coruña"]""")
            .commit()
        val vm = WeatherViewModel(
            weatherRepository = object : WeatherRepository {
                override suspend fun getForecast(location: SavedLocation) = forecast()
            },
            alertRepository = object : AlertRepository {
                override suspend fun getAlerts(location: SavedLocation) = alerts
            },
            locationRepository = object : LocationRepository {
                override suspend fun searchByName(query: String) = emptyList<SavedLocation>()
                override suspend fun findNearest(lat: Double, lon: Double): SavedLocation? = null
                override suspend fun getCurrentPosition(): Coordinates = error("No se usa")
                override suspend fun zonaAvisoFor(location: SavedLocation): String? = null
                override suspend fun resolveLegacy(location: SavedLocation) =
                    location.copy(lat = 43.37, lon = -8.4, countryCode = "ES", timeZone = "Europe/Madrid")
            },
            landscapeRepository = object : LandscapeRepository {
                override suspend fun detect(location: SavedLocation) = landscape
            },
            storage = WeatherStorage(context, FlakyStore(), FlakyStore("weather")),
        )
        try {
            check(vm)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `sin nada que rescatar se da por hecha`() = runBlocking {
        val store = FlakyStore()

        assertTrue(WeatherStorage(context, store).loadLocations().isEmpty())
        assertTrue(migration.isDone())
    }
}
