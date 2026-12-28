package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.WeatherAlert
import java.time.LocalDateTime
import java.time.ZoneId
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Avisos meteorológicos de AEMET en formato CAP.
 *
 * Salen de su web, que no pide clave, en dos pasos: el RSS de cada área
 * (comunidad autónoma) enlaza un `tar.gz` con todos sus avisos, un CAP por
 * fichero. Así son dos peticiones por área, haya los avisos que haya; el
 * `robots.txt` de AEMET pide no pasar de dos cada diez segundos.
 *
 * Como vienen por área, hay que filtrar después mirando el `geocode` de cada
 * zona.
 */
open class AlertService(
    private val http: HttpClient = HttpClient(),
    /** Qué hora es en la zona del aviso. */
    private val now: (ZoneId) -> LocalDateTime = { LocalDateTime.now(it) },
) {
    /**
     * Los CAP de cada área. Dos ciudades de la misma comunidad piden lo mismo
     * y solo cambia el filtro, así que basta con bajarlos una vez.
     */
    private val areas = ConcurrentHashMap<String, SharedFetch<List<String>>>()

    private fun areaFetch(area: String) = areas.getOrPut(area) {
        SharedFetch(keepMillis = AREA_KEEP_MILLIS) { download(area) }
    }

    /**
     * Los CAP de un área, o `null` si no se han podido bajar.
     *
     * Un archivo ilegible lanza, y [SharedFetch] lo cuenta como fallo.
     */
    private suspend fun download(area: String): List<String>? {
        val rss = http.get("$RSS_URL/CAP_AFAC${area}_RSS.xml", timeoutSeconds = TIMEOUT_SECONDS)
        if (!rss.isSuccess) return null

        // Solo vale el archivo de esta área y en la web de AEMET.
        val url = Regex("""https://www\.aemet\.es/[\w./-]+_AFAC$area\.tar\.gz""")
            .find(rss.decodeText())?.value ?: return null
        val archive = http.get(url, timeoutSeconds = TIMEOUT_SECONDS)
        if (!archive.isSuccess) return null

        return TarGz.read(archive.bytes, MAX_AREA_BYTES).map { decodeText(it) }
    }

    /**
     * Avisos vigentes para una zona de aviso, o `null` si no se ha podido
     * preguntar.
     *
     * Nunca lanza: un fallo de AEMET no debe tumbar la pantalla del tiempo.
     * Pero sí se distingue de una respuesta vacía, que significa otra cosa —no
     * hay avisos— y es la única de las dos que debe sustituir a lo que ya se
     * sabía. Devolviendo lista vacía para ambas, cada fallo de AEMET borraba
     * los avisos que la ciudad ya tenía.
     */
    open suspend fun fetchAlerts(zonaAviso: String, zone: ZoneId): List<WeatherAlert>? {
        // Sin una zona con la forma que toca no se puede filtrar, y devolver
        // los de toda la comunidad sería peor que no devolver ninguno. No es
        // un fallo del servicio, pero tampoco una respuesta: no se ha llegado
        // a preguntar.
        if (!ZONA_AVISO.matches(zonaAviso)) return null

        // Los dos primeros dígitos de la zona son el área por la que pregunta
        // el servicio, así que no hace falta ninguna tabla aparte.
        val area = zonaAviso.take(2)

        val caps = areaFetch(area).get() ?: return null
        return parseCapAlerts(caps, zonaAviso, zone)
    }

    /**
     * Extrae los avisos de los CAP de un área.
     *
     * Solo conserva los de [zonaAviso], en español y de nivel distinto de
     * verde (que en el CAP de AEMET significa "sin aviso").
     *
     * Un CAP ilegible no invalida los demás. Si no se puede leer ninguno es un
     * fallo, `null`, y no «sin avisos»: un área tranquila también trae los
     * suyos, en verde.
     */
    internal fun parseCapAlerts(
        caps: List<String>,
        zonaAviso: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<WeatherAlert>? = caps
        .mapNotNull { cap -> runCatching { parseCap(cap, zonaAviso, zone) }.getOrNull() }
        .takeIf { it.isNotEmpty() }
        ?.flatten()

    private fun parseCap(cap: String, zonaAviso: String, zone: ZoneId): List<WeatherAlert> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            // El payload viene de un tercero: se cierran las entidades externas.
            runCatching {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
        }

        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(cap)))
        check(document.documentElement.tagName == "alert") { "No es un CAP" }

        val issued = WeatherAlert.parseDateTime(document.documentElement.childText("sent"), zone)
        val result = mutableListOf<WeatherAlert>()

        val infos = document.getElementsByTagName("info")
        for (i in 0 until infos.length) {
            val info = infos.item(i) as? Element ?: continue

            // Cada aviso se publica en varios idiomas; basta el español.
            val language = info.childText("language") ?: ""
            if (!language.startsWith("es")) continue

            parseInfoElement(info, zonaAviso, zone)?.let { result += it.copy(issued = issued) }
        }

        return result
    }

    private fun parseInfoElement(
        info: Element,
        zonaAviso: String,
        zone: ZoneId,
    ): WeatherAlert? {
        if (!matchesZona(info, zonaAviso)) return null

        // El nivel y la probabilidad viajan como <parameter> con nombre libre.
        var nivel = ""
        var probability = ""
        info.eachChild("parameter") { parameter ->
            val name = parameter.childText("valueName").orEmpty()
            val value = parameter.childText("value").orEmpty()
            if (name.contains("nivel", ignoreCase = true)) nivel = value
            if (name.contains("probabilidad", ignoreCase = true)) probability = value
        }

        // "verde" no es un aviso: significa que ese fenómeno está descartado.
        if (nivel.equals("verde", ignoreCase = true)) return null

        val event = info.childText("event").orEmpty()
        val headline = info.childText("headline").orEmpty()
        if (event.isEmpty() && headline.isEmpty()) return null

        val alert = WeatherAlert(
            nivel = nivel,
            event = event,
            headline = headline,
            description = info.childText("description").orEmpty(),
            instruction = info.childText("instruction").orEmpty(),
            areaDescription = info.firstChild("area")?.childText("areaDesc").orEmpty(),
            onset = WeatherAlert.parseDateTime(info.childText("onset"), zone),
            expires = WeatherAlert.parseDateTime(info.childText("expires"), zone),
            probability = probability,
            sender = info.childText("senderName")?.ifEmpty { null },
        )

        return alert.takeIf { it.isActiveAt(now(zone)) }
    }

    /**
     * Comprueba si el aviso cubre exactamente la zona del municipio.
     *
     * La comparación es de igualdad, no de prefijo. Filtrando por los cuatro
     * primeros dígitos —área y provincia— entraban los avisos de **todas** las
     * zonas de la provincia: A Coruña tiene cuatro, y a un municipio del
     * interior le llegaban los avisos costeros de las otras tres.
     *
     * Los avisos costeros no van a la zona terrestre sino a su franja de
     * costa, que AEMET codifica como la misma zona con una `C` detrás
     * (`711501` → `711501C`, "Costa - Noroeste de A Coruña"). Comparando solo
     * con la zona terrestre no casaba ninguno, y un temporal naranja en todo el
     * litoral gallego no aparecía en ningún municipio de la costa. Sigue
     * siendo igualdad, contra dos valores exactos: las zonas de interior no
     * tienen franja costera, así que a ellas no les llega nada nuevo.
     */
    private fun matchesZona(info: Element, zonaAviso: String): Boolean {
        val accepted = setOf(zonaAviso, zonaAviso + COASTAL_SUFFIX)
        var matches = false
        info.eachChild("area") { area ->
            area.eachChild("geocode") { geocode ->
                if (geocode.childText("value") in accepted) matches = true
            }
        }
        return matches
    }

    private companion object {
        const val RSS_URL = "https://www.aemet.es/documentos_d/eltiempo/prediccion/avisos/rss"

        const val TIMEOUT_SECONDS = 10L

        /** El área mayor, Castilla y León, ocupa medio mega en un día tranquilo. */
        const val MAX_AREA_BYTES = 16 * 1024 * 1024

        /** Lo justo para una tanda de refresco, también si va ciudad por ciudad. */
        const val AREA_KEEP_MILLIS = 2 * 60_000L

        /** Área (2) + provincia (2) + zona (2). */
        val ZONA_AVISO = Regex("""\d{6}""")

        /**
         * Sufijo de la franja costera de una zona. Comprobado contra el CAP
         * nacional: las 51 zonas costeras de España lo llevan, es el único
         * sufijo que aparece y todas tienen su gemela en la lista de municipios.
         */
        const val COASTAL_SUFFIX = "C"
    }
}

// ── Utilidades mínimas sobre el DOM ─────────────────────────────────────────

/** Texto del primer descendiente con ese nombre, o `null`. */
internal fun Element.childText(tag: String): String? =
    firstChild(tag)?.textContent?.trim()

internal fun Element.firstChild(tag: String): Element? {
    val nodes = getElementsByTagName(tag)
    for (i in 0 until nodes.length) {
        val node = nodes.item(i)
        if (node.nodeType == Node.ELEMENT_NODE) return node as Element
    }
    return null
}

internal inline fun Element.eachChild(tag: String, action: (Element) -> Unit) {
    val nodes = getElementsByTagName(tag)
    for (i in 0 until nodes.length) {
        (nodes.item(i) as? Element)?.let(action)
    }
}
