package com.nubo.nubo.ui.weather

import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.astro.DayLength
import com.nubo.nubo.domain.astro.MoonData
import com.nubo.nubo.domain.astro.SunTimes
import com.nubo.nubo.domain.model.AirQualityForecast
import com.nubo.nubo.domain.model.CityError
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.DailySpread
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.RainStep
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.zoneOf
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.RainOutlook
import com.nubo.nubo.domain.weather.WeatherCode
import com.nubo.nubo.domain.weather.WeatherCodeGroup
import com.nubo.nubo.domain.weather.WeatherDescription
import com.nubo.nubo.domain.landscape.Region
import com.nubo.nubo.domain.landscape.CityLandscape
import com.nubo.nubo.domain.weather.SunPhase
import com.nubo.nubo.ui.scene.SceneAir
import com.nubo.nubo.ui.scene.SceneLife
import com.nubo.nubo.ui.scene.SceneMoon
import com.nubo.nubo.ui.scene.SceneSpec
import com.nubo.nubo.ui.scene.SceneWeather
import com.nubo.nubo.ui.scene.SkyPass
import com.nubo.nubo.ui.scene.SkyPosition
import com.nubo.nubo.ui.scene.isWindy
import com.nubo.nubo.ui.scene.windSlant
import com.nubo.nubo.domain.weather.AlertKey
import com.nubo.nubo.domain.weather.rainOutlook
import com.nubo.nubo.domain.weather.sunPhaseAt
import kotlinx.coroutines.Deferred
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import com.nubo.nubo.domain.model.Units

