package com.nubo.nubo.data.remote

import android.os.LocaleList
import android.util.Xml
import com.nubo.nubo.domain.geo.Outline
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Avisos de los países que publican en MeteoAlarm.
 *
 * Son dos pasos: el feed del país dice qué avisos hay y a qué zona van, y cada
 * aviso trae aparte su CAP, con el nivel, el fenómeno y los textos en cada
 * idioma. Solo se baja el CAP de los que tocan a la ciudad.
 *
 * La zona viene como código o como polígono, según el país; a veces, de las dos
 * formas en el mismo feed.
 */
open class MeteoAlarmService(
    private val http: HttpClient,
    private val zones: MeteoAlarmZones,
    /** Idiomas del móvil, por orden: «es-ES», «sr-Latn-RS»… */
    private val languages: () -> List<String> = {
        LocaleList.getDefault().toLanguageTags().split(',')
    },
) {
    private class Country(val feed: SharedFetch<List<FeedEntry>>) {
        /** CAP de cada aviso del feed, por su URL. */
        val caps = ConcurrentHashMap<String, SharedFetch<String>>()

        /** Los que dieron 404. Si el feed siguiente aún los lista, se vuelven a pedir. */
        val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }

    private val countries = ConcurrentHashMap<String, Country>()

    /**
     * Avisos vigentes en un punto, o `null` si no se ha podido preguntar.
     *
     * Como en [AlertService.fetchAlerts], no lanza y distingue el fallo de la
     * respuesta vacía. Si falta un solo CAP también es un fallo: dar el resto
     * por buenos borraría un aviso que sigue en pie.
     */
    open suspend fun fetchAlerts(
        countryCode: String,
        lat: Double,
        lon: Double,
        zone: ZoneId,
    ): List<WeatherAlert>? = withContext(Dispatchers.Default) {
        try {
            val slug = FEEDS[countryCode] ?: return@withContext null
            val country = country(slug)
            val entries = country.feed.get() ?: return@withContext null
            val codes = zones.codesAt(countryCode, lat, lon)

            val urls = entries
                .filter { it.isCurrent() && it.area.covers(codes, lat, lon) }
                .map { it.capUrl }
                .distinct()

            val bodies = coroutineScope {
                urls.map { async { country.cap(it).get() } }.awaitAll()
            }
            if (bodies.any { it == null }) return@withContext null

            bodies.filterNotNull()
                .filter { it != WITHDRAWN }
                .flatMap { parseCap(it, codes, lat, lon, zone) }
                // Reemitido sin cambios es el mismo aviso: queda el último.
                .groupBy { it.copy(issued = null) }
                .map { (alert, copies) -> alert.copy(issued = copies.mapNotNull { it.issued }.maxOrNull()) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun country(slug: String): Country = countries.getOrPut(slug) {
        lateinit var country: Country
        country = Country(
            SharedFetch(keepMillis = FEED_KEEP_MILLIS) {
                val result = http.get("$FEED_URL$slug", timeoutSeconds = TIMEOUT_SECONDS)
                if (!result.isSuccess) return@SharedFetch null
                parseFeed(result.bytes).also { entries ->
                    // Un CAP no cambia; sobra cuando su aviso sale del feed.
                    country.caps.keys.retainAll(entries.map { it.capUrl }.toSet())
                    country.caps.keys.removeAll(country.missing)
                    country.missing.clear()
                }
            },
        )
        country
    }

    private fun Country.cap(url: String) = caps.getOrPut(url) {
        SharedFetch(keepMillis = CAP_KEEP_MILLIS) {
            val result = http.get(url, timeoutSeconds = TIMEOUT_SECONDS)
            when {
                result.isSuccess -> String(result.bytes, Charsets.UTF_8)
                // Retirado entre la descarga del feed y la del aviso.
                result.code == 404 || result.code == 410 -> WITHDRAWN.also { missing += url }
                else -> null
            }
        }
    }

    // ── Feed ────────────────────────────────────────────────────────────────

    /** Dónde rige un aviso: códigos «TIPO:CÓDIGO», polígonos o las dos cosas. */
    internal class Area(val codes: Set<String>, val polygons: List<Outline>) {
        fun covers(
            pointCodes: Set<String>,
            lat: Double,
            lon: Double,
            polygonRules: Boolean = false,
        ): Boolean {
            if (polygons.any { it.contains(lat, lon) }) return true
            return !(polygonRules && polygons.isNotEmpty()) && codes.any { it in pointCodes }
        }
    }

    internal class FeedEntry(val capUrl: String, val area: Area, val expires: OffsetDateTime?) {
        /** El feed conserva un tiempo los caducados. */
        fun isCurrent(): Boolean = expires == null || expires.isAfter(OffsetDateTime.now())
    }

    /** Leído de corrido y no como árbol: el de Alemania pasa de 1 MB. */
    internal fun parseFeed(xml: ByteArray): List<FeedEntry> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xml), null)

        parser.nextTag()
        // Una página de error también puede ser XML válido, y sin avisos.
        parser.require(XmlPullParser.START_TAG, null, "feed")

        val entries = mutableListOf<FeedEntry>()
        // El de Android da por acabado un XML cortado sin quejarse, y faltarían avisos.
        while (parser.next() != XmlPullParser.END_TAG || parser.name != "feed") {
            check(parser.eventType != XmlPullParser.END_DOCUMENT) { CUT_FEED }
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "entry") {
                parseEntry(parser)?.let { entries += it }
            }
        }
        return entries
    }

    private fun parseEntry(parser: XmlPullParser): FeedEntry? {
        val codes = mutableSetOf<String>()
        val polygons = mutableListOf<Outline>()
        var codeType = ""
        var capUrl: String? = null
        var expires: OffsetDateTime? = null
        var published = true

        while (parser.next() != XmlPullParser.END_TAG || parser.name != "entry") {
            check(parser.eventType != XmlPullParser.END_DOCUMENT) { CUT_FEED }
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "link" -> if (parser.getAttributeValue(null, "type") == CAP_TYPE) {
                    // La dirección sale del propio feed: solo se sigue a su casa.
                    capUrl = parser.getAttributeValue(null, "href")?.takeIf { it.startsWith(HOST) }
                }
                "valueName" -> codeType = parser.nextText().trim()
                "value" -> codes += "$codeType:${parser.nextText().trim()}"
                "cap:polygon" -> Outline.fromCap(parser.nextText())?.let { polygons += it }
                "cap:expires" -> {
                    val text = parser.nextText().trim()
                    expires = runCatching { OffsetDateTime.parse(text) }.getOrNull()
                }
                "cap:status" -> if (parser.nextText().trim() != "Actual") published = false
                "cap:message_type" -> if (parser.nextText().trim() == "Cancel") published = false
            }
        }

        return capUrl?.takeIf { published }
            ?.let { FeedEntry(it, Area(codes, polygons), expires) }
    }

    // ── CAP ─────────────────────────────────────────────────────────────────

    /**
     * Avisos de un CAP que rigen en el punto, en un solo idioma.
     *
     * Cada `<info>` es un idioma y, a veces, también un tramo de horas o de
     * zonas, así que de los que tocan se quedan todos los del idioma elegido.
     */
    internal fun parseCap(
        xml: String,
        codes: Set<String>,
        lat: Double,
        lon: Double,
        zone: ZoneId,
    ): List<WeatherAlert> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature(DISALLOW_DOCTYPE, true) }
        }
        val document = factory.newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        check(document.documentElement.tagName == "alert") { "No es un CAP" }
        val issued = WeatherAlert.parseDateTime(document.documentElement.childText("sent"), zone)

        val here = document.getElementsByTagName("info").let { infos ->
            (0 until infos.length).mapNotNull { infos.item(it) as? Element }
        }.mapNotNull { info ->
            // El polígono puede ser solo un trozo de la zona del código.
            var polygonRules = false
            info.eachChild("parameter") {
                if (it.childText("valueName") == "use_polygon_over_geocode") {
                    polygonRules = it.childText("value").toBoolean()
                }
            }
            var areaName: String? = null
            info.eachChild("area") { area ->
                if (areaName == null && area.toArea().covers(codes, lat, lon, polygonRules)) {
                    areaName = area.childText("areaDesc").orEmpty()
                }
            }
            areaName?.let { info to it }
        }

        val chosen = chooseLanguage(here.map { (info, _) -> info.languageTag() })
        val now = LocalDateTime.now(zone)
        return here
            .filter { (info, _) -> info.languageTag() == chosen }
            .mapNotNull { (info, areaName) -> toAlert(info, areaName, issued, zone) }
            .filter { it.isActiveAt(now) }
    }

    /** El primero de los del móvil que esté; si no, inglés; si tampoco, el que haya. */
    private fun chooseLanguage(available: List<String>): String? {
        fun find(wanted: String): String? {
            val same = available.filter { languageOf(it) == languageOf(wanted) }
            // Serbia publica en cirílico y en latino.
            return same.firstOrNull { scriptOf(it) == scriptOf(wanted) } ?: same.firstOrNull()
        }
        return (languages() + "en").firstNotNullOfOrNull(::find) ?: available.firstOrNull()
    }

    /** Android distingue los dos noruegos y ha usado el código antiguo del hebreo. */
    private fun languageOf(tag: String): String =
        when (val language = tag.lowercase().substringBefore('-')) {
            "nb", "nn" -> "no"
            "iw" -> "he"
            else -> language
        }

    private fun scriptOf(tag: String): String? =
        tag.lowercase().split('-').drop(1).firstOrNull { it.length == 4 }

    /** El estándar CAP da por inglés lo que no declara idioma. */
    private fun Element.languageTag(): String =
        childText("language")?.lowercase()?.takeIf { it.isNotEmpty() } ?: "en-us"

    private fun Element.toArea(): Area {
        val codes = mutableSetOf<String>()
        val polygons = mutableListOf<Outline>()
        eachChild("geocode") { codes += "${it.childText("valueName")}:${it.childText("value")}" }
        eachChild("polygon") { polygon ->
            Outline.fromCap(polygon.textContent)?.let { polygons += it }
        }
        return Area(codes, polygons)
    }

    private fun toAlert(
        info: Element,
        areaName: String,
        issued: LocalDateTime?,
        zone: ZoneId,
    ): WeatherAlert? {
        // «2; yellow; Moderate» y «1; Wind»: cada país escribe el texto a su
        // manera, así que solo cuenta el número.
        var level: Int? = null
        var type: Int? = null
        info.eachChild("parameter") { parameter ->
            val number = parameter.childText("value")?.substringBefore(';')?.trim()?.toIntOrNull()
            when (parameter.childText("valueName")) {
                "awareness_level" -> level = number
                "awareness_type" -> type = number
            }
        }

        // El 1 es verde: ese fenómeno está descartado.
        val nivel = LEVELS[level] ?: return null

        return WeatherAlert(
            nivel = nivel,
            event = info.childText("event").orEmpty(),
            headline = info.childText("headline").orEmpty(),
            description = info.childText("description").orEmpty(),
            instruction = info.childText("instruction").orEmpty(),
            areaDescription = areaName,
            onset = WeatherAlert.parseDateTime(
                info.childText("onset") ?: info.childText("effective"),
                zone,
            ),
            expires = WeatherAlert.parseDateTime(info.childText("expires"), zone),
            probability = "",
            publishedType = TYPES[type] ?: AlertType.GENERIC,
            issued = issued,
            sender = info.childText("senderName")?.ifEmpty { null },
        )
    }

    internal companion object {
        const val HOST = "https://feeds.meteoalarm.org/"
        const val FEED_URL = "${HOST}feeds/meteoalarm-legacy-atom-"

        private const val CAP_TYPE = "application/cap+xml"
        private const val DISALLOW_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl"
        private const val TIMEOUT_SECONDS = 15L

        /** Lo justo para una tanda de refresco, como el de cada área de AEMET. */
        private const val FEED_KEEP_MILLIS = 2 * 60_000L
        private const val CAP_KEEP_MILLIS = 60 * 60_000L

        /** Marca de un aviso que ya no existe; no es un fallo. */
        private const val WITHDRAWN = ""
        private const val CUT_FEED = "Feed cortado"

        /** Con los nombres de AEMET, que son los que entiende [WeatherAlert]. */
        private val LEVELS = mapOf(2 to "amarillo", 3 to "naranja", 4 to "rojo")

        /** `awareness_type` del perfil CAP de MeteoAlarm. La sequía no tiene familia. */
        private val TYPES = mapOf(
            1 to AlertType.WIND,
            2 to AlertType.SNOW,
            3 to AlertType.THUNDERSTORM,
            4 to AlertType.FOG,
            5 to AlertType.TEMPERATURE,
            6 to AlertType.TEMPERATURE,
            7 to AlertType.COASTAL,
            8 to AlertType.FIRE,
            9 to AlertType.AVALANCHE,
            10 to AlertType.RAIN,
            12 to AlertType.FLOOD,
            13 to AlertType.RAIN,
            14 to AlertType.COASTAL,
        )

        /** Feed de cada país de `METEOALARM_COUNTRIES`. */
        val FEEDS = mapOf(
            "AD" to "andorra",
            "AT" to "austria",
            "BA" to "bosnia-herzegovina",
            "BE" to "belgium",
            "BG" to "bulgaria",
            "CH" to "switzerland",
            "CY" to "cyprus",
            "CZ" to "czechia",
            "DE" to "germany",
            "DK" to "denmark",
            "EE" to "estonia",
            "FI" to "finland",
            "FR" to "france",
            "GB" to "united-kingdom",
            "GR" to "greece",
            "HR" to "croatia",
            "HU" to "hungary",
            "IE" to "ireland",
            "IL" to "israel",
            "IS" to "iceland",
            "IT" to "italy",
            "LT" to "lithuania",
            "LU" to "luxembourg",
            "LV" to "latvia",
            "MD" to "moldova",
            "ME" to "montenegro",
            "MK" to "republic-of-north-macedonia",
            "MT" to "malta",
            "NL" to "netherlands",
            "NO" to "norway",
            "PL" to "poland",
            "PT" to "portugal",
            "RO" to "romania",
            "RS" to "serbia",
            "SE" to "sweden",
            "SI" to "slovenia",
            "SK" to "slovakia",
            "UA" to "ukraine",
        )
    }
}
