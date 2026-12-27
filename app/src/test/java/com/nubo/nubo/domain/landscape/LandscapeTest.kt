package com.nubo.nubo.domain.landscape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Con datos reales de Open-Meteo, anotados el 27-12-2026. */
class LandscapeTest {

    private fun classify(code: String?, people: Int?, metres: Double?, sea: Boolean) =
        classifyLandscape(PlaceFacts(code, people, metres), sea).let { it.terrain to it.settlement }

    @Test
    fun `sitios conocidos`() {
        assertEquals(Terrain.INLAND to Settlement.METROPOLIS, classify("PPLC", 3_255_944, 665.0, false)) // Madrid
        assertEquals(Terrain.COAST to Settlement.TOWN, classify("PPLA3", 70_450, 30.0, true)) // Benidorm
        assertEquals(Terrain.COAST to Settlement.CITY, classify("PPLA", 653_833, 14.0, true)) // Boston
        assertEquals(Terrain.COAST to Settlement.VILLAGE, classify("PPLA3", 5_078, 27.0, true)) // Cudillero
        assertEquals(Terrain.MOUNTAIN to Settlement.VILLAGE, classify("PPLA3", 2_231, 1140.0, false)) // Benasque
    }

    @Test
    fun `lo que no es poblacion queda aislado`() {
        assertEquals(Terrain.COAST to Settlement.WILD, classify("AIRP", null, 100.0, true))
        assertEquals(Terrain.MOUNTAIN to Settlement.WILD, classify("MT", null, 2224.0, false))
    }

    @Test
    fun `sin datos se da por pueblo del interior`() {
        assertEquals(Terrain.INLAND to Settlement.VILLAGE, classify(null, null, null, false))
        assertEquals(Terrain.INLAND to Settlement.VILLAGE, classify("PPL", null, null, false))
    }

    @Test
    fun `lo elegido a mano manda y al quitarlo vuelve lo detectado`() {
        val detected = Landscape(Terrain.COAST, Settlement.WILD)
        val manual = Landscape(Terrain.COAST, Settlement.CITY)
        assertEquals(manual, LandscapeChoice(detected, manual).shown)
        assertEquals(detected, LandscapeChoice(detected, null).shown)
        assertEquals(Landscape.DEFAULT, LandscapeChoice().shown)
    }

    @Test
    fun `una ciudad detectada con las reglas viejas se vuelve a preguntar`() {
        // Entonces solo había un tamaño de ciudad.
        assertEquals(Landscape(Terrain.COAST, Settlement.CITY) to true, detectedFromPrefs("COAST/CITY"))
        assertEquals(Landscape(Terrain.COAST, Settlement.VILLAGE) to false, detectedFromPrefs("COAST/VILLAGE"))
        assertEquals(null to false, detectedFromPrefs(null))

        val city = Landscape(Terrain.INLAND, Settlement.CITY)
        assertEquals(city to false, detectedFromPrefs(detectedToPrefs(city, outdated = false)))
        // Elegir a mano antes de volver a preguntar no la da por buena.
        assertEquals(city to true, detectedFromPrefs(detectedToPrefs(city, outdated = true)))
    }

    @Test
    fun `ida y vuelta al guardar, y lo ilegible se descarta`() {
        for (terrain in Terrain.entries) for (settlement in Settlement.entries) {
            val landscape = Landscape(terrain, settlement)
            assertEquals(landscape, Landscape.fromPrefsString(landscape.toPrefsString()))
        }
        listOf(null, "", "COAST", "COAST/PORT", "A/B/C").forEach { assertNull(Landscape.fromPrefsString(it)) }
    }
}
