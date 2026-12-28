package com.nubo.nubo.domain.landscape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals(Terrain.COAST to Settlement.MEDIUM_VILLAGE, classify("PPLA3", 5_078, 27.0, true)) // Cudillero
        assertEquals(Terrain.MOUNTAIN to Settlement.VILLAGE, classify("PPLA3", 2_231, 1140.0, false)) // Benasque
        // Los demás ejemplos de cada tamaño; aquí solo cuentan los habitantes.
        mapOf(
            32 to Settlement.SMALL_HAMLET, // Oleiros, Lugo
            210 to Settlement.MEDIUM_HAMLET, // Sada de Sangüesa
            828 to Settlement.LARGE_HAMLET, // Taramundi
            31_261 to Settlement.LARGE_VILLAGE, // Carballo
            99_536 to Settlement.TOWN, // Santiago
            347_342 to Settlement.MEDIUM_CITY, // Bilbao
            686_741 to Settlement.CITY, // Sevilla
        ).forEach { (people, size) -> assertEquals(size, classify("PPL", people, null, false).second) }
    }

    @Test
    fun `cada tamano empieza justo en su limite`() {
        val starts = listOf(1, 100, 300, 1_000, 5_000, 15_000, 50_000, 150_000, 500_000, 1_500_000)
        val sizes = Settlement.entries - Settlement.WILD
        assertEquals(10, sizes.size)
        sizes.forEachIndexed { i, size ->
            assertEquals(size, classify("PPL", starts[i], null, false).second)
            val last = starts.getOrNull(i + 1)?.minus(1) ?: Int.MAX_VALUE
            assertEquals(size, classify("PPL", last, null, false).second)
        }
    }

    @Test
    fun `sin habitantes decide el tipo de sitio`() {
        mapOf(
            Settlement.MEDIUM_HAMLET to listOf("PPL", "PPLL", "PPLF", "PPLS"),
            Settlement.VILLAGE to listOf("PPLA2", "PPLA3", "PPLA4", "ADM1", "ADM3", "ADMD", null),
            Settlement.CITY to listOf("PPLC", "PPLA", "PPLX"),
            Settlement.WILD to listOf("AIRP", "MT", "PRK"),
        ).forEach { (size, codes) ->
            for (code in codes) for (people in listOf(null, 0)) {
                assertEquals("$code", size, classify(code, people, null, false).second)
            }
        }
    }

    @Test
    fun `lo que no es poblacion queda aislado`() {
        assertEquals(Terrain.COAST to Settlement.WILD, classify("AIRP", null, 100.0, true))
        assertEquals(Terrain.MOUNTAIN to Settlement.WILD, classify("MT", null, 2224.0, false))
    }

    @Test
    fun `sin datos se da por pueblo del interior`() {
        assertEquals(Terrain.INLAND to Settlement.VILLAGE, classify(null, null, null, false))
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
    fun `una poblacion detectada con las reglas viejas se vuelve a preguntar`() {
        // La primera versión no se escribía; la segunda, sí.
        for (version in listOf("", "/2")) {
            for (size in listOf(Settlement.VILLAGE, Settlement.TOWN, Settlement.CITY, Settlement.METROPOLIS)) {
                val (detected, outdated) = detectedFromPrefs("COAST/${size.name}$version")
                val choice = LandscapeChoice(detected, outdated = outdated)
                assertTrue(choice.needsDetection)
                // Mientras llega la respuesta se sigue viendo lo de antes.
                assertEquals(Landscape(Terrain.COAST, size), choice.shown)
            }
            assertEquals(Landscape(Terrain.COAST, Settlement.WILD) to false, detectedFromPrefs("COAST/WILD$version"))
        }
        assertEquals(null to false, detectedFromPrefs(null))
        assertEquals(null to false, detectedFromPrefs("COAST/PORT/2"))

        val city = Landscape(Terrain.INLAND, Settlement.CITY)
        assertEquals(city to false, detectedFromPrefs(detectedToPrefs(city, outdated = false)))
        // Elegir a mano antes de volver a preguntar no la da por buena.
        assertEquals(city to true, detectedFromPrefs(detectedToPrefs(city, outdated = true)))
    }

    @Test
    fun `lo elegido a mano con los cuatro tamanos de antes se conserva`() {
        // Los nombres, a mano: son los que hay escritos en los móviles.
        mapOf(
            "VILLAGE" to classify(null, 2_231, null, false),
            "TOWN" to classify(null, 99_536, null, false),
            "CITY" to classify(null, 686_741, null, false),
            "METROPOLIS" to classify(null, 3_255_944, null, false),
            "WILD" to classify("MT", null, null, false),
        ).forEach { (name, size) ->
            assertEquals(Landscape(Terrain.COAST, size.second), Landscape.fromPrefsString("COAST/$name"))
        }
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
