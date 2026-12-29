package com.nubo.nubo.ui.weather

import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.data.local.WeatherStorage
import com.nubo.nubo.domain.landscape.LandscapeChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.robolectric.Shadows.shadowOf

/**
 * Cierra la app y deja terminar lo que estuviera guardando.
 *
 * DataStore aplica cada escritura del ViewModel en el hilo principal, y Robolectric
 * lo vacía entre tests: una a medias no acabaría nunca y dejaría atascado el almacén,
 * que es el mismo para todos. Como cada fichero se escribe en orden, basta con esperar
 * a una última en cada uno.
 */
internal fun WeatherViewModel.closeAndDrain(storage: WeatherStorage) {
    viewModelScope.cancel()
    val last = CoroutineScope(Dispatchers.IO).async {
        storage.removeWeather("ninguna")
        storage.saveLandscape("ninguna", LandscapeChoice())
    }
    val deadline = System.nanoTime() + 10_000_000_000
    while (!last.isCompleted) {
        shadowOf(Looper.getMainLooper()).idle()
        check(System.nanoTime() < deadline) { "El almacén se ha quedado atascado" }
        Thread.yield()
    }
}
