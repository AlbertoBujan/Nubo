package com.nubo.nubo.data.local

import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** La zona de aviso se guarda aparte de la lista de ciudades, pero va con ella. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertZoneStorageTest {

    private val storage = WeatherStorage(RuntimeEnvironment.getApplication())
    private val coruna = SavedLocation("om:zona-1", "A Coruña", countryCode = "ES")
    private val curtis = SavedLocation("om:zona-2", "Curtis", countryCode = "ES")

    private suspend fun zones() = storage.loadLocations().map { it.locationId to it.zonaAviso }

    @Test
    fun `la zona vuelve con su ciudad`() = runBlocking {
        storage.saveLocations(listOf(coruna, curtis))
        storage.saveAlertZone(curtis.locationId, "711503")

        assertEquals(listOf(coruna.locationId to null, curtis.locationId to "711503"), zones())
    }

    @Test
    fun `guardar una lista que no la conoce no la pierde`() = runBlocking {
        storage.saveLocations(listOf(coruna))
        storage.saveAlertZone(coruna.locationId, "711501")

        storage.saveLocations(listOf(curtis, coruna))

        assertEquals("711501", storage.loadLocations().last().zonaAviso)
    }

    @Test
    fun `al borrar la ciudad se va su zona, y deshacer la devuelve`() = runBlocking {
        storage.saveLocations(listOf(coruna))
        storage.saveAlertZone(coruna.locationId, "711501")
        val withZone = storage.loadLocations().single()

        storage.saveLocations(emptyList())
        storage.saveLocations(listOf(coruna))
        assertNull(storage.loadLocations().single().zonaAviso)

        storage.saveLocations(listOf(withZone))
        assertEquals("711501", storage.loadLocations().single().zonaAviso)
    }
}
