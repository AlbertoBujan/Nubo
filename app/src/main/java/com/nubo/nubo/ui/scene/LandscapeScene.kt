package com.nubo.nubo.ui.scene

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.math.min
import kotlinx.coroutines.delay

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
 * Fondo de una ciudad.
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
    // El dibujo que se va conserva su cielo: con el nuevo, el sol saltaría de lado sin fundirse.
    var settledSky by remember { mutableStateOf(sky) }
    SideEffect { if (spec == settled) settledSky = sky }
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
                    SceneLayers(shown, if (shown == spec) sky else settledSky, clock.slow, clock.fast, slant, scroll)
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
    // El agua se mueve por detrás de las orillas y los edificios: el mar va en su capa.
    val coast = spec.landscape.terrain == Terrain.COAST
    val topInset = WindowInsets.systemBars.getTop(LocalDensity.current).toFloat()
    val text = HeaderText.of(LocalDensity.current)

    val stillHeight = with(LocalDensity.current) { topInset.toDp() } + (text.horizonDp + STILL_BELOW_DP).dp

    val pen: DrawScope.() -> ScenePen = {
        ScenePen(this, light, size.width, size.height, topInset, text, slant, sky)
    }

    Box(Modifier.fillMaxSize()) {
        SceneLayer(pen) { drawSkyGradient() }

        // El paisaje sube con la página hasta esconderse tras la barra: si se
        // quedara quieto, las tarjetas pasarían por encima del sol y las casas.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val gone = topInset + (text.horizonDp + 40f) * density
                translationY = -min(scroll().toFloat(), gone)
            },
        ) {
            SceneLayer(pen) { drawSky(slow.floatValue) }
            // Si algo se mueve deprisa va por planos, entre las partes del paisaje.
            if (spec.needsFastClock) {
                SceneLayer(pen) {
                    val now = fast.floatValue
                    if (spec.weather.isStorm) {
                        val moment = now % FLASH_CYCLE_SECONDS
                        drawLightning(flashAlphaAt(moment, flashes), flashes.indexOfLast { it <= moment })
                    }
                    if (spec.life.fireworks) drawFireworks(now)
                    drawFalling(now, FallLayer.HORIZON)
                }
            }
            if (coast) {
                StillLayer(pen, stillHeight) { drawBackdrop() }
                SceneLayer(pen) { drawWater(slow.floatValue) }
            }
            if (spec.needsFastClock) {
                StillLayer(pen, stillHeight) { if (coast) drawHeadlands() else drawBackdrop() }
                SceneLayer(pen) { drawFalling(fast.floatValue, FallLayer.FAR) }
            }
            StillLayer(pen, stillHeight) {
                if (!spec.needsFastClock) if (coast) drawHeadlands() else drawBackdrop()
                drawRearBuildings()
            }
            // Los de atrás y el prado tapan lo que cae a lo lejos: si no, salpicaría en sus fachadas.
            SceneLayer(pen) { drawMeadows() }
            if (spec.needsFastClock) {
                SceneLayer(pen) {
                    drawWind(fast.floatValue, front = false)
                    drawFalling(fast.floatValue, FallLayer.MIDDLE)
                }
            }
            StillLayer(pen, stillHeight) { drawBuildings() }
            SceneLayer(pen) {
                drawForeground(slow.floatValue)
                drawParasols()
                drawHeatShimmer(slow.floatValue)
                drawFrostSparkles(slow.floatValue)
                if (spec.weather.isFog) drawFog(slow.floatValue)
            }
            if (spec.needsFastClock) {
                SceneLayer(pen) {
                    drawFalling(fast.floatValue, FallLayer.NEAR)
                    drawWind(fast.floatValue, front = true)
                }
            }
        }
    }
}

/**
 * Una parte del paisaje en su propia capa.
 *
 * El terreno y las casas son lo caro: así no se repintan con el reloj, ni al
 * desplazar la página.
 */
@Composable
private fun SceneLayer(pen: DrawScope.() -> ScenePen, draw: ScenePen.() -> Unit) {
    Canvas(Modifier.fillMaxSize().graphicsLayer()) { pen().draw() }
}

/**
 * Una parte que está quieta, guardada como imagen.
 *
 * Una capa normal no se repinta, pero vuelve a trazar sus cientos de formas en cada fotograma.
 * La imagen se recorta a [height]: aquí no vale el prado, que sigue por debajo de la pantalla
 * para cuando la página sube.
 */
@Composable
private fun StillLayer(pen: DrawScope.() -> ScenePen, height: Dp, draw: ScenePen.() -> Unit) {
    Canvas(
        // Sin el tope de la ventana: en pantalla partida cortaría los edificios al subir la página.
        Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(height)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) { pen().draw() }
}

/** Lo que las casas y sus matas bajan del horizonte, con margen. */
private const val STILL_BELOW_DP = 50f
private const val SCENE_FPS = 15f
/** Lo que tarda un dibujo en fundirse con el siguiente. */
internal const val SCENE_CHANGE_MILLIS = 1500
private const val LINGER_NANOS = 1_700_000_000L

/** Con el fotograma que viene detrás suma los 66 ms de [SCENE_FPS]. */
private const val SLOW_PAUSE_MILLIS = 55L