/** Estado de una ciudad concreta. */
data class CityWeather(
    val locationId: String,
    val name: String,
    /**
     * Zona horaria del sitio.
     *
     * Los días, el sol y los avisos se leen en la hora local del sitio, así
     * que compararlos con el reloj del teléfono solo funciona si ambos
     * coinciden. Mientras la app fue solo española casi colaba —salvo
     * Canarias, que va una hora por detrás—, pero con ciudades de todo el
     * mundo hay que comparar contra la hora de allí.
     */
    val timeZone: String? = null,
    val isLoading: Boolean = false,
    val error: CityError? = null,
    val daily: List<DailyForecast> = emptyList(),
    val hourly: List<HourlyForecast> = emptyList(),
    val alerts: List<WeatherAlert> = emptyList(),
    /** La previsión es nueva, pero aún no se ha terminado de preguntar por los avisos. */
    val alertsPending: Boolean = false,
    /**
     * La última vez no se pudo preguntar por los avisos: los que haya pueden estar
     * anticuados, y si no hay ninguno no significa que no los haya.
     */
    val alertsFailed: Boolean = false,
    /** Aviso por abrir, el de la notificación pulsada; se borra en cuanto se abre. */
    val openAlert: AlertKey? = null,
    /**
     * Serie horaria de calidad del aire. Vacía si su endpoint falló o si la
     * caché es anterior a la tarjeta de condiciones.
     */
    val airQuality: List<AirQualityForecast> = emptyList(),
    /** Lo incierto que es cada día. Vacía si el ensemble falló o la caché es anterior a él. */
    val spread: List<DailySpread> = emptyList(),
    /** Lluvia por cuartos de hora. Vacía donde no hay dato real. */
    val rain: List<RainStep> = emptyList(),
    val sunTimes: SunTimes? = null,
    /** Paisaje del fondo: el detectado y el elegido a mano. */
    val landscape: CityLandscape = CityLandscape(),
    /** Latitud, para saber en qué estación está. */
    val latitude: Double? = null,
    /**
     * Pasos de la luna que tocan hoy: el que venía de ayer y el que empieza hoy.
     *
     * [moonData] solo lleva uno, el que estaba en curso al calcularlo.
     */
    val moonPasses: List<SkyPass> = emptyList(),
    /**
     * Si el sol está sobre el horizonte los días en que ni sale ni se pone: distingue
     * el verano polar de la noche polar. Nulo mientras no se haya calculado.
     */
    val sunAloft: Boolean? = null,
    /** Lo mismo para la luna, que cerca de los polos pasa días sin ponerse. */
    val moonAloft: Boolean = false,
    val moonData: MoonData? = null,
    /** Cuánto dura el día de hoy y cuánto ha cambiado desde ayer. */
    val dayLength: DayLength? = null,
    /** Próxima luna llena en la zona de la ciudad, o nulo si no se ha calculado. */
    val nextFullMoon: LocalDateTime? = null,
    /** Próxima luna nueva, igual. */
    val nextNewMoon: LocalDateTime? = null,
    /**
     * Si la ciudad está al sur del ecuador.
     *
     * Desde allí la luna se ve del revés, y el icono de la fase se dibuja
     * espejado. Es un dato del sitio, no del tiempo, pero viaja con lo lunar
     * porque es lo único que lo usa.
     */
    val southernSky: Boolean = false,
    /**
     * Trayectorias del sol y de la luna, normalizadas. Ver `SkyPath`.
     *
     * No se persisten: dependen del día y de la latitud, y recalcularlas al
     * arrancar cuesta menos que serializarlas.
     */
    val sunPath: List<Float> = emptyList(),
    val moonPath: List<Float> = emptyList(),
    /** Cuándo se descargó. Un instante, para que no dependa del huso del móvil. */
    val lastUpdated: Instant? = null,
    /**
     * El momento con el que se pinta la ciudad; el ViewModel lo adelanta cada minuto.
     *
     * Es un dato y no una lectura del reloj porque Compose se salta la página si
     * la ciudad no cambia, y «Ahora» se quedaba en la hora a la que se abrió.
     */
    val now: Instant = Instant.now(),
) {
    /** Zona del sitio; la del dispositivo si aún no se conoce. */
    val zone: ZoneId get() = zoneOf(timeZone)

    /** [now] en la hora local del sitio. */
    val nowThere: LocalDateTime get() = LocalDateTime.ofInstant(now, zone)

    /** Los de [alerts] que no han caducado desde que se descargaron. */
    val activeAlerts: List<WeatherAlert>
        get() = nowThere.let { now -> alerts.filter { it.isActiveAt(now) } }

    /** Hora de predicción más próxima al momento actual. */
    private val closestHour: HourlyForecast?
        get() {
            if (hourly.isEmpty()) return null
            return hourly.minByOrNull {
                Duration.between(it.dateTime.toInstant(), now).abs().toMillis()
            }
        }

    val currentTemperature: Int? get() = closestHour?.temperature
    val skyCode: String get() = closestHour?.skyStateCode.orEmpty()
    /** Fenómeno de la hora en curso; su texto lo resuelve la interfaz. */
    val skyDescription: WeatherDescription
        get() = WeatherCode.fromCode(skyCode).description

    /** Cuándo empieza o para de llover, si es pronto. */
    val rainOutlook: RainOutlook?
        get() = rainOutlook(
            steps = rain,
            hourly = hourly,
            now = now,
            wetNow = WeatherCodeGroup.fromCode(skyCode).let { it.hasRain || it.hasSnow },
        )

    /**
     * Fase solar **de este sitio**, con su propio reloj.
     *
     * No hay una fase solar de la aplicación. Cuando la había, deslizar de A
     * Coruña a Toronto pintaba Toronto con el gradiente de mediodía y las
     * estrellas encima: el cielo salía del estado global —la fase de la ciudad
     * activa— mientras las estrellas salían del código horario de Toronto, que
     * sí es por sitio. Dos fuentes distintas para lo mismo.
     */
    val sunPhase: SunPhase
        get() = if (sunTimes == null && sunAloft == false) {
            SunPhase.NIGHT
        } else {
            sunPhaseAt(sunTimes, nowThere)
        }

    /** Polvo en suspensión de la hora en curso, si se sabe. */
    private val dustNow: Double?
        get() {
            return airQuality.minByOrNull { Duration.between(it.dateTime.toInstant(), now).abs() }
                // El modelo se acaba antes que la previsión: un dato de otro día no vale.
                ?.takeIf { Duration.between(it.dateTime.toInstant(), now).abs() <= Duration.ofHours(2) }
                ?.dust
        }

    /** Lo que decide el dibujo del fondo. */
    val scene: SceneSpec
        get() {
            // Qué luces, humo o playa hay depende también del sitio.
            val place = landscape.shown
            val phase = sunPhase
            val weather = SceneWeather.fromSkyCode(skyCode)
            val hour = closestHour
            val windy = isWindy(hour?.windSpeed, hour?.windGusts)
            return SceneSpec(
                life = SceneLife.of(nowThere, place, phase, weather, hour?.temperature, latitude),
                landscape = place,
                // Solo en la costa: tierra adentro no se vería, y fundiría dos dibujos iguales.
                roughSea = place.terrain == Terrain.COAST &&
                    alerts.any { it.type == AlertType.COASTAL && it.isInForceAt(nowThere) },
                phase = phase,
                weather = weather,
                air = SceneAir.of(weather, phase, hour?.temperature, dustNow),
                windy = windy,
                // Sin viento fuerte no se nota, y fundiría dos dibujos iguales.
                windToLeft = windy && windSlant(hour?.windSpeed, hour?.windDirectionDegrees) < 0f,
                // De día no se ve: sin esto, cambiar de fase fundiría dos dibujos iguales.
                moon = if (phase == SunPhase.NIGHT) {
                    SceneMoon.of(moonData?.phase, southernSky)
                } else {
                    SceneMoon.FULL
                },
                // A mediodía el astro cambia de lado. Cubierto no se ve, y fundiría lo mismo.
                lightOnRight = weather.overcast ||
                    skyPosition.isLightOnRight(night = phase == SunPhase.NIGHT),
                decor = locationId.hashCode(),
                region = Region.of(timeZone),
            )
        }

    /** Por dónde van el sol y la luna. Aparte de [scene] porque se mueve cada minuto. */
    val skyPosition: SkyPosition
        get() {
            val now = nowThere
            return SkyPosition(
                // El margen es el de las fases: media hora de luz a cada lado. Sin
                // orto ni ocaso, en el verano polar, se deja a media mañana.
                sun = sunTimes?.let { SkyPass(it.sunrise, it.sunset).progressAt(now, margin = 31) }
                    ?: if (sunTimes == null && sunAloft != false) 0.3f else null,
                moon = moonPasses.firstNotNullOfOrNull { it.progressAt(now) }
                    ?: if (moonPasses.isEmpty() && moonAloft) 0.3f else null,
                mirrored = southernSky,
            )
        }

    /** Viento de la hora en curso; mueve las nubes o inclina la lluvia del fondo. */
    val windSpeed: Int? get() = closestHour?.windSpeed
    val windDegrees: Int? get() = closestHour?.windDirectionDegrees

    // ── Condiciones por día ─────────────────────────────────────────────────

    /**
     * Peor índice de calidad del aire de cada día.
     *
     * Se agrega aquí porque su API no tiene bloque diario, solo la serie
     * horaria. Se toma el **máximo** y no la media: de un día lo que importa
     * es lo malo que llegó a ponerse, que es además como se publica
     * habitualmente el índice europeo.
     *
     * Los días que el modelo no alcanza —a partir del quinto, más o menos—
     * simplemente no aparecen en el mapa, y su casilla enseña un guion.
     */
    val airQualityByDay: Map<LocalDate, Int>
        get() = airQuality
            .groupBy { it.dateTime.toLocalDate() }
            .mapValues { (_, samples) -> samples.maxOf { it.europeanAqi } }

    /**
     * De hoy en adelante: [daily] trae también ayer, y una caché vieja, más días pasados.
     *
     * Si ya han pasado todos se enseñan igual, que es mejor que nada.
     */
    val upcomingDays: List<DailyForecast>
        get() {
            val today = nowThere.toLocalDate()
            return daily.filter { it.date >= today }.ifEmpty { daily }
        }

    /**
     * Máximas de hoy y de ayer, o nulo si falta alguna.
     *
     * Las máximas y no la temperatura de esta hora, que cambia con cualquier nube.
     */
    val maxTodayAndYesterday: Pair<Int, Int>?
        get() {
            val today = nowThere.toLocalDate()
            fun maxOf(date: LocalDate) = daily.firstOrNull { it.date == date }?.tempMax
            return (maxOf(today) ?: return null) to (maxOf(today.minusDays(1)) ?: return null)
        }

    /**
     * [spread], si es de la misma tanda que la previsión o de la víspera.
     *
     * Si el ensemble falla se conserva el anterior, pero lo incierto que era un día
     * visto desde lejos no vale cuando ya está encima. Empieza el día en que se pidió.
     */
    val currentSpread: List<DailySpread>
        get() {
            val asked = spread.firstOrNull()?.date ?: return emptyList()
            // El primer día de `daily` es la víspera de la descarga, así que no sirve.
            val forecastStart = lastUpdated?.atZone(zone)?.toLocalDate()
                ?: daily.firstOrNull()?.date
                ?: return emptyList()
            return if (asked < forecastStart.minusDays(1)) emptyList() else spread
        }

    val hasData: Boolean get() = daily.isNotEmpty() && hourly.isNotEmpty()

    /** Máxima y mínima de hoy; si hoy no está, se usa el primer día. */
    val todayRange: Pair<Int?, Int?>
        get() {
            val today = nowThere.toLocalDate()
            val days = upcomingDays
            val day = days.firstOrNull { it.date == today } ?: days.firstOrNull() ?: return null to null
            return day.tempMax to day.tempMin
        }

    /**
     * Antigüedad de los datos, para el indicador de frescura.
     *
     * Devuelve la magnitud y su unidad, no la frase: "hace 5 min" y "5 min
     * ago" no se diferencian solo en las palabras, también en el orden, así
     * que armarla aquí impediría traducirla. `null` si nunca se ha cargado.
     */
    val dataAge: DataAge?
        get() {
            val updated = lastUpdated ?: return null
            val diff = Duration.between(updated, now)
            return when {
                diff.toDays() >= 1 -> DataAge(AgeUnit.DAYS, diff.toDays())
                diff.toHours() >= 1 -> DataAge(AgeUnit.HOURS, diff.toHours())
                diff.toMinutes() >= 1 -> DataAge(AgeUnit.MINUTES, diff.toMinutes())
                else -> DataAge(AgeUnit.JUST_NOW, 0)
            }
        }

    /**
     * Si los datos tienen [maxAge] o más en el momento [now].
     *
     * Una descarga fechada en el futuro —se ha atrasado el reloj— cuenta como
     * vieja: si no, no se refrescaría hasta que la hora la alcanzase.
     */
    fun isOlderThan(maxAge: Duration, now: Instant): Boolean {
        val updated = lastUpdated ?: return true
        val age = Duration.between(updated, now)
        return age.isNegative || age >= maxAge
    }
}

