package com.nubo.nubo.data.repository

import com.nubo.nubo.data.location.LocationService
import com.nubo.nubo.data.orNull
import com.nubo.nubo.data.remote.AlertService
import com.nubo.nubo.data.remote.AemetZoneService
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.remote.GeocodingApi
import com.nubo.nubo.data.remote.MeteoAlarmService
import com.nubo.nubo.data.remote.AirQualityApi
import com.nubo.nubo.data.remote.EnsembleApi
import com.nubo.nubo.data.remote.OpenMeteoApi
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.remote.ReverseGeocodingApi
import com.nubo.nubo.domain.geo.coarse
import com.nubo.nubo.domain.model.AirQualityForecast
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.DailySpread
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.RainStep
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.model.hasAlertSource
import com.nubo.nubo.domain.model.zoneOf
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Predicción resuelta.
 *
 * Incluye el JSON crudo porque la caché lo persiste tal cual, sin reparsear.
 */
data class WeatherForecastResult(
    val daily: List<DailyForecast>,
    val hourly: List<HourlyForecast>,
    val rawJson: JSONObject,
    /** Zona horaria IANA del sitio, tal y como la devuelve Open-Meteo. */
    val timeZone: String? = null,
    /** Serie horaria de calidad del aire; vacía si su endpoint falló. */
    val airQuality: List<AirQualityForecast> = emptyList(),
    /** JSON crudo de la calidad del aire, para la caché. `null` si falló o vino sin datos. */
    val airQualityRawJson: JSONObject? = null,
    /** Lo incierto que es cada día; vacía si el ensemble falló. */
    val spread: List<DailySpread> = emptyList(),
    /** JSON crudo del ensemble, para la caché. `null` si falló o vino sin datos. */
    val spreadRawJson: JSONObject? = null,
    /** Lluvia por cuartos de hora; vacía si falló o si allí no hay dato. */
    val rain: List<RainStep> = emptyList(),
    /** JSON crudo de esa lluvia, para la caché. `null` si no la hay. */
    val rainRawJson: JSONObject? = null,
)

class WeatherRepositoryException(val reason: ErrorReason) : Exception(reason.name)

// ── Localización ────────────────────────────────────────────────────────────

interface LocationRepository {
    /** Localizaciones cuyo nombre casa con [query], en todo el mundo. Lanza si no se ha podido buscar. */
    suspend fun searchByName(query: String): List<SavedLocation>

    /** Sitio habitado más cercano a unas coordenadas, o `null` si no se sabe cuál es. */
    suspend fun findNearest(lat: Double, lon: Double): SavedLocation?

    suspend fun getCurrentPosition(): Coordinates

    /**
     * Zona de aviso de AEMET de una localización española, o `null` si está
     * fuera de España **o si no se ha podido resolver**, porque le faltan las
     * coordenadas o su código INE ya no existe. Quien llame tiene que saber de
     * cuál de las dos se trata, y para eso mira primero el país. Ver
     * [AemetZoneService].
     */
    suspend fun zonaAvisoFor(location: SavedLocation): String?

    /**
     * Completa una localización guardada en el formato anterior, que solo
     * tenía el código INE, con sus coordenadas y su zona horaria.
     */
    suspend fun resolveLegacy(location: SavedLocation): SavedLocation?
}

