package com.nubo.nubo.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nubo.nubo.domain.astro.SunTimes
import com.nubo.nubo.domain.geo.coarseGeoIds
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.LandscapeChoice
import com.nubo.nubo.domain.landscape.detectedFromPrefs
import com.nubo.nubo.domain.landscape.detectedToPrefs
import com.nubo.nubo.domain.model.AirQualityForecast
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.DailySpread
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.DistanceUnit
import com.nubo.nubo.domain.model.RainStep
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.PrecipitationUnit
import com.nubo.nubo.domain.model.SpeedUnit
import com.nubo.nubo.domain.model.TemperatureUnit
import com.nubo.nubo.domain.model.Units
import com.nubo.nubo.domain.model.WeatherAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Datos meteorológicos rehidratados desde la caché en disco. */
data class CachedWeather(
    val daily: List<DailyForecast>,
    val hourly: List<HourlyForecast>,
    val alerts: List<WeatherAlert>,
    val sunTimes: SunTimes?,
    val lastUpdated: Instant,
    val airQuality: List<AirQualityForecast> = emptyList(),
    val spread: List<DailySpread> = emptyList(),
    val rain: List<RainStep> = emptyList(),
    /** Se guardó la previsión, pero no se llegó a saber nada de los avisos. */
    val alertsPending: Boolean = false,
    val alertsFailed: Boolean = false,
)

/**
 * Un fichero dañado se cambia por uno vacío: sin esto, la app se cerraría en cada
 * arranque hasta borrar sus datos.
 */
internal fun emptyIfCorrupt(name: String) = ReplaceFileCorruptionHandler { e ->
    Log.w("WeatherStorage", "Fichero «$name» dañado, se empieza de cero: ${e.message}")
    emptyPreferences()
}

/** Ciudades y ajustes. */
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nubo",
    corruptionHandler = emptyIfCorrupt("nubo"),
)

/** Previsiones, que se pueden volver a descargar. */
private val Context.weatherStore: DataStore<Preferences> by preferencesDataStore(
    name = "nubo_weather",
    corruptionHandler = emptyIfCorrupt("nubo_weather"),
    produceMigrations = { context -> listOf(WeatherCacheMigration(context.dataStore)) },
)

/**
 * Persistencia de localizaciones y predicciones.
 *
 * Del tiempo se guarda el **JSON crudo de Open-Meteo**, no los modelos ya
 * parseados. Así la caché no se invalida cuando cambia la forma de los modelos
 * —como pasó al recalcular el icono diario— y evita mantener dos formatos de
 * serialización en paralelo.
 *
 * Las previsiones van en su propio fichero: uno dañado no se lleva las ciudades,
 * y cambiar un ajuste no las reescribe todas.
 */
