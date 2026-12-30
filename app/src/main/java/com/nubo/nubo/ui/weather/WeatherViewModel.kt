package com.nubo.nubo.ui.weather

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.location.LocationException
import com.nubo.nubo.data.orNull
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.data.repository.WeatherRepositoryException
import com.nubo.nubo.domain.model.CityError
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.astro.dayLengthOf
import com.nubo.nubo.domain.astro.MoonCalculator
import com.nubo.nubo.domain.astro.MoonPhases
import com.nubo.nubo.domain.astro.SkyPath
import com.nubo.nubo.domain.astro.SunCalc
import com.nubo.nubo.domain.astro.SunCalculator
import com.nubo.nubo.domain.astro.SunTimes
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.domain.geo.GEO_PREFIX
import com.nubo.nubo.domain.geo.distanceKm
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.hasAlertSource
import com.nubo.nubo.domain.model.isInMeteoAlarm
import com.nubo.nubo.domain.model.zoneOf
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.LandscapeChoice
import com.nubo.nubo.domain.weather.AlertKey
import com.nubo.nubo.domain.weather.SunPhase
import com.nubo.nubo.domain.weather.sunPhaseAt
import com.nubo.nubo.ui.scene.SkyPass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import com.nubo.nubo.domain.model.Units

/**
 * Estado de la pantalla del tiempo.
 *
 * Sustituye al `WeatherProvider` de la app Flutter. Mantiene los datos por
 * municipio para que al deslizar entre ciudades cada página conserve los suyos
 * y no se reconstruyan todas a la vez.
 */
