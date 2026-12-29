package com.nubo.nubo.data.remote

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Cubre el parseo de la geocodificación inversa del botón de ubicación. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReverseGeocodingApiTest {

    @Test
    fun `usa la ciudad cuando viene`() {
        val json = JSONObject(
            """{"city":"Santa Eulalia de Curtis","locality":"Teixeiro",
                "principalSubdivision":"Galicia","countryCode":"ES","countryName":"España"}""",
        )

        val place = ReverseGeocodingApi.parsePlace(json, 43.1389, -8.0375)!!

        assertEquals("Santa Eulalia de Curtis", place.nombre)
        assertEquals("ES", place.countryCode)
        assertEquals("geo:43.14,-8.04", place.locationId)
        assertEquals(43.14, place.lat!!, 0.0)
        assertEquals(-8.04, place.lon!!, 0.0)
    }

    @Test
    fun `en zona rural cae a la localidad`() {
        // `city` viene vacío fuera de los núcleos urbanos, y ahí el nombre
        // útil es el de la localidad.
        val json = JSONObject(
            """{"city":"","locality":"Teixeiro","principalSubdivision":"Galicia",
                "countryCode":"ES"}""",
        )

        assertEquals("Teixeiro", ReverseGeocodingApi.parsePlace(json, 43.1, -8.0)!!.nombre)
    }

    @Test
    fun `sin ningun nombre utilizable no devuelve nada`() {
        val json = JSONObject("""{"countryCode":"ES"}""")

        assertNull(ReverseGeocodingApi.parsePlace(json, 43.1, -8.0))
    }

    @Test
    fun `la posicion se pregunta con dos decimales`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"city":"Curtis"}"""))
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.newBuilder()
                .scheme("http").host(server.hostName).port(server.port).build()
            chain.proceed(chain.request().newBuilder().url(url).build())
        }.build()

        runBlocking { ReverseGeocodingApi(HttpClient(client)).findPlace(43.13891, -8.03751) }

        val asked = server.takeRequest().requestUrl!!
        server.shutdown()
        assertEquals("43.14", asked.queryParameter("latitude"))
        assertEquals("-8.04", asked.queryParameter("longitude"))
    }
}