class WeatherStorage(
    private val context: Context,
    private val store: DataStore<Preferences> = context.dataStore,
    private val weather: DataStore<Preferences> = context.weatherStore,
) {

    // ── Localizaciones guardadas ─────────────────────────────────────────────

    private val flutterMigration by lazy { FlutterPreferencesMigration(context) }

    suspend fun loadLocations(): List<SavedLocation> {
        val prefs = store.data.first()
        val stored = prefs[LOCATIONS_KEY]

        // Primera ejecución tras actualizar desde la app Flutter: sus ciudades
        // siguen en las SharedPreferences del mismo paquete y se recuperan.
        if (stored == null && !flutterMigration.isDone()) {
            val migrated = flutterMigration.readSavedLocations()
            // Se marca después de guardar: si el guardado falla o la app muere
            // en medio, el siguiente arranque lo vuelve a intentar. Un disco
            // lleno no impide abrir la app con las ciudades rescatadas.
            try {
                if (migrated.isNotEmpty()) saveLocations(migrated)
                flutterMigration.markDone()
            } catch (e: IOException) {
                Log.w(TAG, "No se pudieron guardar las ciudades de Flutter: ${e.message}")
            }
            if (migrated.isNotEmpty()) return migrated
        }

        val raw = stored ?: return emptyList()
        val zones = prefs.alertZones()
        // Un Set no conserva el orden, así que el índice va como prefijo.
        return raw.mapNotNull { entry ->
            val separator = entry.indexOf(':')
            if (separator < 0) return@mapNotNull null
            val order = entry.substring(0, separator).toIntOrNull() ?: return@mapNotNull null
            val location = SavedLocation.fromPrefsString(entry.substring(separator + 1))
                ?: return@mapNotNull null
            order to location
        }.sortedBy { it.first }.map { (_, city) -> city.copy(zonaAviso = zones[city.locationId]) }
    }

    suspend fun saveLocations(locations: List<SavedLocation>) {
        store.edit { prefs ->
            prefs[LOCATIONS_KEY] = locations
                .mapIndexed { index, location -> "$index:${location.toPrefsString()}" }
                .toSet()

            // Las zonas de las ciudades que ya no están se van con ellas. La
            // guardada vale aunque quien escribe la lista aún no la conozca.
            val known = prefs.alertZones()
            prefs[ALERT_ZONES_KEY] = locations.mapNotNull { location ->
                (location.zonaAviso ?: known[location.locationId])
                    ?.let { alertZoneEntry(location.locationId, it) }
            }.toSet()
        }
    }

    /**
     * Quita decimales a lo guardado hasta la 1.9.1, en las coordenadas y en los
     * identificadores de «mi ubicación», con todo lo que cuelga de ellos.
     *
     * No es una migración de DataStore porque ahí un disco lleno impediría leer
     * las ciudades. Sin nada que cambiar no escribe.
     */
    suspend fun coarsenPositions() {
        store.edit { prefs ->
            prefs[LOCATIONS_KEY]?.let { prefs[LOCATIONS_KEY] = coarsened(it) }
            for (key in listOf(ALERT_ZONES_KEY, NOTIFIED_ALERTS_KEY)) {
                prefs[key]?.let { entries -> prefs[key] = entries.map(::coarseGeoIds).toSet() }
            }
            prefs.renameGeoIds()
        }
        weather.edit { it.renameGeoIds() }
    }

    /**
     * Recuerda la zona de aviso de una ciudad.
     *
     * Toca solo ese dato, y no la lista de ciudades: también lo escribe la tarea
     * de fondo, y con una lista leída hace rato desharía lo que se haya añadido
     * o borrado mientras tanto.
     */
    suspend fun saveAlertZone(locationId: String, zone: String) {
        store.edit { prefs ->
            val zones = prefs.alertZones() + (locationId to zone)
            prefs[ALERT_ZONES_KEY] = zones.map { (id, z) -> alertZoneEntry(id, z) }.toSet()
        }
    }

    // ── Predicción por municipio ─────────────────────────────────────────────

    /** Si no se puede leer se sigue sin caché: las previsiones se vuelven a descargar. */
    private val weatherData: Flow<Preferences> = weather.data.catch { e ->
        if (e !is IOException) throw e
        Log.w(TAG, "No se pueden leer las previsiones: ${e.message}")
        emit(emptyPreferences())
    }

    /**
     * Lo guardado de cada ciudad, sin leer, cada vez que cambia algo.
     *
     * Sirve para saber **qué** ciudad ha cambiado; interpretarla es cosa de
     * [loadWeather], que cuesta más.
     */
    val weatherEntries: Flow<Map<String, String>> = weatherData.map { prefs ->
        prefs.asMap().entries
            .filter { (key, _) -> key.name.startsWith(WEATHER_PREFIX) }
            .associate { (key, value) -> key.name.removePrefix(WEATHER_PREFIX) to value.toString() }
    }.distinctUntilChanged()

    suspend fun loadWeather(locationId: String): CachedWeather? {
        val json = weatherData.first()[weatherKey(locationId)] ?: return null

        return try {
            val decoded = JSONObject(json)
            val openMeteo = decoded.optJSONObject("openMeteo") ?: return null

            CachedWeather(
                daily = DailyForecast.fromOpenMeteoJson(openMeteo),
                hourly = HourlyForecast.fromOpenMeteoJson(openMeteo),
                alerts = decoded.optJSONArray("alerts").toAlerts(),
                sunTimes = decoded.optJSONObject("sunTimes")?.toSunTimes(),
                lastUpdated = parseUpdatedAt(decoded.getString("lastUpdated")),
                // Ausente en las cachés escritas antes de que existiera la
                // tarjeta de condiciones: se queda vacía y se rellena en el
                // primer refresco.
                airQuality = decoded.optJSONObject("airQuality")
                    ?.let { AirQualityForecast.fromOpenMeteoJson(it) }
                    .orEmpty(),
                spread = decoded.optJSONObject("spread")
                    ?.let { DailySpread.fromOpenMeteoJson(it) }
                    .orEmpty(),
                rain = decoded.optJSONObject("rain")
                    ?.let { RainStep.fromOpenMeteoJson(it) }
                    .orEmpty(),
                alertsPending = decoded.optBoolean("alertsPending"),
                alertsFailed = decoded.optBoolean("alertsFailed"),
            )
        } catch (_: Exception) {
            // Una caché ilegible se descarta en vez de arrastrarse.
            removeWeather(locationId)
            null
        }
    }

    /**
     * Guarda la previsión. Con [alerts], [airQualityJson] o [spreadJson] a `null`
     * se conserva lo que hubiera de cada uno; con [rainJson] no, porque de una tanda
     * a otra la lluvia cambia y para entonces valen más las horas nuevas. Si la ciudad ya no está guardada no hace nada.
     */
    suspend fun saveWeather(
        locationId: String,
        rawJson: JSONObject,
        alerts: List<WeatherAlert>?,
        sunTimes: SunTimes?,
        updatedAt: Instant,
        airQualityJson: JSONObject? = null,
        spreadJson: JSONObject? = null,
        rainJson: JSONObject? = null,
        alertsPending: Boolean = false,
        alertsFailed: Boolean = false,
    ) {
        val payload = JSONObject().apply {
            put("openMeteo", rawJson)
            put(
                "sunTimes",
                sunTimes?.let {
                    JSONObject().apply {
                        put("sunrise", it.sunrise.toString())
                        put("sunset", it.sunset.toString())
                    }
                } ?: JSONObject.NULL,
            )
            put("rain", rainJson ?: JSONObject.NULL)
            put("lastUpdated", updatedAt.toString())
            put("alertsPending", alertsPending)
            put("alertsFailed", alertsFailed)
        }

        weather.edit { prefs ->
            // Borrada mientras se descargaba: nadie volvería a limpiar esa entrada.
            // Se mira aquí dentro porque al borrar primero cambia la lista: si aún
            // está en ella, el borrado de la previsión llega después de esto.
            if (!store.data.first().isSaved(locationId)) return@edit
            val previous = prefs.weatherJson(locationId)
            val keptAlerts = alerts?.toJsonArray() ?: previous?.optJSONArray("alerts")
            val keptAir = airQualityJson ?: previous?.optJSONObject("airQuality")
            payload.put("alerts", keptAlerts ?: JSONArray())
            payload.put("airQuality", keptAir ?: JSONObject.NULL)
            val keptSpread = spreadJson ?: previous?.optJSONObject("spread")
            payload.put("spread", keptSpread ?: JSONObject.NULL)
            prefs[weatherKey(locationId)] = payload.toString()
        }
    }

    /**
     * Cambia solo los avisos de una ciudad y da por hecha la pregunta.
     *
     * Con [alerts] a `null` —se preguntó y no hubo respuesta— se conservan los que
     * hubiera y queda anotado el fallo. Sin previsión guardada no hace nada: no hay caché que completar.
     */
    suspend fun saveAlerts(locationId: String, alerts: List<WeatherAlert>?) {
        weather.edit { prefs ->
            val json = prefs.weatherJson(locationId) ?: return@edit
            alerts?.let { json.put("alerts", it.toJsonArray()) }
            json.put("alertsPending", false)
            json.put("alertsFailed", alerts == null)
            prefs[weatherKey(locationId)] = json.toString()
        }
    }

    /** Borra lo guardado de una ciudad y lo devuelve, por si hay que deshacerlo. */
    suspend fun removeWeather(locationId: String): String? {
        var removed: String? = null
        weather.edit { prefs -> removed = prefs.remove(weatherKey(locationId)) }
        return removed
    }

    /** Deshace [removeWeather]. Si entretanto se ha guardado algo, es más nuevo y se queda. */
    suspend fun restoreWeather(locationId: String, removed: String) {
        weather.edit { prefs ->
            val key = weatherKey(locationId)
            if (key !in prefs) prefs[key] = removed
        }
    }

    // ── Paisaje de cada ciudad ──────────────────────────────────────────────

    // En claves propias y no dentro de la localización guardada: así su formato
    // no cambia y una versión anterior las sigue leyendo.
    suspend fun loadLandscape(locationId: String): LandscapeChoice =
        store.data.first().let { prefs ->
            val (detected, outdated) = detectedFromPrefs(prefs[landscapeKey(locationId)])
            LandscapeChoice(
                detected = detected,
                manual = Landscape.fromPrefsString(prefs[manualLandscapeKey(locationId)]),
                outdated = outdated,
            )
        }

    suspend fun saveLandscape(locationId: String, choice: LandscapeChoice) {
        store.edit { prefs ->
            listOf(
                landscapeKey(locationId) to
                    choice.detected?.let { detectedToPrefs(it, choice.outdated) },
                manualLandscapeKey(locationId) to choice.manual?.toPrefsString(),
            ).forEach { (key, value) ->
                if (value == null) prefs.remove(key) else prefs[key] = value
            }
        }
    }

    // ── Preferencia de actualización en segundo plano ────────────────────────

    /**
     * El intervalo elegido, por su nombre, o `null` si nunca se guardó así.
     *
     * Se guarda el nombre y no la posición para que añadir una opción en medio
     * de la lista no reinterprete lo que el usuario ya había elegido. Quien
     * traduce ese nombre a un valor del enum es el ViewModel: aquí no se
     * conoce el enum, que vive en la capa de interfaz.
     */
    suspend fun loadBackgroundInterval(): String? =
        store.data.first()[BACKGROUND_INTERVAL_NAME_KEY]

    suspend fun saveBackgroundInterval(name: String) {
        store.edit { prefs ->
            prefs[BACKGROUND_INTERVAL_NAME_KEY] = name
            // La clave vieja ya no la lee nadie una vez hay nombre; dejarla
            // solo serviría para que una lectura futura dudase de cuál manda.
            prefs.remove(BACKGROUND_INTERVAL_KEY)
        }
    }

    /**
     * La posición guardada por las versiones anteriores a 1.4.5.
     *
     * Solo se consulta mientras no haya nombre, para no perder el ajuste de
     * quien viene de una instalación antigua.
     */
    suspend fun loadLegacyBackgroundIntervalIndex(): Int? =
        store.data.first()[BACKGROUND_INTERVAL_KEY]

    // ── Tamaño de la interfaz ───────────────────────────────────────────────

    suspend fun loadUiScaleIndex(): Int = store.data.first()[UI_SCALE_KEY] ?: 0

    suspend fun saveUiScaleIndex(index: Int) {
        store.edit { prefs -> prefs[UI_SCALE_KEY] = index }
    }

    // ── Unidades ────────────────────────────────────────────────────────────

    suspend fun loadUnits(): Units = store.data.first().let { prefs ->
        Units(
            temperature = TemperatureUnit.entries.getOrElse(prefs[TEMPERATURE_UNIT_KEY] ?: 0) {
                TemperatureUnit.CELSIUS
            },
            speed = SpeedUnit.entries.getOrElse(prefs[SPEED_UNIT_KEY] ?: 0) { SpeedUnit.KMH },
            distance = DistanceUnit.entries.getOrElse(prefs[DISTANCE_UNIT_KEY] ?: 0) {
                DistanceUnit.KILOMETRES
            },
            precipitation = PrecipitationUnit.entries.getOrElse(
                prefs[PRECIPITATION_UNIT_KEY] ?: 0,
            ) { PrecipitationUnit.MILLIMETRES },
        )
    }

    suspend fun saveUnits(units: Units) {
        store.edit { prefs ->
            prefs[TEMPERATURE_UNIT_KEY] = units.temperature.ordinal
            prefs[SPEED_UNIT_KEY] = units.speed.ordinal
            prefs[DISTANCE_UNIT_KEY] = units.distance.ordinal
            prefs[PRECIPITATION_UNIT_KEY] = units.precipitation.ordinal
        }
    }

    // ── Notificaciones de avisos ────────────────────────────────────────────

    suspend fun loadAlertNotifications(): Boolean =
        store.data.first()[ALERT_NOTIFICATIONS_KEY] ?: false

    suspend fun saveAlertNotifications(enabled: Boolean) {
        store.edit { prefs -> prefs[ALERT_NOTIFICATIONS_KEY] = enabled }
    }

    /** Claves de los avisos ya anunciados; ver `AlertNotifications`. */
    suspend fun loadNotifiedAlerts(): Set<String> =
        store.data.first()[NOTIFIED_ALERTS_KEY] ?: emptySet()

    suspend fun saveNotifiedAlerts(keys: Set<String>) {
        store.edit { prefs -> prefs[NOTIFIED_ALERTS_KEY] = keys }
    }

    private companion object {
        private const val TAG = "WeatherStorage"

        val UI_SCALE_KEY = intPreferencesKey("ui_scale")
        val TEMPERATURE_UNIT_KEY = intPreferencesKey("temperature_unit")
        val SPEED_UNIT_KEY = intPreferencesKey("speed_unit")
        val DISTANCE_UNIT_KEY = intPreferencesKey("distance_unit")
        val PRECIPITATION_UNIT_KEY = intPreferencesKey("precipitation_unit")
        val ALERT_NOTIFICATIONS_KEY = booleanPreferencesKey("alert_notifications")
        val NOTIFIED_ALERTS_KEY = stringSetPreferencesKey("notified_alerts")
        val LOCATIONS_KEY = stringSetPreferencesKey("saved_locations")

        // Si algún día cambia cómo se resuelve la zona, basta con otro nombre
        // de clave para que todas se vuelvan a averiguar.
        val ALERT_ZONES_KEY = stringSetPreferencesKey("alert_zones")

        fun alertZoneEntry(locationId: String, zone: String) = "$zone|$locationId"

        fun Preferences.alertZones(): Map<String, String> =
            this[ALERT_ZONES_KEY].orEmpty()
                .associate { it.substringAfter('|') to it.substringBefore('|') }

        val BACKGROUND_INTERVAL_KEY = intPreferencesKey("bg_update_interval")
        val BACKGROUND_INTERVAL_NAME_KEY = stringPreferencesKey("bg_update_interval_name")

        /** Las ciudades con dos decimales; de dos que pasen a ser la misma queda la primera. */
        fun coarsened(entries: Set<String>): Set<String> = entries
            .sortedBy { it.substringBefore(':').toIntOrNull() }
            .map { entry ->
                val location = SavedLocation.fromPrefsString(coarseGeoIds(entry.substringAfter(':')))
                // Las del código INE aún no tienen coordenadas y conservan su formato.
                if (location?.hasCoordinates != true) {
                    entry to entry
                } else {
                    location.locationId to "${entry.substringBefore(':')}:${location.toPrefsString()}"
                }
            }
            .distinctBy { (id, _) -> id }
            .map { (_, entry) -> entry }
            .toSet()

        /** Las claves que llevan el identificador de la ciudad, que son todas de texto. */
        fun MutablePreferences.renameGeoIds() {
            asMap().keys.map { it.name }.filter { coarseGeoIds(it) != it }.forEach { name ->
                val value = remove(stringPreferencesKey(name))
                val key = stringPreferencesKey(coarseGeoIds(name))
                if (key !in this) this[key] = value
            }
        }

        fun weatherKey(locationId: String) =
            stringPreferencesKey(WEATHER_PREFIX + locationId)

        fun landscapeKey(locationId: String) = stringPreferencesKey("landscape_$locationId")

        fun manualLandscapeKey(locationId: String) =
            stringPreferencesKey("landscape_manual_$locationId")

        /** Sin lista guardada aún —no se pudo escribir— se da por buena. */
        fun Preferences.isSaved(locationId: String): Boolean =
            this[LOCATIONS_KEY]?.any {
                SavedLocation.fromPrefsString(it.substringAfter(':'))?.locationId == locationId
            } ?: true

        fun Preferences.weatherJson(locationId: String): JSONObject? =
            this[weatherKey(locationId)]?.let { runCatching { JSONObject(it) }.getOrNull() }

        fun List<WeatherAlert>.toJsonArray() = JSONArray().also { array ->
            forEach { array.put(it.toJson()) }
        }

        fun JSONArray?.toAlerts(): List<WeatherAlert> {
            if (this == null) return emptyList()
            return (0 until length()).mapNotNull { i ->
                optJSONObject(i)?.let { runCatching { WeatherAlert.fromJson(it) }.getOrNull() }
            }
        }

        /** Hasta la 1.7.3 se guardaba la hora local del móvil, sin zona. */
        fun parseUpdatedAt(raw: String): Instant =
            runCatching { Instant.parse(raw) }.getOrElse {
                LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant()
            }

        fun JSONObject.toSunTimes(): SunTimes? = runCatching {
            SunTimes(
                sunrise = LocalDateTime.parse(getString("sunrise")),
                sunset = LocalDateTime.parse(getString("sunset")),
            )
        }.getOrNull()
    }
}