class LocationRepositoryImpl(
    private val geocoding: GeocodingApi,
    private val reverseGeocoding: ReverseGeocodingApi,
    private val zoneService: AemetZoneService,
    private val locationService: LocationService,
    /** Guarda la zona de aviso ya resuelta de una ciudad. */
    private val rememberZone: suspend (locationId: String, zone: String) -> Unit,
) : LocationRepository {

    override suspend fun searchByName(query: String) = geocoding.search(query)

    override suspend fun findNearest(lat: Double, lon: Double) =
        reverseGeocoding.findPlace(lat, lon)

    override suspend fun getCurrentPosition() = locationService.getCurrentPosition()

    override suspend fun zonaAvisoFor(location: SavedLocation): String? {
        if (!location.isInSpain) return null
        // Ya resuelta: no hace falta leer la lista de municipios.
        location.zonaAviso?.let { return it }

        return resolveZone(location)?.also { rememberZone(location.locationId, it) }
    }

    private suspend fun resolveZone(location: SavedLocation): String? {
        // Las guardadas de siempre llevan el código INE, que da la zona
        // exacta; las que vienen de Open-Meteo hay que resolverlas por
        // cercanía, que es lo más fino que se puede hacer sin ese código.
        if (location.isLegacyIne) return zoneService.zonaForIne(location.locationId)

        val lat = location.lat ?: return null
        val lon = location.lon ?: return null
        return zoneService.zonaNear(lat, lon)
    }

    override suspend fun resolveLegacy(location: SavedLocation): SavedLocation? {
        if (!location.isLegacyIne) return null

        val coords = zoneService.coordinatesForIne(location.locationId) ?: return null
        return location.copy(
            lat = coarse(coords.lat),
            lon = coarse(coords.lon),
            countryCode = SPAIN,
            timeZone = spanishZoneFor(location.locationId),
        )
    }

    private companion object {
        const val SPAIN = "ES"

        /** Provincias INE de Las Palmas y Santa Cruz de Tenerife. */
        val CANARY_PROVINCES = setOf("35", "38")

        /**
         * España tiene dos husos, y la app llevaba desde siempre asumiendo
         * uno: quien mirase Canarias desde la península veía las horas
         * corridas sesenta minutos.
         */
        fun spanishZoneFor(ineId: String): String =
            if (ineId.take(2) in CANARY_PROVINCES) "Atlantic/Canary" else "Europe/Madrid"
    }
}

// ── Tiempo ──────────────────────────────────────────────────────────────────

interface WeatherRepository {
    suspend fun getForecast(location: SavedLocation): WeatherForecastResult
}

class WeatherRepositoryImpl(
    private val api: OpenMeteoApi = OpenMeteoApi(),
    private val airQualityApi: AirQualityApi = AirQualityApi(),
    private val ensembleApi: EnsembleApi = EnsembleApi(),
    private val limitMillis: Long = FORECAST_LIMIT_MILLIS,
) : WeatherRepository {

    override suspend fun getForecast(location: SavedLocation): WeatherForecastResult =
        coroutineScope {
            val lat = location.lat
            val lon = location.lon
            if (lat == null || lon == null) {
                throw WeatherRepositoryException(ErrorReason.NO_COORDINATES)
            }

            // Las cuatro peticiones salen a la vez: encadenarlas duplicaría el
            // tiempo de refresco de cada ciudad por datos secundarios.
            val forecastJob = async { withTimeoutOrNull(limitMillis) { api.fetchForecast(lat, lon) } }
            val airJob = async {
                withTimeoutOrNull(limitMillis) {
                    orNull { airQualityApi.fetchAirQuality(lat, lon) }
                }
            }
            val spreadJob = async {
                withTimeoutOrNull(limitMillis) {
                    orNull { ensembleApi.fetchSpread(lat, lon) }
                }
            }

            val rainJob = async {
                withTimeoutOrNull(limitMillis) {
                    orNull { api.fetchRain(lat, lon) }
                }
            }

            val rawJson = forecastJob.await() ?: throw OpenMeteoException(ErrorReason.NETWORK)
            // La calidad del aire es prescindible: si su endpoint cae, la
            // predicción sigue llegando y la casilla queda vacía.
            val airJson = airJob.await()
            // Con la previsión ya en la mano, estos dos solo tienen un margen corto,
            // y es el mismo para ambos.
            val (spreadJson, rainJson) = listOf(spreadJob, rainJob).map { job ->
                async { withTimeoutOrNull(EXTRAS_GRACE_MILLIS) { job.await() }.also { job.cancel() } }
            }.awaitAll()

            // La zona horaria de la respuesta manda sobre la del buscador: es
            // la que corresponde a las marcas de tiempo que vienen en este JSON.
            val timeZone = rawJson.optString("timezone").takeIf { it.isNotBlank() }

            // Un 200 puede venir sin las series: darlo por bueno vaciaría la
            // ciudad y pisaría la caché. Un hueco suelto sí se acepta.
            val daily = DailyForecast.fromOpenMeteoJson(rawJson)
            val hourly = HourlyForecast.fromOpenMeteoJson(rawJson)
            // Ayer también viene, y él solo no es una previsión.
            val today = LocalDate.now(zoneOf(timeZone))
            if (hourly.all { it.temperature == null } ||
                daily.none { it.date >= today && it.tempMax != null }
            ) {
                throw OpenMeteoException(ErrorReason.UNREADABLE)
            }
            val airQuality = airJson?.let { AirQualityForecast.fromOpenMeteoJson(it) }.orEmpty()

            val spread = spreadJson?.let { DailySpread.fromOpenMeteoJson(it) }.orEmpty()
            val rain = rainJson?.let { RainStep.fromOpenMeteoJson(it) }.orEmpty()

            WeatherForecastResult(
                daily = daily,
                hourly = hourly,
                rawJson = rawJson,
                timeZone = timeZone,
                airQuality = airQuality,
                airQualityRawJson = airJson?.takeIf { airQuality.isNotEmpty() },
                spread = spread,
                spreadRawJson = spreadJson?.takeIf { spread.isNotEmpty() },
                rain = rain,
                rainRawJson = rainJson?.takeIf { rain.isNotEmpty() },
            )
        }

    private companion object {
        /** Tope para la previsión de una ciudad, con todos sus reintentos. */
        const val FORECAST_LIMIT_MILLIS = 30_000L

        /** Lo que puede esperar al ensemble y a la lluvia una previsión ya descargada. */
        const val EXTRAS_GRACE_MILLIS = 1_500L
    }
}

