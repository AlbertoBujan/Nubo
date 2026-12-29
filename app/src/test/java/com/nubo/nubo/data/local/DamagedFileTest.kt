package com.nubo.nubo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Un fichero dañado no impide arrancar, y el de las previsiones no arrastra a las ciudades. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DamagedFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val city = SavedLocation("om:1", "A Coruña", lat = 43.37, lon = -8.4, countryCode = "ES")
    private val updatedAt = Instant.parse("2026-12-29T10:00:00Z")

    private val settingsFile by lazy { folder.root.resolve("nubo.preferences_pb") }
    private val weatherFile by lazy { folder.root.resolve("nubo_weather.preferences_pb") }

    /** Abre los dos ficheros como la app y los suelta al acabar, como si se cerrara. */
    private fun open(use: suspend (storage: WeatherStorage, settings: DataStore<Preferences>) -> Unit) = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        fun store(file: File, migrations: List<WeatherCacheMigration> = emptyList()) =
            PreferenceDataStoreFactory.create(emptyIfCorrupt(file.name), migrations, scope) { file }

        val settings = store(settingsFile)
        use(WeatherStorage(context, settings, store(weatherFile, listOf(WeatherCacheMigration(settings)))), settings)
        job.cancelAndJoin()
    }

    private suspend fun WeatherStorage.save() {
        saveLocations(listOf(city))
        saveWeather(city.locationId, forecast, emptyList(), null, updatedAt)
    }

    @Test
    fun `con las previsiones dañadas siguen las ciudades`() {
        open { storage, _ -> storage.save() }
        weatherFile.writeBytes(GARBAGE)

        open { storage, _ ->
            assertEquals(listOf(city), storage.loadLocations())
            assertNull(storage.loadWeather(city.locationId))
            assertTrue(storage.weatherEntries.first().isEmpty())

            // Y se puede volver a guardar.
            storage.save()
            assertNotNull(storage.loadWeather(city.locationId))
        }
    }

    @Test
    fun `con las ciudades dañadas la app abre vacía`() {
        open { storage, _ -> storage.save() }
        settingsFile.writeBytes(GARBAGE)

        open { storage, _ ->
            assertEquals(emptyList<SavedLocation>(), storage.loadLocations())
            storage.save()
            assertEquals(listOf(city), storage.loadLocations())
        }
    }

    @Test
    fun `lo guardado por la version anterior se conserva`() {
        val key = stringPreferencesKey(WEATHER_PREFIX + city.locationId)
        // La hora local del móvil, sin zona, como la escribía la 1.7.3.
        val local = LocalDateTime.ofInstant(updatedAt, ZoneId.systemDefault())
        val old = JSONObject().put("openMeteo", forecast).put("lastUpdated", local.toString())
        open { storage, settings ->
            storage.saveLocations(listOf(city))
            settings.edit { it[key] = old.toString() }
        }
        weatherFile.delete()

        repeat(2) {
            open { storage, settings ->
                val cached = storage.loadWeather(city.locationId)!!
                assertEquals(updatedAt, cached.lastUpdated)
                assertEquals(11, cached.hourly.single().temperature)
                assertNull(settings.data.first()[key])
            }
        }
    }

    private companion object {
        val GARBAGE = ByteArray(64) { 0x7F }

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
