package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.ErrorReason
import org.json.JSONObject

/** Lo que dice el modelo marino de un punto. */
data class MarineFacts(val seaNearby: Boolean, val elevation: Double?)

/**
 * Oleaje de Open-Meteo, usado solo para saber **si hay mar al lado**.
 *
 * Tierra adentro el modelo responde bien pero con la altura de ola nula. No hace
 * falta más que una consulta por ubicación: el mar no se mueve.
 */
class MarineApi(private val http: HttpClient = HttpClient()) {

    /** Lanza si no se ha podido preguntar, que no es lo mismo que no haber mar. */
    suspend fun fetch(lat: Double, lon: Double): MarineFacts {
        val response = http.get(
            "$BASE_URL?latitude=$lat&longitude=$lon&current=wave_height",
            timeoutSeconds = TIMEOUT_SECONDS,
        )
        if (!response.isSuccess) throw OpenMeteoException(ErrorReason.SERVER, response.code)
        return parse(JSONObject(response.decodeText()))
    }

    internal companion object {
        const val BASE_URL = "https://marine-api.open-meteo.com/v1/marine"
        const val TIMEOUT_SECONDS = 10L

        fun parse(json: JSONObject): MarineFacts {
            val current = json.optJSONObject("current")
            return MarineFacts(
                seaNearby = current != null && !current.isNull("wave_height"),
                elevation = json.optDouble("elevation").takeIf { !it.isNaN() },
            )
        }
    }
}
