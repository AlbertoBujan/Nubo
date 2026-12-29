package com.nubo.nubo.data.remote

import com.nubo.nubo.data.location.LocationException
import com.nubo.nubo.domain.model.ErrorReason
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** No poder preguntar por un sitio no es lo mismo que no encontrarlo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceSearchFailureTest {

    /** Contesta siempre lo mismo sin salir a la red; con [code] nulo, no hay conexión. */
    private fun http(code: Int?, body: String = "") = HttpClient(
        client = OkHttpClient.Builder().addInterceptor { chain ->
            if (code == null) throw IOException("sin red")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("").body(body.toResponseBody()).build()
        }.build(),
        maxRetries = 0,
    )

    private fun searchError(http: HttpClient) = assertThrows(OpenMeteoException::class.java) {
        runBlocking { GeocodingApi(http).search("coru") }
    }

    @Test
    fun `el buscador dice por que no ha podido buscar`() {
        assertEquals(ErrorReason.NETWORK, searchError(http(null)).reason)
        assertEquals(500, searchError(http(500)).statusCode)
        assertEquals(ErrorReason.UNREADABLE, searchError(http(200, "<html>")).reason)
    }

    @Test
    fun `sin resultados es una lista vacia`() = runBlocking {
        assertEquals(0, GeocodingApi(http(200, "{}")).search("xyzw").size)
    }

    @Test
    fun `el nombre de mi ubicacion distingue sin conexion de desconocido`() {
        val error = assertThrows(LocationException::class.java) {
            runBlocking { ReverseGeocodingApi(http(null)).findPlace(43.3, -8.4) }
        }
        assertEquals(ErrorReason.NETWORK, error.reason)
        assertNull(runBlocking { ReverseGeocodingApi(http(500)).findPlace(43.3, -8.4) })
        assertNull(runBlocking { ReverseGeocodingApi(http(200, "{}")).findPlace(43.3, -8.4) })
    }
}
