package com.nubo.nubo.domain.model

import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/**
 * Lee las horas de una respuesta de Open-Meteo.
 *
 * Vienen sin huso y con **un solo desfase para toda la respuesta**, el que rige
 * al pedirla (`utc_offset_seconds`). Si la zona cambia de hora por medio, las del
 * otro lado del cambio no son las del reloj de allí: van una hora corridas. Por
 * eso se pasan a instantes con ese desfase y solo entonces a la zona.
 */
internal class ResponseClock(json: JSONObject) {

    private val zone: ZoneId = zoneOf(json.optString("timezone"))

    private val offset: ZoneOffset? =
        if (json.isNull(OFFSET)) null else runCatching { ZoneOffset.ofTotalSeconds(json.getInt(OFFSET)) }.getOrNull()

    /** La hora de `2026-08-24T13:00` en el reloj de allí, o `null` si no se entiende. */
    fun at(raw: String?): ZonedDateTime? {
        if (raw.isNullOrBlank()) return null
        val local = try {
            LocalDateTime.parse(raw)
        } catch (_: DateTimeParseException) {
            return null
        }
        return if (offset == null) local.atZone(zone) else local.atOffset(offset).atZoneSameInstant(zone)
    }

    private companion object {
        const val OFFSET = "utc_offset_seconds"
    }
}
