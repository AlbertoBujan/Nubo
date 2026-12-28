package com.nubo.nubo.ui.scene

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.nubo.nubo.ui.components.FLASH_CYCLE_SECONDS
import com.nubo.nubo.ui.components.flashAlphaAt
import com.nubo.nubo.ui.components.flashTimes
import kotlinx.coroutines.delay
import kotlin.math.min

/** Los dos relojes de la escena. Se leen solo al dibujar, nunca al componer. */
class SceneClock internal constructor() {
    internal val slow = mutableFloatStateOf(0f)
    internal val fast = mutableFloatStateOf(0f)
}

/**
 * Pone en marcha los relojes.
 *
 * El paisaje va a pocos fotogramas a propósito: ahorra batería y da aire de
 * animación dibujada. Lo que cae sí necesita ir fluido, y por eso el reloj rápido
 * solo corre cuando [falling] dice que hay algo cayendo o que sopla fuerte.
 */
@Composable
fun rememberSceneClock(falling: Boolean): SceneClock {
    val clock = remember { SceneClock() }
    LaunchedEffect(falling) {
        var previous = 0L
        var started = 0L
        // Se retoma donde iba para que empezar a llover no mueva el paisaje de sitio.
        var elapsed = clock.slow.floatValue
        while (true) {
            // Al escampar sigue un poco: la lluvia vieja aún se está fundiendo y
            // si no sus gotas se quedarían clavadas en el aire.
            val fluid = falling || previous - started < LINGER_NANOS
            // Sin nada cayendo se duerme entre fotogramas en vez de despertar en todos.
            if (!fluid) delay(SLOW_PAUSE_MILLIS)

            val frame = withFrameNanos { it }
            if (started == 0L) started = frame
            val delta = if (previous == 0L) 0f else (frame - previous) / 1_000_000_000f
            previous = frame
            elapsed = (elapsed + delta) % SCENE_CYCLE_SECONDS
            if (fluid) clock.fast.floatValue = elapsed
            val since = elapsed - clock.slow.floatValue
            if (!fluid || since < 0f || since >= 1f / SCENE_FPS) clock.slow.floatValue = elapsed
        }
    }
    return clock
}

/**
 * Fondo ilustrado de una ciudad.
 *
 * Al cambiar la hora o el tiempo funde el dibujo viejo con el nuevo, en vez de
 * saltar de uno a otro.
 */
@Composable
fun LandscapeScene(
    spec: SceneSpec,
    sky: SkyPosition,
    clock: SceneClock,
    slant: Float,
    /** Peso de la escena; se lee al dibujar, porque cambia en cada fotograma del gesto. */
    alpha: () -> Float,
    /** Desplazamiento vertical de la página, en píxeles. */
    scroll: () -> Int,
    modifier: Modifier = Modifier,
) {
    // La escena asentada se queda opaca y la nueva aparece encima. Un Crossfade
    // baja una mientras sube la otra, y a mitad se transparenta el negro de detrás.
    var settled by remember { mutableStateOf(spec) }
    val arrival = remember(spec) { Animatable(0f) }
    LaunchedEffect(spec) {
        if (spec != settled) {
            arrival.animateTo(1f, tween(SCENE_CHANGE_MILLIS))
            settled = spec
        }
    }

    Box(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }) {
        listOf(settled, spec).distinct().forEach { shown ->
            key(shown) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        this.alpha = if (shown == settled) 1f else arrival.value
                    },
                ) {
                    SceneLayers(shown, sky, clock.slow, clock.fast, slant, scroll)
                }
            }
        }
    }
}

