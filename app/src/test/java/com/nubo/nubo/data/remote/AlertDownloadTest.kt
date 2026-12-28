package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.weather.AlertNotifications
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Los avisos desde el RSS de AEMET hasta la lista de una zona, con lo que
 * publicaba el 28-12-2026, y lo que cuenta como fallo.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertDownloadTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    /** `null` es un 404. */
    private var rss: ByteArray? = AemetFixtures.galiciaRss
    private var archive: ByteArray? = AemetFixtures.galicia

    private lateinit var server: MockWebServer

    @Before
    fun arrancaServidor() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                val body = if (path.endsWith("_RSS.xml")) rss else archive
                return body?.let { MockResponse().setBody(Buffer().write(it)) }
                    ?: MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }

    @After
    fun paraServidor() {
        server.shutdown()
    }

    private fun ask(zona: String) = runBlocking {
        AlertService(server.catchAllClient(), now = { LocalDateTime.of(2026, 12, 28, 12, 0) })
            .fetchAlerts(zona, madrid)
    }

    @Test
    fun `llega el aviso costero real, sin clave y en dos peticiones`() {
        val alert = ask("711501")!!.single()

        assertEquals("amarillo", alert.nivel)
        assertEquals("mayor 70%", alert.probability)
        assertEquals("Aviso de costeros de nivel amarillo. Costa - Noroeste de A Coruña", alert.headline)
        assertEquals(LocalDateTime.of(2026, 12, 30, 18, 0), alert.onset)
        // La nota legal de AEMET pide enseñar la fuente y la fecha.
        assertEquals("AEMET. Agencia Estatal de Meteorología", alert.sender)
        assertEquals(LocalDateTime.of(2026, 12, 28, 11, 34, 33), alert.issued)

        val requests = List(server.requestCount) { server.takeRequest() }
        assertEquals(
            listOf(
                "/documentos_d/eltiempo/prediccion/avisos/rss/CAP_AFAC71_RSS.xml",
                "/documentos_d/eltiempo/prediccion/avisos/cap/Z_CAP_C_LEMM_20261228103433_AFAC71.tar.gz",
            ),
            requests.map { it.path },
        )
        assertEquals(listOf(null, null), requests.map { it.getHeader("api_key") })
    }

    @Test
    fun `la clave de lo ya anunciado es la misma que con OpenData`() {
        // Si cambiara, al actualizar la app sonarían otra vez todos los avisos.
        assertEquals(
            "om:1|amarillo|aviso de costeros de nivel amarillo|costa - noroeste de a coruña|" +
                "2026-12-30T18:00|2026-12-30T23:59:59",
            AlertNotifications.keyOf("om:1", ask("711501")!!.single()),
        )
    }

    @Test
    fun `una zona sin avisos es una lista vacia`() {
        // El interior de A Coruña, con el aviso costero en la zona vecina.
        assertEquals(emptyList<Any>(), ask("711503"))
    }

    @Test
    fun `un area sin avisos es una lista vacia`() {
        rss = String(AemetFixtures.galiciaRss).replace("AFAC71", "AFAC72").toByteArray()
        archive = AemetFixtures.madrid

        assertEquals(emptyList<Any>(), ask("722801"))
    }

    @Test
    fun `sin RSS o sin archivo es un fallo`() {
        archive = null
        assertNull(ask("711501"))
        rss = null
        assertNull(ask("711501"))
    }

    @Test
    fun `un archivo cortado, danado o vacio es un fallo`() {
        archive = AemetFixtures.galicia.copyOf(AemetFixtures.galicia.size / 2)
        assertNull(ask("711501"))
        archive = "<html>Mantenimiento</html>".toByteArray()
        assertNull(ask("711501"))
        archive = gzip(ByteArray(1024))
        assertNull(ask("711501"))
    }

    @Test
    fun `un RSS que no enlaza el archivo de su area en AEMET es un fallo`() {
        val real = String(AemetFixtures.galiciaRss)
        listOf(
            "<html>Mantenimiento</html>",
            real.replace("AFAC71", "AFAC72"),
            real.replace("https://www.aemet.es/documentos_d", "https://example.com/documentos_d"),
        ).forEach {
            rss = it.toByteArray()
            assertNull(ask("711501"))
        }
    }
}
