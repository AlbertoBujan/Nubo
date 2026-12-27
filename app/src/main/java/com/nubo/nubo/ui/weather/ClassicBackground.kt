package com.nubo.nubo.ui.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import com.nubo.nubo.domain.weather.SkyCondition
import com.nubo.nubo.domain.weather.SunPhase
import com.nubo.nubo.ui.components.SkyLayer
import com.nubo.nubo.ui.components.SkyLayerOverlay
import com.nubo.nubo.ui.components.WeatherEffect
import com.nubo.nubo.ui.components.WeatherEffectsOverlay
import com.nubo.nubo.ui.theme.SkyGradient
import com.nubo.nubo.ui.theme.SkyGradients
import kotlin.math.roundToInt

/**
 * El fondo clásico: degradado del cielo con nubes difusas, estrellas y lluvia.
 *
 * Es la alternativa a `LandscapeScene`, a elegir en los ajustes.
 */
@Composable
internal fun ClassicBackground(
    state: WeatherUiState,
    /**
     * Posición absoluta del pager. Lambda **estable**: lo que se deriva de ella
     * se recuerda por [state] y no se rehace en cada recomposición.
     */
    position: () -> Float,
) {
    val gradient by remember(state) {
        derivedStateOf { interpolatedGradient(state, position()) }
    }

    // La ciudad cuyo cielo se pinta de fondo: la más cercana a asentarse.
    val backgroundCity by remember(state) {
        derivedStateOf {
            state.cityAt(position().roundToInt().coerceIn(0, maxOf(0, state.locations.lastIndex)))
        }
    }

    val effect by remember(state) {
        derivedStateOf { WeatherEffect.fromSkyCode(backgroundCity?.skyCode) }
    }

    val effectAlpha by remember(state) {
        derivedStateOf {
            val span = state.pageSpan(position())
            sceneAlpha(
                span,
                WeatherEffect.fromSkyCode(state.cityAt(span.lower)?.skyCode) ==
                    WeatherEffect.fromSkyCode(state.cityAt(span.upper)?.skyCode),
            )
        }
    }

    val skyLayer by remember(state) {
        derivedStateOf { SkyLayer.fromSkyCode(backgroundCity?.skyCode) }
    }

    val skyLayerAlpha by remember(state) {
        derivedStateOf {
            val span = state.pageSpan(position())
            sceneAlpha(
                span,
                SkyLayer.fromSkyCode(state.cityAt(span.lower)?.skyCode) ==
                    SkyLayer.fromSkyCode(state.cityAt(span.upper)?.skyCode),
            )
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(gradient.colors))) {
        // Primero el cielo —nubes, estrellas, niebla— y encima lo que cae.
        SkyLayerOverlay(
            layer = skyLayer,
            windSpeed = backgroundCity?.windSpeed,
            windDegrees = backgroundCity?.windDegrees,
            alpha = skyLayerAlpha,
            modifier = Modifier.fillMaxSize(),
        )

        WeatherEffectsOverlay(effect, effectAlpha, Modifier.fillMaxSize())
    }
}

/**
 * Gradiente del cielo, mezclando el de las dos páginas entre las que se está.
 *
 * La fase solar sale de **cada ciudad**, no del estado global. Con una fase
 * única, deslizar de A Coruña a Toronto pintaba Toronto con el azul de
 * mediodía porque la fase seguía siendo la de A Coruña hasta que el pager se
 * asentaba.
 */
private fun interpolatedGradient(state: WeatherUiState, position: Float): SkyGradient {
    fun gradientFor(index: Int): SkyGradient {
        val city = state.cityAt(index)
        return SkyGradients.forPhase(
            city?.sunPhase ?: SunPhase.DAY,
            city?.skyCondition ?: SkyCondition.CLEAR,
        )
    }

    if (state.locations.isEmpty()) {
        return SkyGradients.forPhase(SunPhase.DAY, SkyCondition.CLEAR)
    }

    val span = state.pageSpan(position)
    if (span.lower == span.upper) return gradientFor(span.lower)

    return SkyGradients.lerp(gradientFor(span.lower), gradientFor(span.upper), span.blend)
}

/**
 * Opacidad de una animación durante el arrastre entre dos páginas.
 *
 * Las animaciones no se pueden mezclar como el gradiente —no existe media
 * lluvia ni media estrella—, así que en vez de interpolarlas se **apagan y se
 * vuelven a encender siguiendo el dedo**: baja a cero justo en la mitad del
 * gesto, que es donde el efecto cambia, y sube otra vez al acercarse a la
 * página nueva. El cambio ocurre invisible.
 *
 * Antes el efecto saltaba de golpe al cruzar esa mitad, sin relación con lo
 * que hacía el dedo, y era el "cambian espontáneamente" que se veía.
 *
 * Si las dos páginas comparten animación no se apaga nada: desvanecer la
 * lluvia para volver a traer la misma lluvia sería peor que no hacer nada.
 */
internal fun sceneAlpha(span: PageSpan, sameOnBothSides: Boolean): Float {
    if (sameOnBothSides || span.lower == span.upper) return 1f
    return kotlin.math.abs(1f - 2f * span.blend)
}
