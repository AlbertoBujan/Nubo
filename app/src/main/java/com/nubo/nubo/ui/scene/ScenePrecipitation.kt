package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Lo que cae forma parte del paisaje: sale de las nubes y acaba en el suelo, nunca
// por delante de la pantalla.

/**
 * La lluvia, que salpica donde cae.
 *
 * Las gotas se reparten a partes iguales entre los planos de [FallLayer].
 */
internal enum class Rain(
    /** Las de todos los planos, en [FALL_WIDTH_DP] de ancho. */
    val drops: Int,
    /** Dp por segundo de las gotas cercanas. */
    val speed: Float,
    /** Largo de la gota en dp. */
    val length: Float,
) {
    DRIZZLE(42, 200f, 4.5f),
    LIGHT(64, 260f, 6f),
    NORMAL(106, 330f, 8f),
    HEAVY(180, 430f, 11f),
}

/**
 * Planos de lo que cae, de lejos a cerca. Cada uno se dibuja entre dos partes del paisaje,
 * que lo tapan o quedan detrás.
 *
 * No hay ninguno más cerca: caería sobre «Próximas horas» y las tarjetas.
 */
internal enum class FallLayer(
    val seed: Int,
    /** Respecto a la de las gotas cercanas. */
    val speed: Float,
    val alpha: Float,
    /** Grosor de lo que cae, y cuánto varía de uno a otro. */
    val thickness: Float,
    val spread: Float,
    /** Segundos y tamaño de la salpicadura; ha de verse pequeña al lado de una casa. */
    val splash: Float,
    val splashSize: Float,
    /** Sale de las nubes oscuras de delante, y no de las claras de atrás. */
    val fromFront: Boolean = false,
) {
    /** Detrás del mar, las colinas y los picos: un velo del que no se ve caer nada. */
    HORIZON(61, 0.6f, 0.26f, 0.32f, 0.1f, splash = 0f, splashSize = 0f),

    /** En el mar y las laderas. */
    FAR(97, 0.8f, 0.4f, 0.5f, 0.15f, splash = 0.24f, splashSize = 0.4f),

    /** Al borde del prado, justo detrás de las casas. */
    MIDDLE(53, 0.9f, 0.56f, 0.68f, 0.15f, splash = 0.28f, splashSize = 0.6f, fromFront = true),

    /** En el prado, por delante de las casas. */
    NEAR(41, 1f, 0.72f, 0.85f, 0.25f, splash = 0.34f, splashSize = 0.85f, fromFront = true),
}

internal val SceneWeather.rain: Rain?
    get() = when (this) {
        SceneWeather.DRIZZLE, SceneWeather.FREEZING_DRIZZLE -> Rain.DRIZZLE
        SceneWeather.LIGHT_RAIN, SceneWeather.LIGHT_SHOWERS -> Rain.LIGHT
        SceneWeather.RAIN, SceneWeather.SHOWERS, SceneWeather.FREEZING_RAIN -> Rain.NORMAL
        SceneWeather.HEAVY_RAIN, SceneWeather.HEAVY_SHOWERS,
        SceneWeather.THUNDER, SceneWeather.HAIL,
        -> Rain.HEAVY
        else -> null
    }

/** La nieve, que cae meciéndose y se queda un momento posada. */
internal enum class Snow(
    /** Los de todos los planos, en [FALL_WIDTH_DP] de ancho. */
    val flakes: Int,
    /** Dp por segundo de los copos cercanos. */
    val speed: Float,
    /** Radio del copo mayor, en dp. */
    val radius: Float,
) {
    LIGHT(44, 34f, 1.6f),
    NORMAL(92, 44f, 1.9f),
    HEAVY(190, 62f, 2.2f),
}

internal val SceneWeather.snow: Snow?
    get() = when (this) {
        SceneWeather.LIGHT_SNOW -> Snow.LIGHT
        SceneWeather.SNOW -> Snow.NORMAL
        SceneWeather.HEAVY_SNOW -> Snow.HEAVY
        else -> null
    }

/** Si cae algo del cielo. */
val SceneWeather.isFalling: Boolean get() = rain != null || snow != null

/**
 * Inclinación de lo que cae: cuánto se desvía por cada dp que baja.
 *
 * El grado dice de **dónde** viene el viento, así que empuja al lado contrario.
 */
internal fun windSlant(windSpeed: Int?, windDegrees: Int?): Float {
    val speed = (windSpeed ?: 0).coerceIn(0, 60) / 60f
    val degrees = windDegrees ?: return 0f
    return -sin(Math.toRadians(degrees.toDouble())).toFloat() * speed * 0.6f
}

