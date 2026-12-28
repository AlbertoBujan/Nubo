package com.nubo.nubo.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.notification.AlertNotifier
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.di.ServiceLocator
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.hasAlertSource
import com.nubo.nubo.domain.model.zoneOf
import com.nubo.nubo.domain.weather.AlertNotifications
import kotlinx.coroutines.CancellationException
import java.time.LocalDateTime

/**
 * Busca avisos nuevos y los anuncia.
 *
 * No toca la previsión, así que una caída de Open-Meteo no deja sin avisos.
 */
class AlertsWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val storage: WeatherStorage = ServiceLocator.weatherStorage(context),
    private val alertRepository: AlertRepository = ServiceLocator.alertRepository(context),
) : CoroutineWorker(context, params) {

    private val notifier = AlertNotifier(applicationContext)

    override suspend fun doWork(): Result {
        // Apagarlas cancela esta tarea, pero desde la pantalla: si la app se cierra
        // justo entonces, seguiría programada.
        if (!storage.loadAlertNotifications()) return Result.success()

        // Donde no hay fuente de avisos se «contesta» siempre, sin preguntar a
        // nadie: contar esas ciudades taparía que las demás no responden.
        val locations = storage.loadLocations().filter { it.hasAlertSource }

        storage.saveNotifiedAlerts(
            AlertNotifications.forgetOthers(
                storage.loadNotifiedAlerts(),
                locations.map { it.locationId }.toSet(),
            ),
        )

        if (locations.isEmpty()) return Result.success()

        // Por fuente: que conteste MeteoAlarm no tapa que AEMET esté caída, ni al
        // revés.
        val retry = locations.groupBy { it.isInSpain }.values.map { cities ->
            val answered = cities.count { check(it) }
            Log.d(TAG, "Avisos: han contestado $answered/${cities.size} ciudades")
            BackgroundSchedule.shouldRetry(answered, runAttemptCount)
        }.any { it }

        return if (retry) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    /** Mira una ciudad y anuncia lo nuevo; `false` si su fuente no ha contestado. */
    private suspend fun check(location: SavedLocation): Boolean {
        val fetched = try {
            alertRepository.getAlerts(location)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Error en los avisos de ${location.locationId}: ${e.message}")
            AlertsResult.Unavailable
        }
        // Sin respuesta no se toca nada: ni la caché ni lo ya anunciado.
        val alerts = (fetched as? AlertsResult.Fetched)?.alerts ?: return false

        storage.saveAlerts(location.locationId, alerts)

        // Solo se anota si el aparato puede notificar de verdad: dar por
        // anunciado lo que el sistema ha tirado lo silenciaría para siempre.
        if (!notifier.canNotify()) return true

        // La hora se mide en la zona del sitio, no en la del teléfono: comparar
        // con el reloj de aquí caducaría los avisos antes de tiempo en cuanto la
        // ciudad esté lejos.
        val nowThere = LocalDateTime.now(zoneOf(location.timeZone))
        val notified = storage.loadNotifiedAlerts()

        AlertNotifications.pending(location.locationId, alerts, notified, nowThere)
            .forEach { alert ->
                notifier.notify(
                    cityName = location.nombre,
                    alert = alert,
                    key = AlertNotifications.keyOf(location.locationId, alert),
                )
            }

        // Ciudad a ciudad: si el sistema corta la tarea a medias, lo ya
        // anunciado no vuelve a sonar.
        storage.saveNotifiedAlerts(
            AlertNotifications.remember(notified, location.locationId, alerts, nowThere),
        )
        return true
    }

    private companion object {
        const val TAG = "BgAlerts"
    }
}
