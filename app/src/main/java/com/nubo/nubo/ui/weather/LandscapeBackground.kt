package com.nubo.nubo.ui.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.nubo.nubo.ui.scene.LandscapeScene
import com.nubo.nubo.ui.scene.SceneSpec
import com.nubo.nubo.ui.scene.SkyPosition
import com.nubo.nubo.ui.scene.rememberSceneClock
import com.nubo.nubo.ui.scene.windSlant

/**
 * El fondo ilustrado: un paisaje por ciudad a la vista.
 *
 * Al deslizar, el de la segunda se funde encima del de la primera, que es opaco:
 * así no hay un instante a media luz entre las dos.
 */
@Composable
internal fun LandscapeBackground(
    state: WeatherUiState,
    /** Posición absoluta del pager. */
    position: () -> Float,
    /** Desplazamiento vertical de la página de una ciudad, en píxeles. */
    scrollOf: (String) -> Int,
) {
    // Algo se mueve deprisa en alguna de las ciudades que asoman.
    val falling by remember(state) {
        derivedStateOf {
            state.pageSpan(position()).pages.any { page ->
                state.sceneAt(page).needsFastClock
            }
        }
    }
    val visiblePages by remember(state) { derivedStateOf { state.pageSpan(position()).pages } }
    val clock = rememberSceneClock(falling)

    if (state.locations.isEmpty()) {
        LandscapeScene(SceneSpec(), SkyPosition(), clock, 0f, { 1f }, { 0 })
        return
    }

    visiblePages.forEach { page ->
        val city = state.cityAt(page)
        val id = city?.locationId.orEmpty()
        // La clave es la ciudad: al asentarse, la que era segunda pasa a primera y
        // sin ella se fundiría desde el cielo de la anterior.
        key(id) {
            LandscapeScene(
                spec = state.sceneAt(page),
                sky = city?.skyPosition ?: SkyPosition(),
                clock = clock,
                slant = windSlant(city?.windSpeed, city?.windDegrees),
                alpha = { sceneWeight(state.pageSpan(position()), page) },
                scroll = { scrollOf(id) },
            )
        }
    }
}

private fun WeatherUiState.sceneAt(page: Int): SceneSpec = cityAt(page)?.scene ?: SceneSpec()

/**
 * Opacidad del fondo de una página durante el arrastre.
 *
 * La de abajo no se apaga: es la de encima la que aparece siguiendo el dedo.
 */
internal fun sceneWeight(span: PageSpan, page: Int): Float =
    if (page == span.upper && span.lower != span.upper) span.blend else 1f
