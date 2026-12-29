package com.nubo.nubo.ui.weather

import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.data.remote.Coordinates
import com.nubo.nubo.data.remote.OpenMeteoException
import com.nubo.nubo.data.repository.AlertRepository
import com.nubo.nubo.data.repository.AlertsResult
import com.nubo.nubo.data.repository.LandscapeRepository
import com.nubo.nubo.data.repository.LocationRepository
import com.nubo.nubo.data.repository.WeatherForecastResult
import com.nubo.nubo.data.repository.WeatherRepository
import com.nubo.nubo.data.repository.WeatherRepositoryException
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.ErrorReason
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.model.SavedLocation
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.model.zoneOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * Cuándo se vuelve a pedir la previsión sin que nadie tire de la pantalla.
 *
 * Usa el almacenamiento real, porque el fallo estaba en lo que se hacía con lo
 * leído de él, y una red de mentira que cuenta las peticiones.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StaleRefreshTest {

    private val storage = WeatherStorage(RuntimeEnvironment.getApplication())
    private val network = FakeWeather()
    private var aemet = CompletableDeferred<AlertsResult>(AlertsResult.Fetched(emptyList()))
    private val alertRequests = mutableListOf<String>()
    private var clock: Instant = Instant.now()
    private var viewModel: WeatherViewModel? = null

    private val coruna = city("om:1", "A Coruña")
    private val tokyo = city("om:2", "Tokio")
    private val paris = city("om:3", "París").copy(countryCode = "FR")

    @After
    fun tearDown() {
        viewModel?.closeAndDrain(storage)
    }

    @Test
    fun `una cache vieja se ve al abrir y se cambia cuando llega la nueva`() {
        save(coruna to clock.minus(Duration.ofDays(2)))
        val vm = open()

        assertEquals(listOf(coruna.locationId), network.requests)
        val waiting = vm.city(coruna)
        assertTrue(waiting.hasData)
        assertEquals(OLD, waiting.hourly.first().temperature)

        network.answer()
        waitUntil { !vm.city(coruna).isLoading }
        assertEquals(NEW, vm.city(coruna).hourly.first().temperature)
        assertEquals(clock, vm.city(coruna).lastUpdated)
    }

    @Test
    fun `una cache reciente no pide nada al abrir ni al volver`() {
        save(coruna to clock.minus(Duration.ofMinutes(29)))
        val vm = open()
        vm.onAppVisible()
        idle()

        assertEquals(emptyList<String>(), network.requests)
    }

    @Test
    fun `volver a la app pasado el plazo refresca`() {
        save(coruna to clock)
        val vm = open()
        assertEquals(emptyList<String>(), network.requests)

        clock = clock.plus(Duration.ofMinutes(30))
        vm.onAppVisible()
        idle()
        assertEquals(listOf(coruna.locationId), network.requests)

        // Volver otra vez con la descarga en marcha no la duplica.
        vm.onAppVisible()
        idle()
        assertEquals(1, network.requests.size)
    }

    @Test
    fun `cambiar a una ciudad vieja refresca solo esa`() {
        save(coruna to clock, tokyo to clock)
        val vm = open()

        clock = clock.plus(Duration.ofHours(1))
        vm.onPageSettled(1)
        idle()

        assertEquals(listOf(tokyo.locationId), network.requests)
    }

    @Test
    fun `volver durante un refresco de todas no pide lo mismo dos veces`() {
        save(coruna to clock)
        val vm = open()

        clock = clock.plus(Duration.ofHours(1))
        vm.refreshAll()
        idle()
        vm.onAppVisible()
        idle()

        assertEquals(1, network.requests.size)
    }

    @Test
    fun `si la descarga falla se conserva lo viejo y se reintenta al volver`() {
        save(coruna to clock.minus(Duration.ofDays(2)))
        val vm = open()

        network.fail()
        waitUntil { !vm.city(coruna).isLoading }
        assertTrue(vm.city(coruna).hasData)
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)

        vm.onAppVisible()
        idle()
        assertEquals(2, network.requests.size)
    }

    @Test
    fun `una respuesta ilegible no cambia ni la pantalla ni la cache`() {
        val updatedAt = clock.minus(Duration.ofDays(2))
        save(coruna to updatedAt)
        val vm = open()

        network.fail(OpenMeteoException(ErrorReason.UNREADABLE))
        waitUntil { !vm.city(coruna).isLoading }

        assertEquals(ErrorReason.UNREADABLE, vm.city(coruna).error?.reason)
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)
        assertEquals(updatedAt, vm.city(coruna).lastUpdated)
        waitForDisk {
            storage.loadWeather(coruna.locationId)
                ?.let { it.lastUpdated == updatedAt && it.hourly.first().temperature == OLD } == true
        }
    }

    @Test
    fun `un fallo de AEMET no parece que no haya avisos`() {
        aemet = CompletableDeferred(AlertsResult.Unavailable)
        save(coruna to clock.minus(Duration.ofDays(2)))
        val vm = open()
        network.answer()
        waitUntil { !vm.city(coruna).isLoading }
        assertTrue(vm.city(coruna).alertsFailed)
        // Y se recuerda al volver a abrir.
        waitForDisk { storage.loadWeather(coruna.locationId)?.alertsFailed == true }

        aemet = CompletableDeferred(AlertsResult.Fetched(emptyList()))
        vm.refreshWeather(coruna.locationId)
        idle()
        network.answer()
        waitUntil { !vm.city(coruna).isLoading }
        assertFalse(vm.city(coruna).alertsFailed)
        waitForDisk { storage.loadWeather(coruna.locationId)?.alertsFailed == false }
    }

    @Test
    fun `sin prevision tampoco se sabe de los avisos, donde los hay`() {
        val lima = city("om:4", "Lima").copy(countryCode = "PE")
        save(coruna to clock.minus(Duration.ofDays(2)), lima to clock.minus(Duration.ofDays(2)))
        val vm = open()
        network.fail()
        network.fail()
        waitUntil { !vm.city(coruna).isLoading && !vm.city(lima).isLoading }

        assertTrue(vm.city(coruna).alertsFailed)
        assertFalse(vm.city(lima).alertsFailed)
    }

    @Test
    fun `si los avisos se acaban de comprobar, que falle la prevision no los pone en duda`() {
        save(paris to clock)
        val vm = open()
        waitUntil { alertRequests.size == 1 }

        clock = clock.plus(Duration.ofMinutes(1))
        vm.refreshWeather(paris.locationId)
        idle()
        network.fail()
        waitUntil { !vm.city(paris).isLoading }
        assertFalse(vm.city(paris).alertsFailed)
    }

    // ── Lo que escriben las tareas de fondo ─────────────────────────────────

    @Test
    fun `lo que baja la tarea de fondo llega a la pantalla abierta`() {
        save(coruna to clock)
        val vm = open()
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)

        val updatedAt = clock.plus(Duration.ofHours(6))
        onDisk {
            storage.saveWeather(coruna.locationId, forecastJson(NEW), null, null, updatedAt, alertsPending = true)
            storage.saveAlerts(coruna.locationId, listOf(storm))
        }
        waitUntil { vm.city(coruna).alerts == listOf(storm) }
        assertEquals(NEW, vm.city(coruna).hourly.first().temperature)
        assertEquals(updatedAt, vm.city(coruna).lastUpdated)

        // Y ya no hace falta volver a bajarla.
        clock = updatedAt
        vm.onAppVisible()
        idle()
        assertEquals(emptyList<String>(), network.requests)
    }

    @Test
    fun `el aviso que se notifica esta en la pantalla al tocar la notificacion`() {
        save(coruna to clock)
        val vm = open()

        // Lo mismo que hace AlertsWorker antes de notificar.
        onDisk { storage.saveAlerts(coruna.locationId, listOf(storm)) }
        waitUntil { vm.city(coruna).activeAlerts == listOf(storm) }
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)
    }

    @Test
    fun `una prevision mas vieja en disco no sustituye a la de pantalla`() {
        save(coruna to clock)
        val vm = open()

        onDisk {
            storage.saveWeather(coruna.locationId, forecastJson(NEW), listOf(storm), null, clock.minus(Duration.ofHours(1)))
        }
        waitUntil { vm.city(coruna).alerts == listOf(storm) }
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)
        assertEquals(clock, vm.city(coruna).lastUpdated)
    }

    @Test
    fun `lo escrito durante una descarga que falla se recoge al terminar`() {
        save(coruna to clock.minus(Duration.ofDays(2)))
        val vm = open()

        onDisk { storage.saveWeather(coruna.locationId, forecastJson(NEW), listOf(storm), null, clock) }
        repeat(20) { idle(); Thread.sleep(10) }
        assertEquals(OLD, vm.city(coruna).hourly.first().temperature)

        network.fail()
        waitUntil { vm.city(coruna).hourly.first().temperature == NEW }
        assertEquals(listOf(storm), vm.city(coruna).alerts)
        assertFalse(vm.city(coruna).alertsFailed)
    }

    @Test
    fun `si la tarea de fondo se corta antes de los avisos, la prevision llega y se pregunta por ellos`() {
        save(coruna to clock)
        val vm = open()
        onDisk { storage.saveAlerts(coruna.locationId, listOf(storm)) }
        waitUntil { vm.city(coruna).alerts == listOf(storm) }

        clock = clock.plus(Duration.ofHours(6))
        onDisk {
            storage.saveWeather(coruna.locationId, forecastJson(NEW), null, null, clock, alertsPending = true)
        }
        waitUntil { vm.city(coruna).hourly.first().temperature == NEW }
        assertEquals(listOf(storm), vm.city(coruna).alerts)

        vm.onAppVisible()
        idle()
        assertEquals(listOf(coruna.locationId), network.requests)
    }

    @Test
    fun `un fallo de AEMET en segundo plano no quita el aviso que se ve`() {
        save(coruna to clock)
        val vm = open()
        onDisk { storage.saveAlerts(coruna.locationId, listOf(storm)) }
        waitUntil { vm.city(coruna).alerts == listOf(storm) }

        // El disco va por detrás, como si no se hubiera podido guardar el aviso.
        onDisk {
            storage.saveWeather(
                coruna.locationId, forecastJson(NEW), emptyList(), null, clock.plus(Duration.ofHours(1)), alertsFailed = true,
            )
        }
        waitUntil { vm.city(coruna).alertsFailed }
        assertEquals(NEW, vm.city(coruna).hourly.first().temperature)
        assertEquals(listOf(storm), vm.city(coruna).alerts)
    }

    @Test
    fun `con el reloj atrasado tambien llega lo que baja la tarea de fondo`() {
        save(coruna to clock)
        val vm = open()

        clock = clock.minus(Duration.ofHours(1))
        val updatedAt = clock.minus(Duration.ofMinutes(1))
        onDisk { storage.saveWeather(coruna.locationId, forecastJson(NEW), emptyList(), null, updatedAt) }
        waitUntil { vm.city(coruna).lastUpdated == updatedAt }
        assertEquals(NEW, vm.city(coruna).hourly.first().temperature)
    }

    @Test
    fun `una ciudad borrada no vuelve por lo que escriba la tarea de fondo`() {
        save(coruna to clock, tokyo to clock)
        val vm = open()
        vm.removeLocation(0)
        waitForDisk { storage.loadWeather(coruna.locationId) == null }

        onDisk {
            storage.saveWeather(coruna.locationId, forecastJson(NEW), listOf(storm), null, clock)
            storage.saveAlerts(tokyo.locationId, listOf(storm))
        }
        waitUntil { vm.city(tokyo).alerts == listOf(storm) }
        repeat(20) { idle(); Thread.sleep(10) }
        assertEquals(setOf(tokyo.locationId), vm.uiState.value.cities.keys)
        assertEquals(null, runBlocking { storage.loadWeather(coruna.locationId) })
    }

    private val storm = WeatherAlert("rojo", "", "", "", "", "", null, null, "", AlertType.WIND)

    /** Escribe desde otro hilo, como las tareas de fondo. */
    private fun onDisk(write: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.IO).async { write() }
        waitUntil { job.isCompleted }
        runBlocking { job.await() }
    }

    @Test
    fun `una descarga fechada en el futuro cuenta como vieja`() {
        save(coruna to clock.plus(Duration.ofHours(3)))
        open()

        assertEquals(1, network.requests.size)
    }

    @Test
    fun `borrar una ciudad mientras se descarga y deshacer no la deja sin refresco`() {
        save(coruna to clock.minus(Duration.ofDays(2)), tokyo to clock)
        val vm = open()

        vm.removeLocation(0)
        waitUntil { vm.uiState.value.locations.size == 1 }
        network.answer()
        waitUntil { vm.uiState.value.cities[coruna.locationId]?.isLoading != true }

        vm.undoRemove()
        waitUntil { network.requests.size == 2 }
        network.answer()
        waitUntil { !vm.city(coruna).isLoading }
        assertEquals(NEW, vm.city(coruna).hourly.first().temperature)
    }

    @Test
    fun `deshacer un borrado devuelve la prevision al disco`() {
        save(coruna to clock, tokyo to clock)
        onDisk { storage.saveAlerts(coruna.locationId, listOf(storm)) }
        val vm = open()

        vm.removeLocation(0)
        waitForDisk { storage.loadWeather(coruna.locationId) == null }
        vm.undoRemove()
        waitForDisk { storage.loadWeather(coruna.locationId) != null }

        val restored = runBlocking { storage.loadWeather(coruna.locationId)!! }
        assertEquals(clock, restored.lastUpdated)
        assertEquals(OLD, restored.hourly.first().temperature)
        assertEquals(listOf(storm), restored.alerts)
        assertEquals(emptyList<String>(), network.requests)
    }

    @Test
    fun `deshacer conserva que no se han podido comprobar los avisos`() {
        save(coruna to clock, tokyo to clock)
        val vm = open()
        vm.refreshWeather(coruna.locationId)
        idle()
        network.fail()
        waitUntil { vm.city(coruna).alertsFailed }

        vm.removeLocation(0)
        waitForDisk { storage.loadWeather(coruna.locationId) == null }
        repeat(20) { idle(); Thread.sleep(10) }
        vm.undoRemove()
        waitForDisk { storage.loadWeather(coruna.locationId) != null }
        repeat(20) { idle(); Thread.sleep(10) }

        assertTrue(vm.city(coruna).alertsFailed)
    }

    @Test
    fun `deshacer enseña lo que bajo la tarea de fondo mientras se descargaba`() {
        save(coruna to clock.minus(Duration.ofDays(2)), tokyo to clock)
        val vm = open()
        onDisk { storage.saveWeather(coruna.locationId, forecastJson(NEW), listOf(storm), null, clock) }
        repeat(20) { idle(); Thread.sleep(10) }

        vm.removeLocation(0)
        waitForDisk { storage.loadWeather(coruna.locationId) == null }
        repeat(20) { idle(); Thread.sleep(10) }
        vm.undoRemove()
        waitUntil { network.requests.size == 2 }
        network.fail() // La primera, que se canceló al borrar.
        network.fail()

        waitUntil { vm.city(coruna).hourly.first().temperature == NEW }
        assertEquals(listOf(storm), vm.city(coruna).alerts)
    }

    @Test
    fun `deshacer sin esperar a que termine el borrado tambien la devuelve`() {
        save(coruna to clock, tokyo to clock)
        val vm = open()

        vm.removeLocation(0)
        vm.undoRemove()
        waitUntil { vm.uiState.value.locations.size == 2 }
        repeat(20) { idle(); Thread.sleep(10) }

        assertEquals(clock, runBlocking { storage.loadWeather(coruna.locationId) }?.lastUpdated)
        assertEquals(listOf(coruna, tokyo).map { it.locationId }, runBlocking { storage.loadLocations() }.map { it.locationId })
    }

    @Test
    fun `borrar una ciudad mientras se descarga no deja ni estado ni cache`() {
        save(coruna to clock.minus(Duration.ofDays(2)), tokyo to clock)
        val vm = open()

        vm.removeLocation(0)
        waitForDisk { storage.loadWeather(coruna.locationId) == null }
        network.answer()
        repeat(20) { idle(); Thread.sleep(10) }

        assertEquals(setOf(tokyo.locationId), vm.uiState.value.cities.keys)
        assertEquals(null, runBlocking { storage.loadWeather(coruna.locationId) })
    }

    @Test
    fun `elegir en el buscador una ciudad guardada y vieja la refresca`() {
        save(coruna to clock, tokyo to clock)
        val vm = open()

        clock = clock.plus(Duration.ofHours(1))
        vm.addLocation(tokyo)
        idle()

        assertEquals(listOf(tokyo.locationId), network.requests)
    }

    @Test
    fun `tirar para refrescar durante el refresco automatico no pide dos veces`() {
        save(coruna to clock.minus(Duration.ofDays(2)), tokyo to clock.minus(Duration.ofDays(2)))
        val vm = open()
        assertEquals(2, network.requests.size)

        vm.refreshAll()
        idle()
        assertEquals(2, network.requests.size)
        assertTrue(vm.uiState.value.isRefreshing)

        network.answer()
        network.answer()
        waitUntil { !vm.uiState.value.isRefreshing }
        assertEquals(NEW, vm.city(tokyo).hourly.first().temperature)
    }

    @Test
    fun `la prevision se guarda aunque AEMET no conteste`() {
        aemet = CompletableDeferred()
        save(coruna to clock.minus(Duration.ofDays(2)))
        val vm = open()

        network.answer()
        waitForDisk { storage.loadWeather(coruna.locationId)?.hourly?.first()?.temperature == NEW }
        assertTrue(vm.city(coruna).isLoading)
    }

    @Test
    fun `borrar una ciudad mientras se descarga no deja restos`() {
        save(coruna to clock.minus(Duration.ofDays(2)), tokyo to clock)
        val vm = open()

        vm.removeLocation(0)
        network.answer()
        waitForDisk { storage.loadLocations() == listOf(tokyo) }
        waitForDisk { storage.loadWeather(coruna.locationId) == null }
        idle()

        assertEquals(setOf(tokyo.locationId), vm.uiState.value.cities.keys)
    }

    @Test
    fun `cerrar la app mientras AEMET tarda hace que se vuelva a preguntar`() {
        aemet = CompletableDeferred()
        save(coruna to clock.minus(Duration.ofDays(2)))
        val first = open()
        network.answer()
        waitForDisk { storage.loadWeather(coruna.locationId)?.hourly?.first()?.temperature == NEW }
        first.viewModelScope.cancel()

        aemet = CompletableDeferred(AlertsResult.Unavailable)
        val second = open()
        assertEquals(2, network.requests.size)

        // Preguntado ya, aunque AEMET haya fallado, no se insiste cada vez.
        network.answer()
        waitUntil { !second.city(coruna).isLoading }
        second.onAppVisible()
        idle()
        assertEquals(2, network.requests.size)
    }

    @Test
    fun `los avisos de MeteoAlarm se ponen al dia sin volver a bajar la prevision`() {
        save(paris to clock)
        val vm = open()
        waitUntil { alertRequests.size == 1 }

        clock = clock.plus(Duration.ofMinutes(3))
        vm.refreshLiveAlerts()
        idle()
        assertEquals(1, alertRequests.size)

        val alert = WeatherAlert(
            "rojo", "", "", "", "", "", null, null, "", AlertType.WIND, LocalDateTime.now().withNano(0), "Météo-France",
        )
        aemet = CompletableDeferred(AlertsResult.Fetched(listOf(alert)))
        clock = clock.plus(Duration.ofMinutes(1))
        // Como la app, que insiste cada minuto: la primera puede seguir guardándose.
        waitUntil {
            vm.refreshLiveAlerts()
            vm.city(paris).alerts == listOf(alert)
        }
        assertEquals(2, alertRequests.size)
        waitForDisk { storage.loadWeather(paris.locationId)?.alerts == listOf(alert) }
        assertEquals(emptyList<String>(), network.requests)
    }

    @Test
    fun `si MeteoAlarm no contesta se insiste y se conserva lo que habia`() {
        aemet = CompletableDeferred(AlertsResult.Unavailable)
        save(paris to clock)
        val vm = open()
        waitUntil { alertRequests.size == 1 }

        vm.refreshLiveAlerts()
        idle()
        assertEquals(2, alertRequests.size)
        assertTrue(vm.city(paris).alertsFailed)
    }

    @Test
    fun `un aviso guardado que ya ha caducado no se ensena`() {
        val now = LocalDateTime.now(zoneOf(paris.timeZone))
        fun alert(expires: LocalDateTime) =
            WeatherAlert("rojo", "", "", "", "", "", null, expires, "", AlertType.WIND)
        val city = CityWeather(
            locationId = paris.locationId,
            name = paris.nombre,
            timeZone = paris.timeZone,
            alerts = listOf(alert(now.minusHours(1)), alert(now.plusHours(1))),
        )
        assertEquals(listOf(alert(now.plusHours(1))), city.activeAlerts)
    }

    @Test
    fun `los de AEMET siguen el ritmo de la prevision`() {
        save(coruna to clock)
        val vm = open()

        clock = clock.plus(Duration.ofMinutes(20))
        vm.refreshLiveAlerts()
        idle()
        assertEquals(emptyList<String>(), alertRequests)
    }

    // ── Montaje ─────────────────────────────────────────────────────────────

    // Sin bloquear el principal: el test anterior puede haber dejado en él una escritura a medias.
    private fun save(vararg cities: Pair<SavedLocation, Instant>) = onDisk {
        storage.saveLocations(cities.map { it.first })
        cities.forEach { (city, updatedAt) ->
            storage.saveWeather(city.locationId, forecastJson(OLD), emptyList(), null, updatedAt)
        }
    }

    /** Abre la app y espera a que el arranque termine. */
    private fun open(): WeatherViewModel {
        val vm = WeatherViewModel(
            weatherRepository = network,
            alertRepository = object : AlertRepository {
                override suspend fun getAlerts(location: SavedLocation): AlertsResult {
                    alertRequests += location.locationId
                    return aemet.await()
                }
            },
            locationRepository = NoLocations,
            landscapeRepository = object : LandscapeRepository {
                override suspend fun detect(location: SavedLocation): Landscape? = null
            },
            storage = storage,
            now = { clock },
        )
        viewModel = vm
        waitUntil { vm.uiState.value.isInitialized }
        idle()
        assertFalse(vm.uiState.value.locations.isEmpty())
        return vm
    }

    private fun WeatherViewModel.city(location: SavedLocation) =
        uiState.value.cities.getValue(location.locationId)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** DataStore responde desde otro hilo: hay que dejarle llegar al principal. */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (true) {
            idle()
            if (condition()) return
            check(System.nanoTime() < deadline) { "No ha llegado a tiempo" }
            Thread.yield()
        }
    }

    /**
     * Espera a que el disco cumpla algo, leyéndolo desde otro hilo: DataStore
     * termina las escrituras del ViewModel en el principal, y bloquearlo con la
     * lectura dejaría a los dos esperándose.
     */
    private fun waitForDisk(condition: suspend () -> Boolean) {
        val reader = CoroutineScope(Dispatchers.IO)
        waitUntil {
            val check = reader.async { condition() }
            waitUntil { check.isCompleted }
            runBlocking { check.await() }
        }
    }

    /** Apunta cada petición y la deja esperando hasta que el test la contesta. */
    private class FakeWeather : WeatherRepository {
        val requests = mutableListOf<String>()
        private val pending = mutableListOf<CompletableDeferred<WeatherForecastResult>>()

        override suspend fun getForecast(location: SavedLocation): WeatherForecastResult {
            requests += location.locationId
            return CompletableDeferred<WeatherForecastResult>().also { pending += it }.await()
        }

        fun answer() {
            val json = forecastJson(NEW)
            pending.removeAt(0).complete(
                WeatherForecastResult(
                    daily = DailyForecast.fromOpenMeteoJson(json),
                    hourly = HourlyForecast.fromOpenMeteoJson(json),
                    rawJson = json,
                ),
            )
        }

        fun fail(cause: Exception = WeatherRepositoryException(ErrorReason.NETWORK)) {
            pending.removeAt(0).completeExceptionally(cause)
        }
    }

    private object NoLocations : LocationRepository {
        override suspend fun searchByName(query: String) = emptyList<SavedLocation>()
        override suspend fun findNearest(lat: Double, lon: Double): SavedLocation? = null
        override suspend fun getCurrentPosition(): Coordinates = error("No se usa")
        override suspend fun zonaAvisoFor(location: SavedLocation): String? = null
        override suspend fun resolveLegacy(location: SavedLocation): SavedLocation? = null
    }

    private companion object {
        const val OLD = 11
        const val NEW = 33

        fun city(id: String, name: String) = SavedLocation(
            locationId = id,
            nombre = name,
            lat = 43.3,
            lon = -8.4,
            timeZone = "Europe/Madrid",
            countryCode = "ES",
        )

        /** Un día lejano, para que ninguna hora se descarte por haber pasado. */
        fun forecastJson(temperature: Int): JSONObject {
            val hours = (0..23).map { "\"2099-01-01T%02d:00\"".format(it) }
            fun hourly(value: Any) = hours.joinToString(",", "[", "]") { "$value" }
            return JSONObject(
                """
                {
                  "timezone": "Europe/Madrid",
                  "hourly": {
                    "time": ${hours.joinToString(",", "[", "]")},
                    "temperature_2m": ${hourly(temperature)},
                    "weather_code": ${hourly(0)}
                  },
                  "daily": {
                    "time": ["2099-01-01"],
                    "weather_code": [0],
                    "temperature_2m_max": [$temperature],
                    "temperature_2m_min": [$temperature]
                  }
                }
                """,
            )
        }
    }
}