/** Antigüedad de los datos: cuánto y de qué. */
data class DataAge(val unit: AgeUnit, val amount: Long)

enum class AgeUnit { JUST_NOW, MINUTES, HOURS, DAYS }

/** Cada cuánto se refresca el tiempo en segundo plano. */
/**
 * Cuánto se agranda la interfaz entera.
 *
 * Multiplica la **densidad**, no solo el tamaño de letra: así crecen a la vez
 * los textos y las cajas que los contienen y las proporciones se mantienen. Con
 * solo la letra, las casillas de medida fija —la probabilidad, las
 * temperaturas, el alto de la gráfica— se quedarían igual y el texto las
 * reventaría.
 *
 * Lo que no crece es la pantalla, así que a más tamaño cabe menos: las horas
 * por bloque y las filas de días se adaptan a lo que queda, no al ajuste.
 */
enum class UiScale(val factor: Float) {
    SMALL(1f),
    MEDIUM(1.15f),
    LARGE(1.3f),
    HUGE(1.45f),
}

/**
 * Cada cuánto se refresca la predicción con la app cerrada.
 *
 * El orden de declaración es el de la pantalla, de más frecuente a menos, y
 * puede cambiar sin romper nada: la preferencia se guarda por **nombre** y no
 * por posición. Se guardaba por posición, y por eso meter "cada 6 horas" en su
 * sitio habría convertido el "cada 12 horas" de quien ya lo tenía elegido en
 * "cada 6 horas" al actualizar. `intervalNamed` se encarga de leer las dos
 * formas; ver [WeatherViewModel].
 */
