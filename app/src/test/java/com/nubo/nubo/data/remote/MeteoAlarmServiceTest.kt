package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.METEOALARM_COUNTRIES
import com.nubo.nubo.domain.model.WeatherAlert
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList

/** Con la forma de los feeds y los CAP reales, y las zonas que van en la app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoAlarmServiceTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val start = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS)
    private val end = start.plusHours(12)

    /** Lo que contesta cada ruta; sin entrada, 500. */
    private val answers = mutableMapOf<String, Pair<Int, String>>()
    private val asked = CopyOnWriteArrayList<String>()
    private var phoneLanguages = listOf("es-ES")

    private val service = service()

    private fun service() = MeteoAlarmService(
        http = HttpClient(
            OkHttpClient.Builder().addInterceptor { chain ->
                val path = chain.request().url.encodedPath
                asked += path
                val (code, body) = answers[path] ?: (500 to "")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("")
                    .body(body.toResponseBody("application/xml".toMediaType()))
                    .build()
            }.build(),
        ),
        zones = MeteoAlarmZones { File("src/main/assets/${MeteoAlarmZones.ASSET}").inputStream() },
        languages = { phoneLanguages },
    )

    // ── De qué zona es cada aviso ───────────────────────────────────────────

    @Test
    fun `un aviso con alias NUTS3 llega a la ciudad de su departamento`() {
        // Francia no usa EMMA_ID: Marsella está en FR824, Bouches-du-Rhône.
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("en-GB", area = geocode("NUTS3", "FR824")))

        assertEquals(1, marseille()?.size)
        assertEquals(emptyList<WeatherAlert>(), ask("FR", 48.8566, 2.3522))
    }

    @Test
    fun `solo se descarga el aviso que toca a la ciudad`() {
        feed(
            "germany",
            entry("lejos", geocode("EMMA_ID", "DE413")),
            entry("caducado", geocode("NUTS3", "FR824"), expires = start.minusHours(1)),
        )

        assertEquals(emptyList<WeatherAlert>(), ask("DE", 48.1374, 11.5755))
        assertEquals(1, asked.size)
    }

    @Test
    fun `el mismo codigo con otro tipo es otra zona`() {
        // Vilna está en LT011 como NUTS3; LT011 como EMMA_ID es otro sitio.
        val codes = zones().codesAt("LT", 54.6872, 25.2797)
        assertEquals(true, codes.any { it.startsWith("NUTS3:") })
        val nuts = codes.first { it.startsWith("NUTS3:") }.substringAfter(':')
        assertEquals(false, "EMMA_ID:$nuts" in codes)
    }

    @Test
    fun `un aviso con poligono llega a quien esta dentro`() {
        // Noruega no da códigos.
        val box = "<polygon>59.0,10.0 59.0,11.5 60.5,11.5 60.5,10.0 59.0,10.0</polygon>"
        feed("norway", entry("oslo", box.replace("polygon", "cap:polygon")))
        cap("oslo", info("en-GB", area = box))

        assertEquals(1, ask("NO", 59.9139, 10.7522)?.size)
        assertEquals(emptyList<WeatherAlert>(), ask("NO", 60.3913, 5.3221))
    }

    @Test
    fun `una ciudad en la costa cae en la zona de al lado`() {
        // Marsella, unos kilómetros mar adentro.
        assertEquals(true, "NUTS3:FR824" in zones().codesAt("FR", 43.28, 5.33))
        assertEquals(emptySet<String>(), zones().codesAt("FR", 42.5, 5.33))
    }

    @Test
    fun `hay feed para cada pais y Espana sigue con AEMET`() {
        assertEquals(METEOALARM_COUNTRIES, MeteoAlarmService.FEEDS.keys)
        assertEquals(false, "ES" in METEOALARM_COUNTRIES)
    }

    // ── Qué dice ────────────────────────────────────────────────────────────

    @Test
    fun `nivel y familia salen del numero, y las horas son las de la ciudad`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("en-GB", level = "3; Orange; Severe", type = "12; flooding"))

        val alert = marseille()!!.single()
        assertEquals(AlertLevel.ORANGE, alert.level)
        assertEquals(AlertType.FLOOD, alert.type)
        assertEquals("Bouches-du-Rhône", alert.areaDescription)
        assertEquals(LocalDateTime.ofInstant(end.toInstant(), paris), alert.expires)
    }

    @Test
    fun `reemitido sin cambios sale una vez, con la ultima hora de emision`() {
        val here = geocode("NUTS3", "FR824")
        feed("france", entry("primero", here), entry("segundo", here))
        cap("primero", info("en-GB"), sent = start.minusHours(3))
        cap("segundo", info("en-GB"), sent = start.minusHours(1))

        val issued = marseille()!!.single().issued
        assertEquals(LocalDateTime.ofInstant(start.minusHours(1).toInstant(), paris), issued)
        assertEquals("Météo-France", marseille()!!.single().sender)
    }

    @Test
    fun `el verde no es un aviso`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("en-GB", level = "1; green; Minor"))

        assertEquals(emptyList<WeatherAlert>(), marseille())
    }

    @Test
    fun `se elige el idioma del movil, luego ingles y luego el que haya`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("fr-FR"), info("en-GB"), info("es-ES"))
        assertEquals("es-ES", marseille()!!.single().event)

        phoneLanguages = listOf("pt-PT")
        assertEquals("en-GB", marseille()!!.single().event)

        phoneLanguages = listOf("pt-PT", "fr-CA", "es-ES")
        assertEquals("fr-FR", marseille()!!.single().event)

        val rome = zones().codesAt("IT", 41.9028, 12.4964).first { it.startsWith("EMMA_ID") }
        val code = geocode("EMMA_ID", rome.substringAfter(':'))
        feed("italy", entry("roma", code))
        cap("roma", info("it-IT", area = code))
        assertEquals("it-IT", ask("IT", 41.9028, 12.4964)!!.single().event)
    }

    @Test
    fun `el mismo idioma con otra etiqueta tambien vale`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("en-GB"), info("no"), info("sr"), info("sr-Latn"), info("he-IL"))

        for ((phone, expected) in listOf(
            "nb-NO" to "no",
            "nn-NO" to "no",
            "sr-RS" to "sr",
            "sr-Latn-RS" to "sr-Latn",
            "iw-IL" to "he-IL",
        )) {
            phoneLanguages = listOf(phone)
            assertEquals(expected, marseille()!!.single().event)
        }
    }

    @Test
    fun `si el pais lo pide, manda el poligono y no el codigo`() {
        val code = geocode("NUTS3", "FR824")
        // Al este del departamento, lejos de Marsella.
        val area = "<polygon>43.4,5.6 43.4,5.7 43.5,5.7 43.4,5.6</polygon>$code"
        val rule = "<parameter><valueName>use_polygon_over_geocode</valueName>" +
            "<value>True</value></parameter>"
        feed("france", entry("con", code), entry("sin", code))
        cap("con", info("en-GB", area = area).replace("<area>", "$rule<area>"))
        cap("sin", info("en-GB", level = "3; orange; Severe", area = area))

        assertEquals(AlertLevel.ORANGE, marseille()!!.single().level)
    }

    @Test
    fun `un aviso con varios tramos los conserva todos`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap(
            "marsella",
            info("en-GB", level = "2; yellow; Moderate"),
            info("en-GB", level = "3; orange; Severe"),
            info("en-GB", area = geocode("NUTS3", "FR826")),
        )

        assertEquals(listOf(AlertLevel.YELLOW, AlertLevel.ORANGE), marseille()!!.map { it.level })
    }

    // ── Cuándo es un fallo ──────────────────────────────────────────────────

    @Test
    fun `si no contesta el feed, no se ha podido preguntar`() {
        assertNull(marseille())
    }

    @Test
    fun `si no se puede bajar un aviso no se dan por buenos los demas`() {
        val here = geocode("NUTS3", "FR824")
        feed("france", entry("bien", here), entry("mal", here))
        cap("bien", info("en-GB"))

        assertNull(marseille())
    }

    @Test
    fun `un aviso retirado entre medias no es un fallo`() {
        val here = geocode("NUTS3", "FR824")
        feed("france", entry("bien", here), entry("retirado", here))
        cap("bien", info("en-GB"))
        answers["/api/v1/warnings/retirado"] = 404 to ""

        assertEquals(1, marseille()?.size)
    }

    @Test
    fun `un feed ilegible es un fallo y uno vacio no`() {
        answers["${FEED}france"] = 200 to "<html>mantenimiento</html>"
        assertNull(marseille())

        feed("italy")
        assertEquals(emptyList<WeatherAlert>(), ask("IT", 41.9028, 12.4964))
    }

    @Test(timeout = 20_000)
    fun `un feed cortado es un fallo, no una lista mas corta`() {
        val here = geocode("NUTS3", "FR824")
        feed("france", entry("uno", here), entry("dos", here))
        cap("uno", info("en-GB"))
        val whole = answers.getValue("${FEED}france").second

        for (cut in listOf(whole.indexOf("</entry>") + 8, whole.lastIndexOf("<cap:expires>"))) {
            val service = service()
            answers["${FEED}france"] = 200 to whole.take(cut)
            assertNull(runBlocking { service.fetchAlerts("FR", 43.2965, 5.3698, paris) })
        }
    }

    @Test
    fun `un aviso que da 404 un momento se vuelve a pedir con el feed siguiente`() {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        answers["/api/v1/warnings/marsella"] = 404 to ""
        assertEquals(emptyList<WeatherAlert>(), marseille())

        cap("marsella", info("en-GB"))
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        assertEquals(1, marseille()?.size)
    }

    @Test
    fun `un aviso fuera de meteoalarm no se sigue`() {
        val foreign = entry("x", geocode("NUTS3", "FR824"))
            .replace(MeteoAlarmService.HOST, "https://example.org/")
        feed("france", foreign)

        assertEquals(emptyList<WeatherAlert>(), marseille())
        assertEquals(1, asked.size)
    }

    @Test
    fun `dos ciudades del mismo pais comparten las descargas`() = runBlocking {
        feed("france", entry("marsella", geocode("NUTS3", "FR824")))
        cap("marsella", info("en-GB"))

        List(3) { async { service.fetchAlerts("FR", 43.2965, 5.3698, paris) } }.awaitAll()

        assertEquals(2, asked.size)
    }

    // ── Montaje ─────────────────────────────────────────────────────────────

    private fun zones() =
        MeteoAlarmZones { File("src/main/assets/${MeteoAlarmZones.ASSET}").inputStream() }

    private fun marseille() = ask("FR", 43.2965, 5.3698)

    private fun ask(country: String, lat: Double, lon: Double) =
        runBlocking { service.fetchAlerts(country, lat, lon, paris) }

    private fun feed(country: String, vararg entries: String) {
        answers["$FEED$country"] = 200 to """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:cap="urn:oasis:names:tc:emergency:cap:1.2">
            <title>MeteoAlarm</title>${entries.joinToString("")}</feed>
        """.trim()
    }

    private fun entry(id: String, area: String, expires: OffsetDateTime = end) = """
        <entry>
          ${area.replace("geocode>", "cap:geocode>")}
          <link title="x" href="https://meteoalarm.org?region=FR" hreflang="en"/>
          <cap:expires>$expires</cap:expires>
          <cap:message_type>Alert</cap:message_type>
          <cap:status>Actual</cap:status>
          <link type="application/cap+xml" href="${MeteoAlarmService.HOST}api/v1/warnings/$id"/>
        </entry>
    """

    private fun cap(id: String, vararg infos: String, sent: OffsetDateTime = start) {
        answers["/api/v1/warnings/$id"] = 200 to """
            <?xml version="1.0" encoding="utf-8" standalone="yes" ?>
            <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2"><sent>$sent</sent>${infos.joinToString("")}</alert>
        """.trim()
    }

    /** El idioma va también como evento, para saber cuál se ha elegido. */
    private fun info(
        language: String,
        level: String = "2; yellow; Moderate",
        type: String = "1; Wind",
        area: String = geocode("NUTS3", "FR824"),
    ) = """
        <info>
          <language>$language</language>
          <event>$language</event>
          <senderName>Météo-France</senderName>
          <onset>$start</onset>
          <expires>$end</expires>
          <parameter><valueName>awareness_level</valueName><value>$level</value></parameter>
          <parameter><valueName>awareness_type</valueName><value>$type</value></parameter>
          <area><areaDesc>Bouches-du-Rhône</areaDesc>$area</area>
        </info>
    """

    private fun geocode(type: String, code: String) =
        "<geocode><valueName>$type</valueName><value>$code</value></geocode>"

    private companion object {
        const val FEED = "/feeds/meteoalarm-legacy-atom-"
    }
}