/** Un plano de lo que esté cayendo. */
internal fun ScenePen.drawFalling(elapsed: Float, layer: FallLayer) {
    spec.weather.rain?.let { drawRain(it, elapsed, layer) }
    spec.weather.snow?.let { drawSnow(it, elapsed, layer) }
    // Las piedras del horizonte serían puntos: ahí basta la lluvia.
    if (spec.weather == SceneWeather.HAIL && layer != FallLayer.HORIZON) drawHail(elapsed, layer)
}

/**
 * Reparte un plano y dice por dónde va cada partícula.
 *
 * [draw] recibe su número, dónde cae, de dónde sale, cuánto lleva de caída y cuánto en el
 * suelo (los dos de 0 a 1), su grosor y un número suyo de 0 a 1.
 */
private inline fun ScenePen.eachFalling(
    elapsed: Float,
    layer: FallLayer,
    seed: Int,
    /** Las de todos los planos en [FALL_WIDTH_DP], y sus dp por segundo. */
    amount: Int,
    speed: Float,
    /** Segundos que se la ve en el suelo. */
    stay: Float,
    draw: (index: Int, end: Offset, top: Float, fallen: Float, landed: Float, thickness: Float, phase: Float) -> Unit,
) {
    val random = Random(seed)
    // Con viento, las que cruzan un borde caen ya fuera: sin ellas quedaría una cuña seca.
    val drift = slant * (horizon - topInset)
    val from = min(0f, drift)
    val span = width + abs(drift)
    // Las que salen de más arriba tardan más en caer: con las mismas se verían más ralas.
    val share = (if (layer.fromFront) 1.3f else 1f) / FallLayer.entries.size
    val count = (amount * share * span / dp / FALL_WIDTH_DP).roundToInt()
    repeat(count) { index ->
        // Se reparten por donde caen, no por donde salen: con viento, el lado del que
        // sopla se quedaría seco.
        val x = from + (index + random.nextFloat()) / count * span
        val phase = random.nextFloat()
        val depth = random.nextFloat()
        val thickness = layer.thickness + random.nextFloat() * layer.spread
        val rest = random.nextFloat() * 0.35f

        val y = fallFloor(layer, x, depth)
        val top = fallTopFor(x, y, layer.fromFront) ?: return@repeat

        val falling = (y - top) / (speed * layer.speed * dp)
        val period = falling + stay + rest
        // Vueltas enteras por ciclo: así no salta cuando el reloj vuelve a cero.
        val turns = (SCENE_CYCLE_SECONDS / period).roundToInt()
        val now = (phase + elapsed / SCENE_CYCLE_SECONDS * turns).mod(1f) * period
        if (now >= falling + stay) return@repeat
        val landed = if (now < falling) 0f else (now - falling) / stay
        draw(index, Offset(x, y), top, (now / falling).coerceAtMost(1f), landed, thickness, phase)
    }
}

/** Opacidad en [position]: asoma poco a poco de la nube y se atenúa detrás del texto. */
private fun ScenePen.fallAlpha(position: Offset, top: Float): Float {
    val clear = if (abs(position.x - width / 2) < 70 * text.widthScale * dp) 0.65f else 1f
    return clear * ((position.y - top) / (14 * dp)).coerceIn(0f, 1f)
}

private fun ScenePen.drawRain(rain: Rain, elapsed: Float, layer: FallLayer) =
    eachFalling(elapsed, layer, layer.seed, rain.drops, rain.speed, layer.splash) { _, end, top, fallen, landed, thickness, _ ->
        if (fallen == 1f) {
            drawSplash(end, landed, layer)
            return@eachFalling
        }
        val y = top + (end.y - top) * fallen
        val tip = Offset(end.x - slant * (end.y - y), y)
        val length = min(rain.length * thickness * dp, y - top)
        scope.drawLine(
            RAINDROP.copy(alpha = layer.alpha * fallAlpha(tip, top)),
            tip - Offset(slant * length, length), tip,
            strokeWidth = 2f * thickness * dp,
            cap = StrokeCap.Round,
        )
    }

private fun ScenePen.drawSnow(snow: Snow, elapsed: Float, layer: FallLayer) =
    eachFalling(elapsed, layer, layer.seed, snow.flakes, snow.speed, SNOW_STAY_SECONDS) { index, end, top, fallen, landed, thickness, phase ->
        val y = top + (end.y - top) * fallen
        // Deja de mecerse al llegar, para posarse donde le toca.
        val sway = sin((fallen * 3 + phase) * TWO_PI) * 7f * thickness * dp * ((1f - fallen) * 5).coerceAtMost(1f)
        val center = Offset(end.x - slant * (end.y - y) + sway, y)
        // La nieve es más blanca que la lluvia y se distingue menos del cielo claro.
        val color = CREAM.copy(alpha = (layer.alpha * 1.25f).coerceAtMost(1f) * fallAlpha(center, top) * (1f - landed))
        val radius = snow.radius * thickness * dp
        if (layer == FallLayer.NEAR && index % 4 == 0) drawStarFlake(center, radius * 1.5f, color) else scope.drawCircle(color, radius, center)
    }