enum class BackgroundInterval(val hours: Long?) {
    OFF(null),
    EVERY_6H(6),
    EVERY_12H(12),
    EVERY_24H(24),
}

/**
 * El intervalo guardado, leyendo las dos formas en que ha podido guardarse.
 *
 * Manda el **nombre**. Mientras no lo haya se cae a la posición que escribían
 * las versiones anteriores a 1.4.5, y esa posición se interpreta con la lista
 * **de entonces** —apagado, 12 h, 24 h—, que es lo que significaba cuando se
 * escribió: leerla con la lista de ahora le daría "cada 6 horas" a quien eligió
 * "cada 12 horas". Un nombre desconocido cae a apagado y no a la primera
 * opción de la lista, porque no refrescar nunca es la única equivocación que no
 * gasta batería ni datos a espaldas de nadie.
 */
internal fun intervalNamed(name: String?, legacyIndex: Int?): BackgroundInterval {
    if (name != null) {
        return BackgroundInterval.entries.firstOrNull { it.name == name }
            ?: BackgroundInterval.OFF
    }

    val anteriores = listOf(
        BackgroundInterval.OFF,
        BackgroundInterval.EVERY_12H,
        BackgroundInterval.EVERY_24H,
    )
    return legacyIndex?.let { anteriores.getOrNull(it) } ?: BackgroundInterval.OFF
}

