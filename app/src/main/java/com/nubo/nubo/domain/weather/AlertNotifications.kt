package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.WeatherAlert
import java.time.LocalDateTime

/**
 * Qué avisos hay que anunciar y cuáles ya se anunciaron.
 *
 * La tarea de fondo vuelve a descargar los mismos avisos cada pocas horas, y un
 * aviso de nieve dura días: sin memoria, el teléfono repetiría la misma alerta
 * en cada vuelta hasta que caducase. Por eso se guarda una **clave** por aviso
 * ya notificado y aquí se restan.
 *
 * Todo esto es aritmética sobre datos, sin Android, y por eso se puede probar
 * sin instrumentación. Lo que sí necesita ayuda de fuera es el "ahora": las
 * horas del aviso están en la zona del sitio, no en la del teléfono.
 */
object AlertNotifications {

    /**
     * Identidad de un aviso a efectos de no repetirlo.
     *
     * AEMET no publica un identificador estable entre descargas, así que la
     * clave se compone de lo que define al aviso: dónde, qué, de qué nivel y
     * para cuándo. Incluir el final es lo que hace que **prorrogar** un aviso
     * cuente como aviso nuevo — que es justo lo que se quiere avisar —, mientras
     * que volver a descargar el mismo no.
     *
     * Los de MeteoAlarm llevan la familia en vez de los textos, que cambian con
     * el idioma del móvil, y sus horas se comparan aparte: ver [isAnnounced].
     */
    fun keyOf(locationId: String, alert: WeatherAlert): String {
        val what = alert.publishedType?.let { listOf(it.name) }
            ?: listOf(alert.event.lowercase(), alert.areaDescription.lowercase())
        return (
            listOf(locationId, alert.nivel.lowercase()) + what +
                listOf(alert.onset?.toString().orEmpty(), alert.expires?.toString().orEmpty())
            ).joinToString("|")
    }

    /**
     * Si el aviso, o una versión anterior suya, ya se anunció.
     *
     * Algunos países de MeteoAlarm reemiten el mismo aviso varias veces al día y
     * recalculan el comienzo, el final o los dos, sin decir siempre a cuál
     * sustituye. Por eso ahí vale como el mismo cualquiera de igual familia y
     * nivel cuyas horas se solapen: prorrogarlo no suena, y subir de nivel sí.
     */
    private fun isAnnounced(key: String, alert: WeatherAlert, notified: Set<String>): Boolean {
        if (key in notified) return true
        if (alert.publishedType == null) return false

        val same = key.split('|').dropLast(2)
        return notified.any { other ->
            val parts = other.split('|')
            if (parts.dropLast(2) != same) return@any false
            val (onset, expires) = parts.takeLast(2).map { WeatherAlert.parseDateTime(it) }
            // Sin una de las horas, por ese lado no hay límite.
            (onset == null || alert.expires == null || onset < alert.expires) &&
                (expires == null || alert.onset == null || alert.onset < expires)
        }
    }

    /**
     * Avisos vigentes de [locationId] que todavía no se han anunciado.
     *
     * Los caducados no entran aunque nunca se anunciaran: una tarea que corre
     * cada doce horas se despierta a menudo con avisos que ya pasaron, y avisar
     * de una tormenta de ayer solo enseña a ignorar las notificaciones.
     */
    fun pending(
        locationId: String,
        alerts: List<WeatherAlert>,
        alreadyNotified: Set<String>,
        now: LocalDateTime,
    ): List<WeatherAlert> = alerts
        .filter { it.isActiveAt(now) }
        .filterNot { isAnnounced(keyOf(locationId, it), it, alreadyNotified) }

    /**
     * La memoria después de anunciar los avisos de una ciudad que ha contestado.
     *
     * De esa ciudad quedan solo los vigentes: sin podar, el conjunto crecería
     * para siempre dentro de DataStore. Los de las demás no se tocan. Podarlos
     * todos con lo que hubiera contestado olvidaba los de una ciudad caída, y al
     * volver el servicio sonaban otra vez como nuevos.
     */
    fun remember(
        notified: Set<String>,
        locationId: String,
        alerts: List<WeatherAlert>,
        now: LocalDateTime,
    ): Set<String> =
        notified.filterNot { cityOf(it) == locationId }.toSet() +
            alerts.filter { it.isActiveAt(now) }.map { keyOf(locationId, it) }

    /** Olvida lo anunciado de ciudades que ya no están guardadas. */
    fun forgetOthers(notified: Set<String>, locationIds: Set<String>): Set<String> =
        notified.filter { cityOf(it) in locationIds }.toSet()

    private fun cityOf(key: String) = key.substringBefore('|')
}