class WeatherViewModel(
    private val weatherRepository: WeatherRepository,
    private val alertRepository: AlertRepository,
    private val locationRepository: LocationRepository,
    private val landscapeRepository: LandscapeRepository,
    private val storage: WeatherStorage,
    /** Reloj del móvil, con el que se mide la antigüedad de lo descargado. */
    private val now: () -> Instant = Instant::now,
    /** El momento con el que se pintan las ciudades, cada una en su zona. */
    private val instant: () -> Instant = Instant::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private val _message = MutableStateFlow<UserMessage?>(null)

    /** El último fallo puntual que falta por contar; ver [onMessageShown]. */
    val message: StateFlow<UserMessage?> = _message.asStateFlow()

    /** Día para el que están calculados los datos solares de cada municipio. */
    private val astroDay = mutableMapOf<String, LocalDate>()

    /** Descarga en curso de cada ciudad, para no lanzar dos a la vez. */
    private val loads = mutableMapOf<String, Job>()

    /** Lo que se ha repuesto en disco al deshacer un borrado. */
    private val restored = mutableMapOf<String, String>()

    /** Ciudades que otro ha escrito en disco mientras se descargaban aquí. */
    private val writtenMeanwhile = mutableSetOf<String>()

    /** Pregunta en curso por los avisos de cada ciudad, aparte de la previsión. */
    private val alertLoads = mutableMapOf<String, Job>()

    /** Cuándo contestó MeteoAlarm por última vez sobre cada ciudad. */
    private val alertsAnswered = mutableMapOf<String, Instant>()

    /** Ciudad y aviso pedidos desde una notificación antes de haber leído las ciudades. */
    private var requestedAlert: Pair<String, AlertKey>? = null

    private var openAlertJob: Job? = null
    private var searchJob: Job? = null

    /** Candidatos crudos de la última búsqueda, para reordenar sin volver a pedir. */
    private var candidates: List<SavedLocation> = emptyList()

    /** Punto de referencia del orden por cercanía; ver [resolveSearchOrigin]. */
    private var searchOrigin: Coordinates? = null

    /**
     * Última ubicación eliminada, a la espera de que expire el "Deshacer".
     *
     * Se guarda también su [CityWeather] para que al deshacer la tarjeta
     * vuelva con sus datos puestos en vez de parpadear en blanco mientras se
     * vuelve a descargar. El borrado en disco sí es inmediato: si la app muere
     * durante esos segundos, deshacer ya no es una opción y lo que queda es
     * coherente con lo que se ve.
     */
    private var lastRemoved: RemovedLocation? = null

    init {
        viewModelScope.launch { initialize() }
        viewModelScope.launch { trackClock() }
    }

    // ── Arranque ────────────────────────────────────────────────────────────

    private suspend fun initialize() {
        unlessDiskFails { storage.coarsenPositions() }
        val locations = completeLegacy(storage.loadLocations())
        val entries = storage.weatherEntries.first()
        val cities = locations.associate { location ->
            val cached = storage.loadWeather(location.locationId)
            location.locationId to CityWeather(
                locationId = location.locationId,
                name = location.nombre,
                timeZone = location.timeZone,
                daily = cached?.daily.orEmpty(),
                hourly = cached?.hourly.orEmpty(),
                alerts = cached?.alerts.orEmpty(),
                alertsPending = cached?.alertsPending == true,
                alertsFailed = cached?.alertsFailed == true,
                airQuality = cached?.airQuality.orEmpty(),
                spread = cached?.spread.orEmpty(),
                rain = cached?.rain.orEmpty(),
                sunTimes = cached?.sunTimes,
                landscape = storage.loadLandscape(location.locationId),
                latitude = location.lat,
                lastUpdated = cached?.lastUpdated,
            )
        }

        _uiState.update {
            it.copy(
                locations = locations,
                cities = cities,
                currentIndex = 0,
                backgroundInterval = intervalNamed(
                    storage.loadBackgroundInterval(),
                    storage.loadLegacyBackgroundIntervalIndex(),
                ),
                alertNotifications = storage.loadAlertNotifications(),
                units = storage.loadUnits(),
                uiScale = UiScale.entries.getOrElse(storage.loadUiScaleIndex()) { UiScale.SMALL },
                isInitialized = true,
            )
        }
        // Antes de que se pinte nada: la app se abre ya en la ciudad del aviso.
        requestedAlert?.let { (id, alert) -> openAlert(id, alert) }
        requestedAlert = null

        locations.forEach { refreshAstro(it.locationId) }
        advanceClock()

        // Las ciudades sin caché se cargan de red; las que la tienen se
        // muestran ya y solo se refrescan si se ha quedado vieja.
        locations.forEach { location ->
            refreshIfStale(location.locationId)
            detectLandscape(location)
        }
        refreshLiveAlerts()
        viewModelScope.launch { followDisk(entries) }
    }

    /**
     * Incorpora lo que escriben las tareas de fondo con la app en memoria.
     *
     * La pantalla no lee solo del disco: con él lleno tiene que seguir enseñando
     * lo que se descarga. Por eso se suma lo ajeno en vez de sustituirlo todo.
     */
    private suspend fun followDisk(loaded: Map<String, String>) {
        var seen = loaded
        storage.weatherEntries.collect { entries ->
            val changed = entries.filter { (id, json) ->
                // Lo repuesto al deshacer no es nuevo: la pantalla ya tiene eso o más.
                seen[id] != json && restored.remove(id) != json
            }.keys
            seen = entries
            changed.forEach { id ->
                // La descarga en marcha es más nueva y lo sobrescribirá; si
                // falla, se recoge entonces.
                if (loads[id]?.isActive == true) writtenMeanwhile += id else adoptFromDisk(id)
            }
        }
    }

    /** Pasa a la pantalla lo guardado de una ciudad, sin retroceder a una previsión anterior. */
    private suspend fun adoptFromDisk(locationId: String) {
        val saved = withContext(Dispatchers.Default) { storage.loadWeather(locationId) } ?: return
        if (locationOf(locationId) == null) return

        updateCity(locationId) { city ->
            // Una fecha futura es que se ha atrasado el reloj, como en `isOlderThan`.
            val newer = city.lastUpdated?.let { saved.lastUpdated > it || it > now() } ?: true
            val forecast = if (!newer) {
                city
            } else {
                city.copy(
                    daily = saved.daily,
                    hourly = saved.hourly,
                    airQuality = saved.airQuality.ifEmpty { city.airQuality },
                    spread = saved.spread.ifEmpty { city.spread },
                    rain = saved.rain,
                    lastUpdated = saved.lastUpdated,
                )
            }
            when {
                // A medio guardar: la respuesta de los avisos llegará en otra
                // escritura, o nunca si el sistema corta la tarea.
                saved.alertsPending -> forecast.copy(alertsPending = city.alertsPending || newer)
                // Sin respuesta, los del disco son solo los que hubiera allí.
                saved.alertsFailed -> forecast.copy(alertsPending = false, alertsFailed = true)
                else -> forecast.copy(alerts = saved.alerts, alertsPending = false, alertsFailed = false)
            }
        }
    }

    /**
     * Rellena las ciudades guardadas antes de que la app saliera de España.
     *
     * Solo tenían el código INE; las coordenadas y la zona horaria salen de la
     * lista de municipios. Sin esto no se puede ni pedir la predicción, porque
     * ya no hay ningún listado del que deducir dónde está el municipio.
     */
    private suspend fun completeLegacy(locations: List<SavedLocation>): List<SavedLocation> {
        if (locations.none { it.isLegacyIne && !it.hasCoordinates }) return locations

        val completed = locations.map { location ->
            if (!location.isLegacyIne || location.hasCoordinates) {
                location
            } else {
                orNull { locationRepository.resolveLegacy(location) } ?: location
            }
        }

        // Se persisten ya en el formato nuevo para no repetir la resolución
        // en cada arranque.
        if (completed.any { it.hasCoordinates }) unlessDiskFails { storage.saveLocations(completed) }
        return completed
    }

    /**
     * Recalcula la fase solar cada minuto.
     *
     * La fase es una comparación de horas; los datos solares y lunares solo se
     * recalculan al cambiar el día, porque encontrar el orto lunar
     * exige un barrido iterativo y no vale la pena repetirlo cada minuto.
     */
    private suspend fun trackClock() {
        while (true) {
            tick()
            delay(CLOCK_REFRESH_MILLIS)
        }
    }

    private suspend fun tick() {
        // Si allí ha cambiado el día hacen falta su orto y su ocaso nuevos: con
        // los de ayer, todo lo posterior al ocaso se queda en noche. El resto
        // de las veces vuelve enseguida.
        _uiState.value.locations.forEach { refreshAstro(it.locationId) }
        advanceClock()
    }

    /** Pone en hora todas las ciudades: de [CityWeather.now] sale todo lo que depende de ella. */
    private fun advanceClock() {
        val now = instant()
        _uiState.update { state -> state.copy(cities = state.cities.mapValues { it.value.copy(now = now) }) }
    }

    // ── Carga de datos ──────────────────────────────────────────────────────

    /** Carga el tiempo de un municipio si no está ya en memoria. */
    fun loadWeather(locationId: String, force: Boolean = false) {
        if (locationId.isBlank()) return
        if (!force && _uiState.value.cities[locationId]?.hasData == true) return
        load(locationId)
    }

    /**
     * Descarga una ciudad, o se suma a la descarga que ya esté en marcha.
     *
     * Todo refresco pasa por aquí —el automático, el de tirar y el de
     * reintentar—, así que dos que coincidan no piden lo mismo dos veces.
     */
    private fun load(locationId: String): Job {
        loads[locationId]?.takeIf { it.isActive }?.let { return it }

        writtenMeanwhile -= locationId
        return viewModelScope.launch {
            updateCity(locationId) { it.copy(isLoading = true, error = null) }

            try {
                fetchInto(locationId)
                updateCity(locationId) { it.copy(isLoading = false, error = null) }
            } catch (e: CancellationException) {
                // La ciudad se ha borrado: escribir algo la resucitaría.
                throw e
            } catch (e: OpenMeteoException) {
                updateCity(locationId) {
                    it.copy(isLoading = false, error = CityError(e.reason, e.statusCode))
                }
            } catch (e: WeatherRepositoryException) {
                updateCity(locationId) {
                    it.copy(isLoading = false, error = CityError(e.reason))
                }
            } catch (e: Exception) {
                updateCity(locationId) {
                    it.copy(isLoading = false, error = CityError(ErrorReason.NETWORK))
                }
            }
            val failed = _uiState.value.cities[locationId]?.error != null
            // En bucle: mientras se lee una escritura puede llegar otra.
            while (writtenMeanwhile.remove(locationId) && failed) adoptFromDisk(locationId)
        }.also { loads[locationId] = it }
    }

    /**
     * Descarga el tiempo de una ciudad si no lo tiene, si pasa de [maxAge] o si
     * la última descarga se cortó antes de saber de los avisos.
     *
     * Lo que ya se ve se queda en pantalla hasta que llega lo nuevo, y también
     * si la descarga falla: `lastUpdated` no cambia, así que la siguiente
     * ocasión lo vuelve a intentar.
     */
    private fun refreshIfStale(locationId: String, maxAge: Duration = STALE_AFTER) {
        val city = _uiState.value.cities[locationId]
        if (city?.hasData == true && !city.alertsPending && !city.isOlderThan(maxAge, now())) return
        loadWeather(locationId, force = true)
    }

    /** La app vuelve a verse: se refrescan las ciudades que se han quedado viejas. */
    fun onAppVisible() {
        // Con el móvil dormido el minutero se para: sin esto se vería la hora de antes.
        viewModelScope.launch { tick() }
        _uiState.value.locations.forEach { refreshIfStale(it.locationId) }
    }

    /**
     * Pone al día los avisos de la ciudad que se ve, si son de MeteoAlarm.
     *
     * Sus condiciones no dejan enseñarlos con más de diez minutos de retraso, y
     * la previsión se refresca mucho más despacio. Se llama cada minuto con la
     * app a la vista. Un fallo no cuenta como respuesta: se insiste al minuto.
     */
    fun refreshLiveAlerts() {
        val state = _uiState.value
        val location = state.locations.getOrNull(state.currentIndex) ?: return
        val id = location.locationId
        if (!location.isInMeteoAlarm || state.cities[id]?.hasData != true) return
        // Esa descarga ya trae los avisos.
        if (loads[id]?.isActive == true || alertLoads[id]?.isActive == true) return

        if (alertsJustAnswered(id)) return

        alertLoads[id] = viewModelScope.launch {
            val fetched = askAlerts(location) as? AlertsResult.Fetched
            if (fetched == null) {
                updateCity(id) { it.copy(alertsFailed = true) }
                return@launch
            }
            updateCity(id) { it.copy(alerts = fetched.alerts, alertsFailed = false) }
            unlessDiskFails { storage.saveAlerts(id, fetched.alerts) }
        }
    }

    private fun alertsJustAnswered(locationId: String): Boolean {
        val age = alertsAnswered[locationId]?.let { Duration.between(it, now()) } ?: return false
        return !age.isNegative && age < LIVE_ALERTS_AFTER
    }

    private suspend fun askAlerts(location: SavedLocation): AlertsResult {
        val askedAt = now()
        val result = try {
            alertRepository.getAlerts(location)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AlertsResult.Unavailable
        }
        if (result is AlertsResult.Fetched) alertsAnswered[location.locationId] = askedAt
        return result
    }

    /** Descarga predicción y avisos, actualiza el estado y persiste. */
    private suspend fun fetchInto(locationId: String) {
        val location = locationOf(locationId) ?: return
        val forecast = try {
            weatherRepository.getForecast(location)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin previsión no se llega a preguntar por los avisos.
            val unchecked = location.hasAlertSource && !alertsJustAnswered(locationId)
            updateCity(locationId) { it.copy(alertsFailed = unchecked) }
            throw e
        }
        val updatedAt = now()

        // La zona horaria autoritativa es la de la respuesta: la del buscador
        // puede faltar, y las guardadas de antes no tienen ninguna.
        forecast.timeZone?.let { rememberTimeZone(locationId, it) }

        updateCity(locationId) {
            it.copy(
                daily = forecast.daily,
                hourly = forecast.hourly,
                // Si el endpoint del aire falló se conserva lo que hubiera:
                // un dato de hace una hora dice más que un hueco.
                airQuality = forecast.airQuality.ifEmpty { it.airQuality },
                spread = forecast.spread.ifEmpty { it.spread },
                // La anterior no se conserva: sin ella valen las horas, que son nuevas.
                rain = forecast.rain,
                lastUpdated = updatedAt,
                alertsPending = true,
                timeZone = forecast.timeZone ?: it.timeZone,
            )
        }

        refreshAstro(locationId)

        suspend fun save() = storage.saveWeather(
            locationId = locationId,
            rawJson = forecast.rawJson,
            alerts = _uiState.value.cities[locationId]?.alerts.orEmpty(),
            sunTimes = _uiState.value.cities[locationId]?.sunTimes,
            updatedAt = updatedAt,
            airQualityJson = forecast.airQualityRawJson,
            spreadJson = forecast.spreadRawJson,
            rainJson = forecast.rainRawJson,
            alertsPending = _uiState.value.cities[locationId]?.alertsPending == true,
            alertsFailed = _uiState.value.cities[locationId]?.alertsFailed == true,
        )

        // Antes de preguntar a AEMET: si el proceso muere mientras se le espera,
        // la previsión ya está a salvo. Queda anotado que faltan los avisos,
        // para que al volver no parezca que está todo al día. Un disco lleno no
        // puede impedir que se pregunte por ellos.
        unlessDiskFails { save() }

        // Un fallo de AEMET no debe invalidar la predicción ya obtenida —ni los
        // avisos que ya se conocían: si no se ha podido preguntar se conserva
        // lo que hubiera, igual que con la calidad del aire. Solo una
        // respuesta de verdad sustituye a la anterior, y la lista vacía lo es.
        val fetched = askAlerts(location)
        updateCity(locationId) {
            it.copy(
                alerts = if (fetched is AlertsResult.Fetched) fetched.alerts else it.alerts,
                alertsPending = false,
                alertsFailed = fetched !is AlertsResult.Fetched,
            )
        }
        unlessDiskFails { save() }
    }

    /** La localización guardada con ese id, si sigue en la lista. */
    private fun locationOf(locationId: String): SavedLocation? =
        _uiState.value.locations.firstOrNull { it.locationId == locationId }

    /** Guarda la zona horaria en la localización, si ha cambiado. */
    private suspend fun rememberTimeZone(locationId: String, timeZone: String) {
        val locations = _uiState.value.locations
        val index = locations.indexOfFirst { it.locationId == locationId }
        if (index < 0 || locations[index].timeZone == timeZone) return

        val updated = locations.toMutableList()
        updated[index] = updated[index].copy(timeZone = timeZone)
        _uiState.update { it.copy(locations = updated) }
        unlessDiskFails { storage.saveLocations(updated) }
    }

    /** Fuerza la recarga de un municipio. */
    fun refreshWeather(locationId: String) = loadWeather(locationId, force = true)

    /** Recarga todas las ciudades a la vez, sin vaciar lo que ya se muestra. */
    fun refreshAll() {
        if (_uiState.value.locations.isEmpty() || _uiState.value.isRefreshing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                _uiState.value.locations.map { load(it.locationId) }.joinAll()
                reportFailedRefresh()
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /**
     * Cuenta que lo pedido a mano no se ha podido actualizar.
     *
     * Los refrescos automáticos callan: de esos ya avisa la antigüedad del dato.
     */
    private fun reportFailedRefresh() {
        val state = _uiState.value
        val failed = state.locations.mapNotNull { state.cities[it.locationId] }.filter { it.error != null }
        val error = failed.firstOrNull()?.error ?: return
        val names = if (failed.size == state.locations.size) emptyList() else failed.map { it.name }
        _message.value = UserMessage.RefreshFailed(error, names)
    }

    // ── Paisaje ─────────────────────────────────────────────────────────────

    /**
     * Averigua el paisaje de una ciudad, una sola vez.
     *
     * Si falla no se guarda nada y se vuelve a intentar en el siguiente arranque.
     */
    private fun detectLandscape(location: SavedLocation) {
        val id = location.locationId
        if (_uiState.value.cities[id]?.landscape?.needsDetection == false) return

        viewModelScope.launch {
            val detected = landscapeRepository.detect(location) ?: return@launch
            changeLandscape(id) { it.copy(detected = detected, outdated = false) }
        }
    }

    /** Elige el paisaje a mano; `null` devuelve la ciudad al automático. */
    fun setLandscape(locationId: String, landscape: Landscape?) {
        viewModelScope.launch { changeLandscape(locationId) { it.copy(manual = landscape) } }
    }

    private suspend fun changeLandscape(
        locationId: String,
        change: (LandscapeChoice) -> LandscapeChoice,
    ) {
        // La ciudad puede haberse borrado mientras se preguntaba.
        if (locationOf(locationId) == null) return
        updateCity(locationId) { it.copy(landscape = change(it.landscape)) }
        _uiState.value.cities[locationId]?.let {
            unlessDiskFails { storage.saveLandscape(locationId, it.landscape) }
        }
    }

    // ── Datos solares y lunares ─────────────────────────────────────────────

    /** Recalcula sol y luna del sitio si aún no se hizo hoy. */
    private suspend fun refreshAstro(locationId: String) {
        val location = locationOf(locationId) ?: return
        val lat = location.lat ?: return
        val lon = location.lon ?: return

        // "Hoy" y "ahora" son los del sitio, no los del teléfono: en Tokio el
        // amanecer que toca calcular no es el del día que aquí es hoy.
        val zone = zoneOf(_uiState.value.cities[locationId]?.timeZone ?: location.timeZone)
        val now = LocalDateTime.ofInstant(instant(), zone)
        val today = now.toLocalDate()
        if (astroDay[locationId] == today) return

        // La zona va explícita: por defecto ambos calculan contra la del
        // dispositivo, y entonces el orto de Tokio salía en hora de Madrid.
        val sunTimes = SunCalculator.calculateTimes(now, lat, lon, zone)
        val moonData = MoonCalculator.calculate(now, lat, lon, zone)
        // Al empezar y al acabar el día: la que sale esta noche no es la que se
        // está poniendo por la mañana.
        val moonPasses = listOf(today.atStartOfDay(), today.atTime(23, 59))
            .map { MoonCalculator.calculate(it, lat, lon, zone) }
            .mapNotNull { moon ->
                val rise = moon.moonrise ?: return@mapNotNull null
                // Sin puesta en la ventana buscada, sigue arriba más de un día.
                SkyPass(rise, moon.moonset ?: rise.plusDays(1))
            }
            .distinct()

        // El día de ayer sale de la misma función con otra fecha: no cuesta una
        // petición, y es la única cifra de la tarjeta del sol que cuenta algo
        // que el arco no enseña.
        val dayLength = sunTimes?.let {
            dayLengthOf(
                today = it,
                yesterday = SunCalculator.calculateTimes(now.minusDays(1), lat, lon, zone),
                zone = zone,
            )
        }

        // La forma del arco depende de la latitud y del día, así que se
        // muestrea aquí y no en el Canvas, que se redibuja constantemente.
        val sunPath = sunTimes?.let {
            SkyPath.sun(it.sunrise, it.sunset, lat, lon, zone)
        }.orEmpty()

        val moonPath = if (moonData.moonrise != null && moonData.moonset != null) {
            SkyPath.moon(moonData.moonrise, moonData.moonset, lat, lon, zone)
        } else {
            emptyList()
        }

        // Las dos fases siguientes se resuelven aquí, con el resto de lo
        // astronómico: son una búsqueda de unas cien evaluaciones y no tienen
        // por qué repetirse en cada recomposición de la tarjeta.
        val nextFull = MoonPhases.nextFullMoon(now, zone)
        val nextNew = MoonPhases.nextNewMoon(now, zone)

        val instant = now.atZone(zone).toInstant()
        astroDay[locationId] = today
        updateCity(locationId) {
            it.copy(
                sunTimes = sunTimes,
                dayLength = dayLength,
                moonData = moonData,
                moonPasses = moonPasses,
                sunAloft = SunCalc.sunAltitude(instant, lat, lon) > 0,
                moonAloft = SunCalc.moonAltitude(instant, lat, lon) > 0,
                latitude = lat,
                sunPath = sunPath,
                moonPath = moonPath,
                nextFullMoon = nextFull,
                nextNewMoon = nextNew,
                southernSky = lat < 0,
            )
        }
    }

    // ── Localizaciones ──────────────────────────────────────────────────────

    fun addLocation(location: SavedLocation, switchTo: Boolean = true) {
        viewModelScope.launch {
            val state = _uiState.value
            val existingIndex = state.locations.indexOfFirst {
                it.locationId == location.locationId
            }

            if (existingIndex >= 0) {
                if (switchTo) _uiState.update { it.copy(currentIndex = existingIndex) }
                refreshIfStale(location.locationId)
                refreshLiveAlerts()
                return@launch
            }

            val locations = state.locations + location
            _uiState.update {
                it.copy(
                    locations = locations,
                    cities = it.cities + (
                        location.locationId to CityWeather(
                            locationId = location.locationId,
                            name = location.nombre,
                            timeZone = location.timeZone,
                        )
                        ),
                    currentIndex = if (switchTo) locations.lastIndex else it.currentIndex,
                )
            }

            storage.saveLocations(locations)
            refreshAstro(location.locationId)
            loadWeather(location.locationId)
            detectLandscape(location)
        }
    }

    fun removeLocation(index: Int) {
        viewModelScope.launch {
            val state = _uiState.value
            val location = state.locations.getOrNull(index) ?: return@launch

            val locations = state.locations.toMutableList().apply { removeAt(index) }
            astroDay.remove(location.locationId)
            loads.remove(location.locationId)?.cancel()
            alertLoads.remove(location.locationId)?.cancel()

            _uiState.update {
                it.copy(
                    locations = locations,
                    cities = it.cities - location.locationId,
                    currentIndex = it.currentIndex.coerceIn(0, maxOf(0, locations.lastIndex)),
                )
            }

            val saved = async {
                storage.saveLocations(locations)
                storage.removeWeather(location.locationId)
                    .also { storage.saveLandscape(location.locationId, LandscapeChoice()) }
            }
            lastRemoved = RemovedLocation(
                index = index,
                location = location,
                // Sin la marca de carga: su descarga se acaba de cancelar.
                weather = state.cities[location.locationId]?.copy(isLoading = false),
                saved = saved,
            )

            saved.await()
            refreshLiveAlerts()
        }
    }

    /**
     * Devuelve a su sitio la última ubicación eliminada.
     *
     * El índice se recorta contra la lista actual porque entre el borrado y el
     * "Deshacer" pueden haber cambiado cosas —añadir otra ciudad, reordenar—,
     * y en ese caso vale más colocarla al final que fallar.
     */
    fun undoRemove() {
        val removed = lastRemoved ?: return
        lastRemoved = null

        viewModelScope.launch {
            // Con el borrado a medias, lo que se guarde aquí lo borraría él después.
            val saved = removed.saved.await()

            val state = _uiState.value
            if (state.locations.any { it.locationId == removed.location.locationId }) return@launch

            val index = removed.index.coerceIn(0, state.locations.size)
            val locations = state.locations.toMutableList()
                .apply { add(index, removed.location) }

            _uiState.update {
                it.copy(
                    locations = locations,
                    cities = it.cities + (
                        removed.location.locationId to (
                            removed.weather ?: CityWeather(
                                locationId = removed.location.locationId,
                                name = removed.location.nombre,
                                timeZone = removed.location.timeZone,
                            )
                            )
                        ),
                    currentIndex = index,
                )
            }

            storage.saveLocations(locations)
            saved?.let {
                // Salvo que otro lo escribiera durante la descarga que se canceló:
                // la pantalla no llegó a verlo.
                val unseen = writtenMeanwhile.remove(removed.location.locationId)
                if (!unseen) restored[removed.location.locationId] = it
                unlessDiskFails { storage.restoreWeather(removed.location.locationId, it) }
            }
            refreshAstro(removed.location.locationId)
            refreshIfStale(removed.location.locationId)
            refreshLiveAlerts()
            removed.weather?.let {
                storage.saveLandscape(removed.location.locationId, it.landscape)
            }
            detectLandscape(removed.location)
            advanceClock()
        }
    }

    /**
     * Cambia una ubicación de posición en la lista.
     *
     * El orden es el de la lista guardada: `WeatherStorage` lo conserva
     * escribiendo el índice como prefijo de cada entrada, porque DataStore la
     * almacena en un `Set`.
     */
    fun moveLocation(from: Int, to: Int) {
        if (from == to) return

        viewModelScope.launch {
            val state = _uiState.value
            if (from !in state.locations.indices) return@launch
            if (to !in state.locations.indices) return@launch

            val current = state.currentLocation
            val locations = state.locations.toMutableList().apply {
                add(to, removeAt(from))
            }

            // La ciudad que se está viendo sigue siendo la misma aunque su
            // índice haya cambiado; si no se recalcula, reordenar salta de
            // página.
            val currentIndex = locations
                .indexOfFirst { it.locationId == current?.locationId }
                .takeIf { it >= 0 } ?: state.currentIndex

            _uiState.update { it.copy(locations = locations, currentIndex = currentIndex) }
            storage.saveLocations(locations)
        }
    }

    /**
     * Fija la ciudad activa.
     *
     * Se llama cuando el pager ya se ha asentado, no durante el arrastre: en la
     * app Flutter actualizar el índice a mitad del gesto provocaba un tirón al
     * final del swipe.
     */
    fun onPageSettled(index: Int) {
        if (index == _uiState.value.currentIndex) return
        if (index !in _uiState.value.locations.indices) return

        // Un aviso que no llegó a abrirse no debe saltar al volver a esa ciudad.
        _uiState.value.currentCity?.let { onAlertOpened(it.locationId) }
        _uiState.update { it.copy(currentIndex = index) }

        val locationId = _uiState.value.locations[index].locationId
        viewModelScope.launch { refreshAstro(locationId) }
        refreshIfStale(locationId)
        refreshLiveAlerts()
    }

    /** Va a una ciudad y abre uno de sus avisos. Sin la ciudad en la lista no hace nada. */
    fun openAlert(locationId: String, alert: AlertKey) {
        val state = _uiState.value
        if (!state.isInitialized) {
            requestedAlert = locationId to alert
            return
        }
        val index = state.locations.indexOfFirst { it.locationId == locationId }
        if (index < 0) return
        onPageSettled(index)
        updateCity(locationId) { it.copy(openAlert = alert) }

        // Si ya no existe, que no se abra solo horas después con otro igual.
        openAlertJob?.cancel()
        openAlertJob = viewModelScope.launch {
            delay(OPEN_ALERT_WAIT_MILLIS)
            onAlertOpened(locationId)
        }
    }

    fun onAlertOpened(locationId: String) {
        if (_uiState.value.cities[locationId]?.openAlert == null) return
        updateCity(locationId) { it.copy(openAlert = null) }
    }

    // ── Geolocalización ─────────────────────────────────────────────────────

    fun addCurrentLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true) }
            try {
                val position = locationRepository.getCurrentPosition()
                val nearest = locationRepository.findNearest(position.lat, position.lon)
                if (nearest != null) {
                    addLocation(knownPosition(nearest) ?: nearest, switchTo = true)
                } else {
                    reportLocationError(ErrorReason.PLACE_UNKNOWN)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LocationException) {
                reportLocationError(e.reason)
            } catch (e: Exception) {
                reportLocationError(ErrorReason.LOCATION_UNKNOWN)
            } finally {
                _uiState.update { it.copy(isLocating = false) }
            }
        }
    }

    /**
     * La ciudad que ya se añadió desde aquí mismo, si la hay.
     *
     * La posición aproximada de Android baila un par de kilómetros entre una
     * lectura y otra, así que por el identificador solo se duplicaría.
     */
    private fun knownPosition(place: SavedLocation): SavedLocation? =
        _uiState.value.locations.firstOrNull { saved ->
            saved.locationId.startsWith(GEO_PREFIX) && saved.nombre == place.nombre &&
                saved.lat != null && saved.lon != null && place.lat != null && place.lon != null &&
                distanceKm(saved.lat, saved.lon, place.lat, place.lon) <= SAME_POSITION_KM
        }

    /** No se ha concedido el permiso de ubicación. */
    fun onLocationDenied() = reportLocationError(ErrorReason.LOCATION_PERMISSION)

    // No es un fallo de la ciudad que se ve, así que no va en ella.
    private fun reportLocationError(reason: ErrorReason) {
        _message.value = UserMessage.LocationFailed(CityError(reason))
    }

    /** Ya se ha visto entero. Hasta entonces se conserva, por si se gira el móvil. */
    fun onMessageShown(shown: UserMessage) {
        _message.compareAndSet(shown, null)
    }

    // ── Búsqueda ────────────────────────────────────────────────────────────

    fun search(query: String) {
        searchJob?.cancel()

        if (query.isBlank()) {
            clearSearch()
            return
        }

        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(search = SearchState.Loading) }
            // Pequeño respiro para no buscar en cada pulsación.
            delay(SEARCH_DEBOUNCE_MILLIS)
            try {
                val found = locationRepository.searchByName(query)
                ensureActive()
                candidates = found
                _uiState.update { it.copy(search = SearchState.Results(rank(candidates, it.searchNearby))) }
            } catch (e: CancellationException) {
                // Ya hay otra búsqueda: esta no puede tocar lo suyo.
                throw e
            } catch (e: Exception) {
                candidates = emptyList()
                val error = (e as? OpenMeteoException)?.let { CityError(it.reason, it.statusCode) }
                    ?: CityError(ErrorReason.UNKNOWN)
                _uiState.update { it.copy(search = SearchState.Error(error)) }
            }
        }
    }

    /**
     * Activa o desactiva el orden por cercanía.
     *
     * No se vuelve a buscar: se reordenan los candidatos que ya están en
     * memoria, así que el check responde al instante.
     */
    fun setSearchNearby(enabled: Boolean) {
        if (enabled) viewModelScope.launch { resolveSearchOrigin() }
        _uiState.update { it.copy(searchNearby = enabled) }
        rankAgain()
    }

    /** Reordena lo que se enseña, si se enseña algo. */
    private fun rankAgain() = _uiState.update {
        if (it.search is SearchState.Results) {
            it.copy(search = SearchState.Results(rank(candidates, it.searchNearby)))
        } else {
            it
        }
    }

    /**
     * Punto desde el que se mide la cercanía.
     *
     * Primero la posición real; si no hay permiso, o el GPS está apagado, o
     * tarda demasiado, se cae a la ciudad que se está viendo. Así el check
     * nunca se queda sin hacer nada, que es lo que pasaría atado solo al GPS.
     */
    private suspend fun resolveSearchOrigin() {
        val gps = orNull { locationRepository.getCurrentPosition() }
        if (gps != null) {
            searchOrigin = gps
        } else {
            val city = _uiState.value.currentLocation
            val lat = city?.lat
            val lon = city?.lon
            if (lat != null && lon != null) searchOrigin = Coordinates(lat, lon)
        }
        // La posición puede llegar después de haber marcado el check.
        rankAgain()
    }

    /**
     * Ordena y acota los candidatos.
     *
     * Sin cercanía se respeta el orden de Open-Meteo, que es por relevancia y
     * población. Con cercanía manda la distancia, que es lo que rescata al
     * pueblo homónimo de al lado frente a la capital del otro hemisferio.
     */
    private fun rank(candidates: List<SavedLocation>, nearby: Boolean): List<SearchResult> {
        val origin = searchOrigin
        if (!nearby || origin == null) {
            return candidates.take(MAX_SEARCH_RESULTS).map { SearchResult(it) }
        }

        return candidates
            .mapNotNull { location ->
                val lat = location.lat ?: return@mapNotNull null
                val lon = location.lon ?: return@mapNotNull null
                SearchResult(location, distanceKm(origin.lat, origin.lon, lat, lon))
            }
            .sortedBy { it.distanceKm }
            .take(MAX_SEARCH_RESULTS)
    }

    fun clearSearch() {
        searchJob?.cancel()
        candidates = emptyList()
        _uiState.update { it.copy(search = SearchState.Idle) }
    }

    // ── Actualización en segundo plano ──────────────────────────────────────

    fun setBackgroundInterval(interval: BackgroundInterval) {
        viewModelScope.launch {
            storage.saveBackgroundInterval(interval.name)
            _uiState.update { it.copy(backgroundInterval = interval) }
        }
    }

    fun setUiScale(scale: UiScale) {
        viewModelScope.launch {
            storage.saveUiScaleIndex(scale.ordinal)
            _uiState.update { it.copy(uiScale = scale) }
        }
    }

    fun setUnits(units: Units) {
        viewModelScope.launch {
            storage.saveUnits(units)
            _uiState.update { it.copy(units = units) }
        }
    }

    fun setAlertNotifications(enabled: Boolean) {
        viewModelScope.launch {
            storage.saveAlertNotifications(enabled)
            // Apagarlas olvida qué se había anunciado: al volver a encenderlas
            // interesa saber qué hay ahora, no callar por lo que se avisó antes.
            if (!enabled) storage.saveNotifiedAlerts(emptySet())
            _uiState.update { it.copy(alertNotifications = enabled) }
        }
    }

    // ── Utilidades ──────────────────────────────────────────────────────────

    /**
     * Guarda algo que se puede volver a averiguar.
     *
     * Con el disco lleno la app sigue con lo que tiene en memoria; sin esto se
     * cerraba en cada arranque.
     */
    private suspend fun unlessDiskFails(save: suspend () -> Unit) {
        try {
            save()
        } catch (e: IOException) {
            Log.w(TAG, "No se ha podido guardar: ${e.message}")
        }
    }

    /** Cambia los datos de una ciudad; si ya no está en la lista, no la resucita. */
    private fun updateCity(locationId: String, transform: (CityWeather) -> CityWeather) {
        _uiState.update { state ->
            val name = state.locations.firstOrNull { it.locationId == locationId }?.nombre
                ?: return@update state
            val current = state.cities[locationId]
                ?: CityWeather(locationId = locationId, name = name)
            state.copy(cities = state.cities + (locationId to transform(current).copy(name = name, now = instant())))
        }
    }

    companion object {
        private const val TAG = "WeatherViewModel"
        private const val CLOCK_REFRESH_MILLIS = 60_000L
        private const val SEARCH_DEBOUNCE_MILLIS = 200L
        private const val SAME_POSITION_KM = 5.0

        /** Lo que se espera a que llegue el aviso de una notificación: AEMET puede tardar. */
        private const val OPEN_ALERT_WAIT_MILLIS = 60_000L

        /** Antigüedad a partir de la cual la previsión se vuelve a pedir sola. */
        private val STALE_AFTER: Duration = Duration.ofMinutes(30)

        /**
         * Lo mismo para los avisos de MeteoAlarm. Con el minuto entre miradas y los
         * dos que se comparte el feed, el retraso no llega a siete.
         */
        private val LIVE_ALERTS_AFTER: Duration = Duration.ofMinutes(4)

        /**
         * Resultados que se muestran, de los 100 que se piden.
         *
         * Se piden muchos para poder ordenarlos por cercanía, pero enseñarlos
         * todos convertiría la lista en un catálogo.
         */
        private const val MAX_SEARCH_RESULTS = 25

        /** Ventana a cada lado del orto y del ocaso donde el cielo transiciona. */

        /** Se conserva como puerta de entrada; la lógica vive en el dominio. */
        fun phaseFor(
            sunTimes: SunTimes?,
            now: LocalDateTime = LocalDateTime.now(),
        ): SunPhase = sunPhaseAt(sunTimes, now)
    }
}