/**
 * Una ubicación borrada que todavía se puede recuperar con "Deshacer".
 *
 * Guarda su posición original para devolverla al mismo sitio, no al final.
 */
data class RemovedLocation(
    val index: Int,
    val location: SavedLocation,
    val weather: CityWeather?,
    /** Lo que había en disco; termina cuando el borrado ha acabado. */
    val saved: Deferred<String?>,
)

/**
 * Un resultado de búsqueda.
 *
 * La distancia no vive en [SavedLocation] porque es circunstancial —depende de
 * dónde estés al buscar— y esa sí se persiste.
 */
data class SearchResult(
    val location: SavedLocation,
    val distanceKm: Double? = null,
)

/** Cómo va el buscador. */
sealed interface SearchState {
    /** No hay nada escrito. */
    data object Idle : SearchState

    data object Loading : SearchState

    /** Lo encontrado; vacío es que no hay ningún sitio con ese nombre. */
    data class Results(val items: List<SearchResult>) : SearchState

    /** No se ha podido buscar. */
    data class Error(val error: CityError) : SearchState
}

/** Estado completo de la pantalla principal. */
data class WeatherUiState(
    val locations: List<SavedLocation> = emptyList(),
    val cities: Map<String, CityWeather> = emptyMap(),
    val currentIndex: Int = 0,
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val search: SearchState = SearchState.Idle,
    /** Si los resultados se ordenan por cercanía en vez de por relevancia. */
    val searchNearby: Boolean = false,
    val backgroundInterval: BackgroundInterval = BackgroundInterval.OFF,
    /** Avisar por notificación de los avisos nuevos. Solo España. */
    val alertNotifications: Boolean = false,
    /** Unidades con las que se pintan temperaturas y viento. */
    val units: Units = Units(),
    /** Cuánto se agranda la interfaz. */
    val uiScale: UiScale = UiScale.SMALL,
    val isInitialized: Boolean = false,
) {
    val currentLocation: SavedLocation? get() = locations.getOrNull(currentIndex)

    val currentMunicipioId: String get() = currentLocation?.locationId.orEmpty()

    fun cityAt(index: Int): CityWeather? =
        locations.getOrNull(index)?.let { cities[it.locationId] }

    val currentCity: CityWeather? get() = cityAt(currentIndex)
}
