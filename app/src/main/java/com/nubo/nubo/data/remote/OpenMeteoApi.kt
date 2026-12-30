package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.ErrorReason
import org.json.JSONObject
import java.io.IOException

/**
 * Error al hablar con Open-Meteo.
 *
 * Lleva el **motivo** y no una frase: el texto se resuelve en la interfaz, que
 * es la única capa que puede traducirlo.
 */
class OpenMeteoException(
    val reason: ErrorReason,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : Exception(reason.name, cause)

/**
 * Predicción de Open-Meteo.
 *
 * Se pide todo —horas y días— en una sola llamada, y se devuelve el JSON crudo
 * porque la caché en disco lo guarda tal cual para no tener que reparsear ni
 * mantener dos formatos.
 */
class OpenMeteoApi(private val http: HttpClient = HttpClient()) {

    suspend fun fetchForecast(lat: Double, lon: Double): JSONObject {
        val url = buildString {
            append(BASE_URL)
            append("/forecast?latitude=").append(lat)
            append("&longitude=").append(lon)
            append("&hourly=").append(HOURLY_FIELDS)
            append("&daily=").append(DAILY_FIELDS)
            // Ayer, para comparar su máxima con la de hoy.
            append("&past_days=1")
            // Las horas vienen con el desfase que rige ahora allí, también las
            // posteriores a un cambio de hora: las corrige `ResponseClock`.
            append("&timezone=auto")
        }

        val response = try {
            http.get(url, timeoutSeconds = TIMEOUT_SECONDS)
        } catch (e: IOException) {
            throw OpenMeteoException(ErrorReason.NETWORK, cause = e)
        }

        if (!response.isSuccess) {
            throw OpenMeteoException(ErrorReason.SERVER, response.code)
        }

        return try {
            JSONObject(response.decodeText())
        } catch (e: Exception) {
            throw OpenMeteoException(ErrorReason.UNREADABLE, cause = e)
        }
    }

    /**
     * Lluvia de las próximas horas de cuarto en cuarto de hora, solo donde es un dato real.
     *
     * Se pide un modelo concreto porque el de por defecto reparte la hora en cuatro
     * partes iguales en casi todo el mundo, España incluida, y no avisa. Fuera de su
     * zona contesta con un error o con todo a `null`.
     */
    suspend fun fetchRain(lat: Double, lon: Double): JSONObject {
        val url = buildString {
            append(BASE_URL)
            append("/forecast?latitude=").append(lat)
            append("&longitude=").append(lon)
            append("&minutely_15=precipitation,snowfall")
            append("&models=").append(RAIN_MODEL)
            append("&forecast_minutely_15=").append(RAIN_STEPS)
            append("&timezone=auto")
        }

        // Comparte servidor con la previsión, y un fallo de esta no puede frenarla.
        val response = http.get(url, timeoutSeconds = TIMEOUT_SECONDS, optional = true)
        if (!response.isSuccess) {
            throw OpenMeteoException(ErrorReason.SERVER, response.code)
        }

        return JSONObject(response.decodeText())
    }

    private companion object {
        const val BASE_URL = "https://api.open-meteo.com/v1"
        const val TIMEOUT_SECONDS = 10L

        /** AROME, de Météo-France: Europa occidental, y de España, menos el sur y Canarias. */
        const val RAIN_MODEL = "meteofrance_arome_france_hd_15min"

        /** Seis horas, hasta donde llega cada tanda del modelo. */
        const val RAIN_STEPS = 24

        // `apparent_temperature` y `uv_index` vienen en esta misma llamada:
        // alimentan la tarjeta de condiciones actuales sin coste de red. La
        // calidad del aire, en cambio, vive en otro endpoint (`AirQualityApi`).
        const val HOURLY_FIELDS =
            "temperature_2m,relative_humidity_2m,precipitation_probability," +
                "weather_code,wind_speed_10m,wind_direction_10m,is_day,dew_point_2m," +
                "apparent_temperature,uv_index,wind_gusts_10m,precipitation"

        // A partir de `uv_index_max`, alimentan el desplegable de cada día. Cubren los
        // siete días y viajan en esta misma petición: el resumen diario sí
        // existe para todos ellos, a diferencia del aire.
        const val DAILY_FIELDS =
            "weather_code,temperature_2m_max,temperature_2m_min," +
                "precipitation_probability_max,uv_index_max," +
                "apparent_temperature_max,apparent_temperature_min," +
                "relative_humidity_2m_mean,precipitation_sum,wind_gusts_10m_max"
    }
}
