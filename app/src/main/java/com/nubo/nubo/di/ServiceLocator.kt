package com.nubo.nubo.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.location.LocationService
import com.nubo.nubo.data.remote.AlertService
import com.nubo.nubo.data.remote.HttpClient
import com.nubo.nubo.data.remote.MarineApi
import com.nubo.nubo.data.remote.MeteoAlarmService
import com.nubo.nubo.data.remote.MeteoAlarmZones
import com.nubo.nubo.data.remote.AemetZoneService
import com.nubo.nubo.data.remote.AirQualityApi
import com.nubo.nubo.data.remote.EnsembleApi
import com.nubo.nubo.data.remote.GeocodingApi
import com.nubo.nubo.data.remote.ReverseGeocodingApi
import com.nubo.nubo.data.remote.OpenMeteoApi
import com.nubo.nubo.data.remote.UpdateService
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertRepositoryImpl
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LandscapeRepositoryImpl
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.LocationRepositoryImpl
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.data.repository.WeatherRepositoryImpl
import com.nubo.nubo.ui.weather.UpdateViewModel
import com.nubo.nubo.ui.weather.WeatherViewModel

/**
 * Dependencias compartidas.
 *
 * Se resuelve a mano en vez de con Hilt: la app tiene dos ViewModel y un
 * puñado de servicios, así que un contenedor completo añadiría procesadores de
 * anotaciones y tiempo de compilación sin resolver ningún problema real.
 *
 * La lista de municipios de AEMET se comparte a propósito: son unos 8.000
 * registros y conviene que el worker y la interfaz reutilicen la misma copia en
 * memoria.
 */
object ServiceLocator {

    private val http by lazy { HttpClient() }

    // Compartido entre la interfaz y el worker: recuerda los avisos de cada
    // área unos minutos.
    private val alertService by lazy { AlertService(http) }

    private val geocodingApi by lazy { GeocodingApi(http) }
    private val reverseGeocodingApi by lazy { ReverseGeocodingApi(http) }

    private val openMeteoApi by lazy { OpenMeteoApi(http) }
    private val airQualityApi by lazy { AirQualityApi(http) }
    private val ensembleApi by lazy { EnsembleApi(http) }

    @Volatile
    private var storage: WeatherStorage? = null

    fun weatherStorage(context: Context): WeatherStorage =
        storage ?: synchronized(this) {
            storage ?: WeatherStorage(context.applicationContext).also { storage = it }
        }

    @Volatile
    private var meteoAlarm: MeteoAlarmService? = null

    // Compartido como el de AEMET; necesita el contexto para leer sus zonas.
    private fun meteoAlarmService(context: Context): MeteoAlarmService =
        meteoAlarm ?: synchronized(this) {
            meteoAlarm ?: context.applicationContext.assets.let { assets ->
                MeteoAlarmService(http, MeteoAlarmZones { assets.open(MeteoAlarmZones.ASSET) })
            }.also { meteoAlarm = it }
        }

    @Volatile
    private var aemetZones: AemetZoneService? = null

    private fun aemetZoneService(context: Context): AemetZoneService =
        aemetZones ?: synchronized(this) {
            aemetZones ?: context.applicationContext.assets.let { assets ->
                AemetZoneService { assets.open(AemetZoneService.ASSET) }
            }.also { aemetZones = it }
        }

    fun locationRepository(context: Context): LocationRepository = LocationRepositoryImpl(
        geocoding = geocodingApi,
        reverseGeocoding = reverseGeocodingApi,
        zoneService = aemetZoneService(context),
        locationService = LocationService(context.applicationContext),
        rememberZone = weatherStorage(context)::saveAlertZone,
    )

    fun weatherRepository(): WeatherRepository =
        WeatherRepositoryImpl(openMeteoApi, airQualityApi, ensembleApi)

    fun landscapeRepository(): LandscapeRepository =
        LandscapeRepositoryImpl(geocodingApi, MarineApi(http))

    // Necesita el repositorio de ubicaciones para resolver la zona de aviso
    // del municipio, y ese sí depende del contexto.
    fun alertRepository(context: Context): AlertRepository = AlertRepositoryImpl(
        locationRepository = locationRepository(context),
        alertService = alertService,
        meteoAlarm = meteoAlarmService(context),
    )

    fun updateService(context: Context): UpdateService =
        UpdateService(context.applicationContext, http)

    fun updateViewModelFactory(context: Context): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val service = updateService(context)
                return UpdateViewModel(service::checkForUpdates, service::downloadAndInstall) as T
            }
        }

    /** Factoría del ViewModel de la pantalla del tiempo. */
    fun weatherViewModelFactory(context: Context): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = context.applicationContext
                return WeatherViewModel(
                    weatherRepository = weatherRepository(),
                    alertRepository = alertRepository(appContext),
                    locationRepository = locationRepository(appContext),
                    landscapeRepository = landscapeRepository(),
                    storage = weatherStorage(appContext),
                ) as T
            }
        }
}
