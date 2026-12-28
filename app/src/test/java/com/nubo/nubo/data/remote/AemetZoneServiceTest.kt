package com.nubo.nubo.data.remote

import com.nubo.nubo.data.remote.AemetZoneService.Municipio
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * La zona de aviso y las coordenadas de un municipio, con el fichero que va en
 * la app. Los valores esperados son los del maestro de AEMET.
 */
class AemetZoneServiceTest {

    private val service =
        AemetZoneService { File("src/main/assets/${AemetZoneService.ASSET}").inputStream() }

    @Test
    fun `da la zona de un codigo INE`() = runTest {
        assertEquals("722802", service.zonaForIne("28079"))
        assertEquals("711501", service.zonaForIne("15030"))
        assertEquals("711503", service.zonaForIne("15032"))
        // Con ceros delante, y el último de la lista.
        assertEquals("750102", service.zonaForIne("01001"))
        assertEquals("795201", service.zonaForIne("52001"))
    }

    @Test
    fun `en Canarias la zona no lleva los digitos de provincia del INE`() = runTest {
        // Adeje es la provincia 38, pero su zona es 6596xx: por eso filtrar los
        // avisos por el prefijo de provincia nunca funcionó allí.
        assertEquals("659603", service.zonaForIne("38001"))
    }

    @Test
    fun `da las coordenadas de un codigo INE`() = runTest {
        val coruna = service.coordinatesForIne("15030")!!

        assertEquals(43.37, coruna.lat, 0.01)
        assertEquals(-8.40, coruna.lon, 0.01)
    }

    @Test
    fun `un codigo que no existe no tiene zona ni coordenadas`() = runTest {
        listOf("", "99999", "id28079").forEach {
            assertNull(service.zonaForIne(it))
            assertNull(service.coordinatesForIne(it))
        }
    }

    @Test
    fun `el municipio mas cercano da la zona de un punto sin codigo INE`() = runTest {
        // Es como se resuelve la zona de una localización de Open-Meteo, que
        // no trae código INE. Open-Meteo sitúa Curtis en 43.1237, -8.1482.
        assertEquals("711503", service.zonaNear(43.1237, -8.1482))
    }

    @Test
    fun `el mas cercano se decide en kilometros y no en grados`() = runTest {
        // En grados gana Colunga, que es costa y está a 7,9 km; Parres, que es
        // interior, está a 6,6 km.
        val asturias = listOf(
            Municipio("33019", 43.48545033, -5.27038403, "633302"),
            Municipio("33045", 43.38601098, -5.19086415, "633305"),
        )

        assertEquals("633305", AemetZoneService.nearest(asturias, 43.4149, -5.2625)?.zonaAviso)
        assertEquals("633305", service.zonaNear(43.4149, -5.2625))
    }
}