private fun ScenePen.drawStarFlake(center: Offset, radius: Float, color: Color) {
    for (arm in 0 until 3) {
        val angle = TWO_PI * arm / 6
        val tip = Offset(cos(angle), sin(angle)) * radius
        scope.drawLine(color, center - tip, center + tip, 0.9f * dp, StrokeCap.Round)
    }
}

/** Piedras de hielo entre la lluvia, que botan al caer. */
private fun ScenePen.drawHail(elapsed: Float, layer: FallLayer) =
    eachFalling(elapsed, layer, layer.seed + 1, HAIL_STONES, HAIL_SPEED, HAIL_STAY_SECONDS) { index, end, top, fallen, landed, thickness, _ ->
        val center = if (fallen < 1f) {
            val y = top + (end.y - top) * fallen
            Offset(end.x - slant * (end.y - y), y)
        } else {
            // Dos botes, el segundo más bajo, y el resto del tiempo quieta.
            val side = if (index % 2 == 0) 1f else -1f
            val hop = hailHop(landed)
            end + Offset(side * 6f * (landed * 2).coerceAtMost(1f), -8f * hop) * (thickness * dp)
        }
        val alpha = fallAlpha(center, top) * ((1f - landed) * 3).coerceAtMost(1f) * (layer.alpha * 1.3f).coerceAtMost(1f)
        val radius = 1.7f * thickness * dp
        scope.drawCircle(CREAM.copy(alpha = alpha), radius, center)
        // De lejos el contorno se comería la piedra.
        if (layer == FallLayer.NEAR) scope.drawCircle(light.ink.copy(alpha = alpha * 0.6f), radius, center, style = Stroke(0.6f * dp))
    }

/** Altura de los botes, de 0 a 1, según lo que lleva en el suelo. */
internal fun hailHop(landed: Float): Float = when {
    landed < 0.3f -> (landed / 0.3f).let { 4 * it * (1 - it) }
    landed < 0.5f -> ((landed - 0.3f) / 0.2f).let { 0.35f * 4 * it * (1 - it) }
    else -> 0f
}

/**
 * Altura a la que sale de la nube la gota que cae en ([x], [y]).
 *
 * Nulo si ahí no hay nube, que es lo que pasa en el claro de los chubascos.
 */
internal fun ScenePen.fallTopFor(x: Float, y: Float, front: Boolean): Float? {
    fun baseAt(sourceX: Float) = cloudBaseAt(sourceX.coerceIn(0f, width), front)

    // De qué nube sale depende de la altura de la nube: se afina en unas pocas vueltas.
    var top = topInset + CLOUD_BASE_DP * dp
    repeat(if (slant == 0f) 1 else 3) {
        top = (baseAt(x - slant * (y - top)) ?: return null) - CLOUD_DEPTH_DP * dp
    }
    if (!spec.weather.isShower) return top
    // Junto al claro la gota no puede nacer al aire, tampoco cuando la nube se mece.
    val source = x - slant * (y - top)
    val covered = (baseAt(source) ?: return null) >= top - CLOUD_DEPTH_DP * dp
    val margin = CLOUD_SWAY_DP * dp
    return top.takeIf { covered && baseAt(source - margin) != null && baseAt(source + margin) != null }
}

/** Onda y gotitas de una gota al caer; [t] va de 0 a 1. */
private fun ScenePen.drawSplash(center: Offset, t: Float, layer: FallLayer) {
    // Sobre el hielo no se abre la onda.
    if (!spec.weather.isFreezing) {
        val scale = layer.splashSize * dp
        val size = Size((2f + 7f * t) * scale, (0.8f + 2.4f * t) * scale)
        scope.drawOval(
            RAINDROP.copy(alpha = 0.7f * (1f - t)),
            center - Offset(size.width / 2, size.height / 2), size,
            style = Stroke((0.5f + 0.4f * layer.splashSize) * dp),
        )
    }
    if (layer != FallLayer.NEAR) return
    for ((side, height) in SPLASH_DROPS) {
        val hop = Offset((side + slant) * 3f * t, -height * 4f * t * (1f - t)) * dp
        scope.drawCircle(RAINDROP.copy(alpha = 0.85f * (1f - t)), 0.7f * dp, center + hop)
    }
}