@Composable
private fun SceneLayers(
    spec: SceneSpec,
    sky: SkyPosition,
    slow: FloatState,
    fast: FloatState,
    slant: Float,
    scroll: () -> Int,
) {
    val light = remember(spec) { SceneLight(spec) }
    val flashes = remember { flashTimes() }
    val topInset = WindowInsets.systemBars.getTop(LocalDensity.current).toFloat()
    val text = HeaderText.of(LocalDensity.current)

    // Cada parte en su capa: el terreno y las casas son lo caro y no se repintan
    // con el reloj, ni al desplazar la página.
    val full = Modifier.fillMaxSize()
    Box(full) {
        Canvas(full) { ScenePen(this, light, size.width, size.height, topInset, text, slant, sky).drawSkyGradient() }

        // El paisaje sube con la página hasta esconderse tras la barra: si se
        // quedara quieto, las tarjetas pasarían por encima del sol y las casas.
        Box(
            full.graphicsLayer {
                val gone = topInset + (text.horizonDp + 40f) * density
                translationY = -min(scroll().toFloat(), gone)
            },
        ) {
            Canvas(full.graphicsLayer()) {
                ScenePen(this, light, size.width, size.height, topInset, text, slant, sky).drawSky(slow.floatValue)
            }
            Canvas(full.graphicsLayer()) {
                with(ScenePen(this, light, size.width, size.height, topInset, text, slant, sky)) {
                    drawTerrain()
                    drawBuildings()
                }
            }
            Canvas(full.graphicsLayer()) {
                with(ScenePen(this, light, size.width, size.height, topInset, text, slant, sky)) {
                    drawForeground(slow.floatValue)
                    drawParasols()
                    drawHeatShimmer(slow.floatValue)
                    drawFrostSparkles(slow.floatValue)
                    if (spec.weather.isFog) drawFog(slow.floatValue)
                    drawRipples(slow.floatValue)
                }
            }
        }

        // El viento cruza rápido: va en la capa fluida, aunque no llueva.
        if (spec.windy) {
            Canvas(full.graphicsLayer { translationY = -min(scroll().toFloat(), size.height) }) {
                ScenePen(this, light, size.width, size.height, topInset, text, slant, sky).drawWind(fast.floatValue)
            }
        }

        if (spec.life.fireworks) {
            Canvas(full.graphicsLayer { translationY = -min(scroll().toFloat(), size.height) }) {
                ScenePen(this, light, size.width, size.height, topInset, text, slant, sky).drawFireworks(fast.floatValue)
            }
        }

        if (spec.weather.fall != null) {
            Canvas(full.graphicsLayer()) {
                val now = fast.floatValue
                with(ScenePen(this, light, size.width, size.height, topInset, text, slant, sky)) {
                    if (spec.weather.isStorm) {
                        val moment = now % FLASH_CYCLE_SECONDS
                        val strike = flashes.indexOfLast { it <= moment }
                        drawLightning(flashAlphaAt(moment, flashes), strike)
                    }
                    drawPrecipitation(now)
                }
            }
        }
    }
}

/** La misma escena, quieta y en pequeño, para elegirla. */
@Composable
fun LandscapeThumbnail(spec: SceneSpec, modifier: Modifier = Modifier) {
    val light = remember(spec) { SceneLight(spec) }
    Canvas(modifier) {
        val sceneWidth = THUMBNAIL_WIDTH_DP * density
        val zoom = size.width / sceneWidth
        clipRect {
            scale(zoom, zoom, Offset.Zero) {
                // Negativo: la parte alta de la cabecera es solo cielo.
                val pen = ScenePen(this, light, sceneWidth, size.height / zoom, -THUMBNAIL_CROP_DP * density)
                with(pen) {
                    drawSkyGradient()
                    drawSky(THUMBNAIL_MOMENT)
                    drawTerrain()
                    drawBuildings()
                    drawForeground(THUMBNAIL_MOMENT)
                    drawParasols()
                    if (spec.weather.isFog) drawFog(THUMBNAIL_MOMENT)
                }
            }
        }
    }
}

private const val SCENE_FPS = 15f
/** Lo que tarda un dibujo en fundirse con el siguiente. */
internal const val SCENE_CHANGE_MILLIS = 1500
private const val LINGER_NANOS = 1_700_000_000L

/** Con el fotograma que viene detrás suma los 66 ms de [SCENE_FPS]. */
private const val SLOW_PAUSE_MILLIS = 55L
private const val THUMBNAIL_WIDTH_DP = 411f
private const val THUMBNAIL_CROP_DP = 84f

/** Instante sin pájaros a medio cruzar. */
private const val THUMBNAIL_MOMENT = 2f
