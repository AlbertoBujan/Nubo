package com.nubo.nubo.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nubo.nubo.ui.weather.BackgroundInterval
import java.util.concurrent.TimeUnit

/**
 * Cuándo corren las dos tareas de fondo.
 *
 * Van por separado porque ni dependen de lo mismo ni corren igual de deprisa: la
 * previsión sale de Open-Meteo y la frecuencia la elige el usuario; los avisos
 * salen de AEMET y no pueden esperar un día entero.
 */
object BackgroundSchedule {

    // El nombre es el de siempre: quien actualice ya la tiene programada con él.
    internal const val WEATHER_WORK = "nubo-bg-weather"
    internal const val ALERTS_WORK = "nubo-bg-alerts"

    /** Lo máximo que se tarda en mirar si hay avisos nuevos. */
    private const val MAX_ALERT_HOURS = 12L

    /** Reintentos de una tanda en la que no ha contestado nadie. */
    private const val MAX_RETRIES = 3
    private const val RETRY_MINUTES = 5L

    /**
     * Cada cuántas horas se miran los avisos si están encendidos.
     *
     * Siguen a la previsión cuando es más frecuente; si es más lenta o está
     * apagada, no la esperan. La pantalla de ajustes lo dice en ese caso.
     */
    fun alertHours(interval: BackgroundInterval): Long =
        minOf(interval.hours ?: MAX_ALERT_HOURS, MAX_ALERT_HOURS)

    /** Programa o cancela cada tarea según las preferencias. */
    fun apply(context: Context, interval: BackgroundInterval, alertNotifications: Boolean) {
        val workManager = WorkManager.getInstance(context)

        val hours = interval.hours
        if (hours == null) {
            workManager.cancelUniqueWork(WEATHER_WORK)
        } else {
            workManager.enqueue(WEATHER_WORK, request<BackgroundUpdateWorker>(hours))
        }

        if (alertNotifications) {
            scheduleAlerts(context, interval)
        } else {
            workManager.cancelUniqueWork(ALERTS_WORK)
        }
    }

    fun scheduleAlerts(context: Context, interval: BackgroundInterval) =
        WorkManager.getInstance(context)
            .enqueue(ALERTS_WORK, request<AlertsWorker>(alertHours(interval)))

    private fun WorkManager.enqueue(name: String, request: PeriodicWorkRequest) {
        // UPDATE conserva la cuenta atrás en curso si el intervalo no cambió, en
        // vez de reiniciarla en cada arranque de la app.
        enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private inline fun <reified W : CoroutineWorker> request(hours: Long): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<W>(hours, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_MINUTES, TimeUnit.MINUTES)
            .build()

    /**
     * Cómo acaba una tanda en la que han contestado [answered] ciudades.
     *
     * Con que conteste una se da por buena: repetirla entera por una ciudad caída
     * gastaría batería sin arreglar nada. Si no ha contestado ninguna se reintenta
     * al poco, unas pocas veces, y luego se espera al siguiente turno.
     */
    internal fun shouldRetry(answered: Int, attempt: Int): Boolean =
        answered == 0 && attempt < MAX_RETRIES
}
