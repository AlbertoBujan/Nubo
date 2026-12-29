package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.ErrorReason
import org.json.JSONObject

/**
 * Ensemble de Open-Meteo: la misma previsión calculada decenas de veces.
 *
 * Solo sirve para saber cuánto se separan unas de otras, que es lo incierto que
 * es cada día. Va en otro servidor que la predicción y es prescindible, como la
 * calidad del aire.
 */
class EnsembleApi(private val http: HttpClient = HttpClient()) {

    suspend fun fetchSpread(lat: Double, lon: Double): JSONObject {
        val url = buildString {
            append(BASE_URL)
            append("?latitude=").append(lat)
            append("&longitude=").append(lon)
            append("&daily=temperature_2m_max,temperature_2m_min")
            append("&models=").append(MODEL)
            append("&forecast_days=").append(FORECAST_DAYS)
            append("&timezone=auto")
        }

        val response = http.get(url, timeoutSeconds = TIMEOUT_SECONDS)
        if (!response.isSuccess) {
            throw OpenMeteoException(ErrorReason.SERVER, response.code)
        }

        return JSONObject(response.decodeText())
    }

    private companion object {
        const val BASE_URL = "https://ensemble-api.open-meteo.com/v1/ensemble"

        /** El del ECMWF: 51 cálculos y cobertura mundial. */
        const val MODEL = "ecmwf_ifs025"
        const val FORECAST_DAYS = 7
        const val TIMEOUT_SECONDS = 10L
    }
}