// ── Avisos ──────────────────────────────────────────────────────────────────

interface AlertRepository {
    suspend fun getAlerts(location: SavedLocation): AlertsResult
}

/**
 * Lo que se sabe de los avisos después de preguntar.
 *
 * Una ciudad sin avisos y una ciudad cuyos avisos no se han podido pedir no son
 * lo mismo: la primera es una respuesta y la segunda es la falta de respuesta. Mientras las dos fueron
 * la lista vacía, cada fallo de AEMET **borraba** los avisos que la ciudad ya
 * tenía, guardados incluidos, y con las notificaciones encendidas olvidaba
 * además haberlos anunciado, así que al volver el servicio los anunciaba otra
 * vez. Es el mismo reparto que hace `UpdateService.UpdateCheck`, y por el
 * mismo motivo: callar y decir "no hay nada" son cosas distintas.
 */
sealed interface AlertsResult {
    /** La fuente contestó. La lista vacía también es una respuesta: no hay avisos. */
    data class Fetched(val alerts: List<WeatherAlert>) : AlertsResult

    /** No se pudo preguntar. Lo último que se supo sigue siendo lo mejor que hay. */
    data object Unavailable : AlertsResult
}

/**
 * Avisos de la localización, si los hay para su país.
 *
 * España los pide a AEMET y el resto de Europa a MeteoAlarm. En los demás
 * países no hay fuente: eso es una respuesta, no un fallo, y por eso sale como
 * lista vacía y no como [AlertsResult.Unavailable]. Ahí es donde entraría el NWS
 * para Estados Unidos.
 *
 * Dentro de España, en cambio, quedarse sin zona sí es no poder preguntar: no
 * se sabe qué avisos le tocan.
 */
class AlertRepositoryImpl(
    private val locationRepository: LocationRepository,
    private val alertService: AlertService = AlertService(),
    private val meteoAlarm: MeteoAlarmService,
    private val limitMillis: Long = ALERTS_LIMIT_MILLIS,
) : AlertRepository {
    override suspend fun getAlerts(location: SavedLocation): AlertsResult {
        if (!location.hasAlertSource) return AlertsResult.Fetched(emptyList())

        // Con tope: los avisos son lo último que se pide, y un AEMET lento
        // dejaba el refresco sin acabar durante minutos.
        return withTimeoutOrNull(limitMillis) {
            val alerts = if (location.isInSpain) fromAemet(location) else fromMeteoAlarm(location)
            alerts?.let { AlertsResult.Fetched(it) }
        } ?: AlertsResult.Unavailable
    }

    private suspend fun fromAemet(location: SavedLocation): List<WeatherAlert>? =
        locationRepository.zonaAvisoFor(location)
            ?.let { alertService.fetchAlerts(it, zoneOf(location.timeZone)) }

    private suspend fun fromMeteoAlarm(location: SavedLocation): List<WeatherAlert>? {
        val country = location.countryCode ?: return null
        val lat = location.lat ?: return null
        val lon = location.lon ?: return null
        return meteoAlarm.fetchAlerts(country, lat, lon, zoneOf(location.timeZone))
    }

    private companion object {
        /** AEMET suele contestar en menos de un segundo. */
        const val ALERTS_LIMIT_MILLIS = 20_000L
    }
}
