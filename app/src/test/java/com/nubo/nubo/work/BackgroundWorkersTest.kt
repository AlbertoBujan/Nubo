package com.nubo.nubo.work

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.data.repository.WeatherRepositoryException
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.ui.weather.BackgroundInterval
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Qué hacen las dos tareas de fondo cuando falla una fuente y no la otra. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundWorkersTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val storage = WeatherStorage(app)
    private val manager = app.getSystemService(NotificationManager::class.java)

    private val coruna = city("om:fondo-1", "A Coruña")
    private val curtis = city("om:fondo-2", "Curtis")

    private val now = LocalDateTime.now()
    private val opened = Instant.now()
    private val snow = alert("Aviso de nevadas")
    private val wind = alert("Aviso de vientos")

    /** Lo que contesta AEMET por ciudad; sin entrada, no contesta. */
    private val aemet = mutableMapOf<String, List<WeatherAlert>>()

    /** Ciudades cuya previsión llega; el resto falla. */
    private val openMeteo = mutableSetOf<String>()

    @Before
    fun prepara() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        storage.saveNotifiedAlerts(emptySet())
        storage.saveAlertNotifications(true)
        storage.saveBackgroundInterval(BackgroundInterval.EVERY_24H.name)
        listOf(coruna, curtis).forEach { storage.removeWeather(it.locationId) }
        storage.saveLocations(listOf(coruna, curtis))
    }

    // ── Avisos ──────────────────────────────────────────────────────────────

    @Test
    fun `un aviso nuevo se anuncia una sola vez, aunque Open-Meteo este caido`() {
        aemet[coruna.locationId] = listOf(snow)
        aemet[curtis.locationId] = emptyList()

        assertEquals(Result.success(), runAlerts())
        assertEquals(1, takeNotifications())

        runAlerts()
        assertEquals(0, takeNotifications())
    }

    @Test
    fun `un fallo puntual de una ciudad no repite su aviso`() {
        aemet[coruna.locationId] = listOf(snow)
        aemet[curtis.locationId] = listOf(wind)
        runAlerts()
        assertEquals(2, takeNotifications())

        aemet.remove(coruna.locationId)
        runAlerts()
        aemet[coruna.locationId] = listOf(snow)
        runAlerts()

        assertEquals(0, takeNotifications())
    }

    @Test
    fun `sin permiso no se da nada por anunciado`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        aemet[coruna.locationId] = listOf(snow)
        runAlerts()
        assertEquals(0, takeNotifications())

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runAlerts()
        assertEquals(1, takeNotifications())
    }

    @Test
    fun `con las notificaciones bloqueadas en el sistema no se da nada por anunciado`() {
        shadowOf(manager).setNotificationsEnabled(false)
        aemet[coruna.locationId] = listOf(snow)
        runAlerts()
        assertEquals(emptySet<String>(), runBlocking { storage.loadNotifiedAlerts() })

        shadowOf(manager).setNotificationsEnabled(true)
        manager.cancelAll()
        runAlerts()
        assertEquals(1, takeNotifications())
    }

    @Test
    fun `con el canal silenciado no se da nada por anunciado`() {
        aemet[coruna.locationId] = listOf(snow)
        aemet[curtis.locationId] = emptyList()
        runAlerts()
        assertEquals(1, takeNotifications())

        // El sistema no deja subir la importancia desde la app, pero el
        // simulador guarda el canal tal cual: vale para hacer de usuario.
        val channel = manager.notificationChannels.single()
        channel.importance = NotificationManager.IMPORTANCE_NONE
        aemet[curtis.locationId] = listOf(wind)
        val before = runBlocking { storage.loadNotifiedAlerts() }
        runAlerts()
        assertEquals(before, runBlocking { storage.loadNotifiedAlerts() })

        channel.importance = NotificationManager.IMPORTANCE_HIGH
        manager.cancelAll()
        runAlerts()
        assertEquals(1, takeNotifications())
    }

    @Test
    fun `si no contesta ninguna ciudad se reintenta unas veces y se deja`() {
        assertEquals(Result.retry(), runAlerts())
        assertEquals(Result.retry(), runAlerts(attempt = 2))
        assertEquals(Result.success(), runAlerts(attempt = 3))

        aemet[curtis.locationId] = emptyList()
        assertEquals(Result.success(), runAlerts())
    }

    @Test
    fun `una ciudad extranjera no tapa que AEMET no contesta`() = runBlocking {
        val tokyo = city("om:fondo-3", "Tokio").copy(countryCode = "JP")
        storage.saveLocations(listOf(coruna, tokyo))
        aemet[tokyo.locationId] = emptyList()
        assertEquals(Result.retry(), runAlerts())

        storage.saveLocations(listOf(tokyo))
        assertEquals(Result.success(), runAlerts())
    }

    @Test
    fun `una ciudad europea no se anuncia, ni tapa que AEMET no contesta`() = runBlocking {
        val paris = city("om:fondo-4", "París").copy(countryCode = "FR")
        storage.saveLocations(listOf(coruna, paris))
        aemet[paris.locationId] = listOf(wind)

        assertEquals(Result.retry(), runAlerts())
        assertEquals(0, takeNotifications())
    }

    @Test
    fun `con las notificaciones apagadas no se anuncia nada`() = runBlocking {
        storage.saveAlertNotifications(false)
        aemet[coruna.locationId] = listOf(snow)

        assertEquals(Result.success(), runAlerts())
        assertEquals(0, takeNotifications())
    }

    @Test
    fun `los avisos nuevos llegan a la cache sin tocar la prevision`() = runBlocking {
        val updatedAt = opened.minus(Duration.ofHours(5))
        storage.saveWeather(coruna.locationId, forecast(), listOf(wind), null, updatedAt)
        aemet[coruna.locationId] = listOf(snow)
        runAlerts()

        val cached = storage.loadWeather(coruna.locationId)!!
        assertEquals(listOf(snow.event), cached.alerts.map { it.event })
        assertEquals(updatedAt, cached.lastUpdated)
        assertTrue(cached.hourly.isNotEmpty())
    }

    // ── Previsión ───────────────────────────────────────────────────────────

    @Test
    fun `la prevision se guarda y conserva los avisos si AEMET no contesta`() = runBlocking {
        storage.saveWeather(coruna.locationId, forecast(), listOf(wind), null, opened.minus(Duration.ofDays(2)))
        openMeteo += coruna.locationId

        assertEquals(Result.success(), runWeather())

        val cached = storage.loadWeather(coruna.locationId)!!
        assertTrue(cached.lastUpdated >= opened)
        assertEquals(listOf(wind.event), cached.alerts.map { it.event })
        assertEquals(false, cached.alertsPending)
        assertEquals(true, cached.alertsFailed)
    }

    @Test
    fun `un fallo del aire no borra el que habia guardado`() = runBlocking {
        val air = JSONObject("""{"hourly":{"time":["2099-01-01T00:00"],"european_aqi":[20]}}""")
        storage.saveWeather(coruna.locationId, forecast(), null, null, opened.minus(Duration.ofDays(2)), air)
        openMeteo += coruna.locationId

        assertEquals(Result.success(), runWeather())

        val cached = storage.loadWeather(coruna.locationId)!!
        assertTrue(cached.lastUpdated >= opened)
        assertEquals(listOf(20), cached.airQuality.map { it.europeanAqi })
    }

    @Test
    fun `un fallo del ensemble no borra lo que habia guardado`() = runBlocking {
        val members = (0..9).joinToString { "\"temperature_2m_max_member0$it\":[$it]" }
        val spread = JSONObject("{\"daily\":{\"time\":[\"2099-01-01\"],$members}}")
        storage.saveWeather(
            coruna.locationId, forecast(), null, null, opened.minus(Duration.ofDays(2)), spreadJson = spread,
        )
        openMeteo += coruna.locationId

        assertEquals(Result.success(), runWeather())

        assertEquals(1, storage.loadWeather(coruna.locationId)!!.spread.size)
    }

    @Test
    fun `si no se actualiza ninguna ciudad se reintenta`() {
        assertEquals(Result.retry(), runWeather())
        assertEquals(Result.success(), runWeather(attempt = 3))
    }

    @Test
    fun `la prevision no anuncia avisos`() {
        openMeteo += coruna.locationId
        aemet[coruna.locationId] = listOf(snow)
        runWeather()

        assertEquals(0, takeNotifications())
    }

    // ── Programación ────────────────────────────────────────────────────────

    @Test
    fun `los avisos no esperan a una prevision mas lenta`() {
        assertEquals(6L, BackgroundSchedule.alertHours(BackgroundInterval.EVERY_6H))
        assertEquals(12L, BackgroundSchedule.alertHours(BackgroundInterval.EVERY_12H))
        assertEquals(12L, BackgroundSchedule.alertHours(BackgroundInterval.EVERY_24H))
        assertEquals(12L, BackgroundSchedule.alertHours(BackgroundInterval.OFF))
    }

    @Test
    fun `cada tarea se programa y se cancela por su cuenta`() {
        BackgroundSchedule.apply(app, BackgroundInterval.EVERY_24H, alertNotifications = true)
        assertEquals(24L, hoursOf(BackgroundSchedule.WEATHER_WORK))
        assertEquals(12L, hoursOf(BackgroundSchedule.ALERTS_WORK))

        BackgroundSchedule.apply(app, BackgroundInterval.OFF, alertNotifications = true)
        assertEquals(null, hoursOf(BackgroundSchedule.WEATHER_WORK))
        assertEquals(12L, hoursOf(BackgroundSchedule.ALERTS_WORK))

        BackgroundSchedule.apply(app, BackgroundInterval.EVERY_6H, alertNotifications = false)
        assertEquals(6L, hoursOf(BackgroundSchedule.WEATHER_WORK))
        assertEquals(null, hoursOf(BackgroundSchedule.ALERTS_WORK))
    }

    @Test
    fun `quien actualiza sin abrir la app recibe la tarea de avisos`() {
        runWeather()

        assertEquals(12L, hoursOf(BackgroundSchedule.ALERTS_WORK))
    }

    // ── Montaje ─────────────────────────────────────────────────────────────

    private val alerts = object : AlertRepository {
        override suspend fun getAlerts(location: SavedLocation) =
            aemet[location.locationId]?.let { AlertsResult.Fetched(it) } ?: AlertsResult.Unavailable
    }

    private val weather = object : WeatherRepository {
        override suspend fun getForecast(location: SavedLocation): WeatherForecastResult {
            if (location.locationId !in openMeteo) {
                throw WeatherRepositoryException(ErrorReason.NETWORK)
            }
            return WeatherForecastResult(emptyList(), emptyList(), forecast())
        }
    }

    private fun runAlerts(attempt: Int = 0) =
        run<AlertsWorker>(attempt) { context, params ->
            AlertsWorker(context, params, storage, alerts)
        }

    private fun runWeather(attempt: Int = 0) =
        run<BackgroundUpdateWorker>(attempt) { context, params ->
            BackgroundUpdateWorker(context, params, storage, weather, alerts)
        }

    private inline fun <reified W : CoroutineWorker> run(
        attempt: Int,
        crossinline create: (Context, WorkerParameters) -> W,
    ): Result {
        val worker = TestListenableWorkerBuilder<W>(app)
            .setRunAttemptCount(attempt)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = create(appContext, workerParameters)
            })
            .build()
        return runBlocking { worker.doWork() }
    }

    /** Cuántos avisos hay anunciados, sin contar los resúmenes de grupo, y los quita. */
    private fun takeNotifications(): Int =
        shadowOf(manager).allNotifications.count { it.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .also { manager.cancelAll() }

    private fun hoursOf(name: String): Long? =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()
            .firstOrNull { !it.state.isFinished }
            ?.periodicityInfo?.repeatIntervalMillis
            ?.let(TimeUnit.MILLISECONDS::toHours)

    private fun alert(event: String) = WeatherAlert(
        nivel = "naranja",
        event = event,
        headline = "",
        description = "",
        instruction = "",
        areaDescription = "",
        onset = now.minusHours(1).withNano(0),
        expires = now.plusDays(2).withNano(0),
        probability = "",
    )

    private fun city(id: String, name: String) = SavedLocation(
        locationId = id,
        nombre = name,
        lat = 43.3,
        lon = -8.4,
        timeZone = java.time.ZoneId.systemDefault().id,
        countryCode = "ES",
    )

    private fun forecast() = JSONObject(
        """
        {"hourly":{"time":["2099-01-01T00:00"],"temperature_2m":[11],"weather_code":[0]},
         "daily":{"time":["2099-01-01"],"weather_code":[0],"temperature_2m_max":[11],"temperature_2m_min":[9]}}
        """,
    )
}