/** Altura del suelo de cada plano en [x]; [depth], de 0 a 1, reparte las gotas entre su borde lejano y el cercano. */
private fun ScenePen.fallFloor(layer: FallLayer, x: Float, depth: Float): Float {
    val terrain = spec.landscape.terrain
    return when (layer) {
        // Queda escondido detrás de lo primero que hay.
        FallLayer.HORIZON -> horizon + when (terrain) {
            Terrain.COAST -> SEA_TOP + 4f
            Terrain.INLAND -> -66f
            Terrain.MOUNTAIN -> -30f
        } * dp
        FallLayer.FAR -> horizon + when (terrain) {
            Terrain.COAST -> headlandTopAt(x)?.let { it + 4f + depth * 6f } ?: (SEA_TOP + 8f + depth * 34f)
            Terrain.INLAND -> -50f + depth * 40f
            Terrain.MOUNTAIN -> -30f + depth * 24f
        } * dp
        FallLayer.MIDDLE -> groundAt(x) + (1f + depth * 4f) * dp
        // Más arriba salpicaría en el pie de la fila de delante.
        FallLayer.NEAR -> groundAt(x) + (17f + depth * 7f) * dp
    }
}

/**
 * Un relámpago: enciende el cielo y suelta un rayo desde una nube, por detrás del paisaje.
 *
 * [strength] sigue la curva de [flashAlphaAt].
 */
internal fun ScenePen.drawLightning(strength: Float, seed: Int) {
    if (strength <= 0f) return
    scope.drawRect(Color(0xFFEAF2FF).copy(alpha = strength * MAX_FLASH_ALPHA), size = Size(width, horizon))
    // Alterna de lado y nunca cae en el centro, donde está el texto.
    val random = Random(seed)
    val left = seed % 2 == 0
    val aside = 0.1f + 0.07f * random.nextFloat()
    val x = (if (left) aside else 1f - aside) * width
    val top = (cloudBaseAt(x, front = false) ?: return) - CLOUD_DEPTH_DP * dp
    val trunk = discharge(random, Offset(x, top), Offset(x, fallFloor(FallLayer.HORIZON, x, 0f)))
    drawDischarge(trunk, 1f, strength)
    // Las ramas se abren hacia el borde, lejos del texto.
    val outward = if (left) -1f else 1f
    for (branch in 0 until BOLT_BRANCHES) {
        val from = trunk[trunk.size * (branch + 1) / (BOLT_BRANCHES + 2) + random.nextInt(2)]
        val length = (24f + 22f * random.nextFloat()) * dp
        val to = from + Offset(outward * length * (0.5f + 0.4f * random.nextFloat()), length)
        drawDischarge(discharge(random, from, to), 0.5f, strength * 0.8f)
    }
}

/** Una línea quebrada entre dos puntos: cada tramo se parte por la mitad y se desvía, cada vez menos. */
private fun discharge(random: Random, from: Offset, to: Offset): List<Offset> {
    var points = listOf(from, to)
    var sway = (to - from).getDistance() * 0.07f
    repeat(4) {
        points = points.zipWithNext { a, b ->
            listOf(a, (a + b) / 2f + Offset((random.nextFloat() * 2 - 1) * sway, 0f))
        }.flatten() + to
        sway *= 0.6f
    }
    return points
}

/** El halo y, encima, el trazo blanco. */
private fun ScenePen.drawDischarge(points: List<Offset>, thickness: Float, alpha: Float) {
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    fun stroke(color: Color, widthDp: Float) = scope.drawPath(
        path, color, style = Stroke(widthDp * thickness * dp, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    stroke(BOLT_GLOW.copy(alpha = alpha * 0.16f), 10f)
    stroke(BOLT_GLOW.copy(alpha = alpha * 0.35f), 4.5f)
    stroke(Color.White.copy(alpha = alpha), 1.8f)
}

private val RAINDROP = Color(0xFFC4E6F0)

/** Ancho para el que se cuentan las gotas de [Rain]. */
private const val FALL_WIDTH_DP = 411f

/** Panza de las nubes bajo la barra de estado, a ojo: el punto de partida de [fallTopFor]. */
private const val CLOUD_BASE_DP = 90f

/** Cuánto por encima de la panza nace una gota. */
private const val CLOUD_DEPTH_DP = 5f

/** Hacia dónde y hasta qué altura salta cada gotita. */
private val SPLASH_DROPS = listOf(-1f to 2.5f, 0.25f to 4f, 1f to 2.5f)

private const val SNOW_STAY_SECONDS = 1.6f

private const val HAIL_STONES = 72
private const val HAIL_SPEED = 400f
private const val HAIL_STAY_SECONDS = 1.1f

private val BOLT_GLOW = Color(0xFFB4C6FF)
private const val BOLT_BRANCHES = 3
