package com.nubo.nubo.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.di.ServiceLocator
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.ui.weather.intervalNamed
import kotlinx.coroutines.CancellationException
import java.time.Instant

/**
 * Refresca en segundo plano la predicción de todas las ciudades guardadas.
 *
 * No pasa por el ViewModel: construye sus propias dependencias porque corre sin
 * interfaz, posiblemente con la app cerrada. Un fallo en una ciudad no aborta
 * las demás.
 *
 * Deja también al día los avisos de la caché, para que al abrir la app cuadren
 * con la previsión, pero no los anuncia: eso es de [AlertsWorker].
 */
class BackgroundUpdateWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val storage: WeatherStorage = ServiceLocator.weatherStorage(context),
    private val weatherRepository: WeatherRepository = ServiceLocator.weatherRepository(),
    private val alertRepository: AlertRepository = ServiceLocator.alertRepository(context),
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Hasta la 1.5.4 esta tarea era también la de los avisos. Quien actualice
        // sin abrir la app sigue teniendo programada solo esta, y sin este paso
        // se quedaría sin notificaciones hasta abrirla.
        if (storage.loadAlertNotifications()) {
            val interval = intervalNamed(
                storage.loadBackgroundInterval(),
                storage.loadLegacyBackgroundIntervalIndex(),
            )
            BackgroundSchedule.scheduleAlerts(applicationContext, interval)
        }

        val locations = storage.loadLocations()
        if (locations.isEmpty()) return Result.success()

        val updated = locations.count { update(it) }
        Log.d(TAG, "Actualizadas $updated/${locations.size} ciudades")

        return if (BackgroundSchedule.shouldRetry(updated, runAttemptCount)) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    /** Actualiza una ciudad; `false` si no se ha podido bajar su previsión. */
    private suspend fun update(location: SavedLocation): Boolean = try {
        val forecast = weatherRepository.getForecast(location)

        // Antes de preguntar a AEMET: si no contesta o el sistema corta la tarea
        // mientras se le espera, la previsión ya está a salvo.
        storage.saveWeather(
            locationId = location.locationId,
            rawJson = forecast.rawJson,
            alerts = null,
            // El sol y la luna los recalcula la app al abrirse; aquí solo
            // importa dejar frescos predicción y avisos.
            sunTimes = null,
            updatedAt = Instant.now(),
            airQualityJson = forecast.airQualityRawJson,
            spreadJson = forecast.spreadRawJson,
            rainJson = forecast.rainRawJson,
            alertsPending = true,
        )

        val fetched = alertRepository.getAlerts(location)
        storage.saveAlerts(location.locationId, (fetched as? AlertsResult.Fetched)?.alerts)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Error actualizando una ciudad: ${e.message}")
        false
    }

    private companion object {
        const val TAG = "BgUpdate"
    }
}
