package com.nubo.nubo.data.local

import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.LandscapeChoice
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/** Las ciudades guardadas con cuatro decimales pierden los que sobran y nada más. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoarsePositionsTest {

    private val storage = WeatherStorage(RuntimeEnvironment.getApplication())

    private fun geo(id: String, name: String) =
        SavedLocation(id, name, lat = 43.36712, lon = -8.41987, countryCode = "ES")

    @Test
    fun `todo lo de la ciudad pasa a su identificador nuevo`() = runBlocking {
        val old = "geo:43.3671,-8.4199"
        val new = "geo:43.37,-8.42"
        val forest = LandscapeChoice(manual = Landscape.DEFAULT)
        storage.saveLocations(listOf(geo("om:1", "Madrid"), geo(old, "A Coruña"), SavedLocation("15032", "Curtis")))
        storage.saveAlertZone(old, "711501")
        storage.saveLandscape(old, forest)
        storage.saveNotifiedAlerts(setOf("$old|costeros"))
        storage.saveWeather(old, JSONObject("{}"), emptyList(), null, Instant.now())

        repeat(2) { storage.coarsenPositions() }

        val cities = storage.loadLocations()
        assertEquals(listOf("om:1", new, "15032"), cities.map { it.locationId })
        assertEquals(listOf(43.37, 43.37, null), cities.map { it.lat })
        assertEquals(-8.42, cities[1].lon!!, 0.0)
        assertEquals("711501", cities[1].zonaAviso)
        assertEquals(forest, storage.loadLandscape(new))
        assertEquals(setOf("$new|costeros"), storage.loadNotifiedAlerts())
        assertNotNull(storage.loadWeather(new))
        assertNull(storage.loadWeather(old))
    }

    @Test
    fun `dos posiciones que pasan a ser la misma se quedan en la primera`() = runBlocking {
        storage.saveLocations(listOf(geo("geo:43.3671,-8.4199", "Casa"), geo("geo:43.3702,-8.4201", "Trabajo")))

        storage.coarsenPositions()

        assertEquals(listOf("Casa"), storage.loadLocations().map { it.nombre })
    }
}
