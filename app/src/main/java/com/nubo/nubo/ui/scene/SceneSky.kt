package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** El degradado, que no se mueve con la página. */
internal fun ScenePen.drawSkyGradient() {
    // Con el tamaño de la escena, no el del lienzo: en las miniaturas no coinciden.
    scope.drawRect(
        Brush.verticalGradient(light.sky, startY = 0f, endY = horizon),
        size = Size(width, height),
    )
}

/** Lo que hay en el cielo, de lo más lejano a lo más cercano. */
internal fun ScenePen.drawSky(elapsed: Float) {
    val night = spec.phase == SunPhase.NIGHT
    if (!spec.weather.overcast) {
        if (night) {
            drawStars(elapsed)
            drawMoon()
        } else {
            drawSun(sunCenter(), elapsed)
        }
    }
    if (spec.weather == SceneWeather.DRIZZLE && !night) drawRainbow()
    if (!night && spec.weather.gloom < 0.6f) drawBirds(elapsed)
    if (spec.weather.overcast) drawCloudBank(elapsed) else drawLooseClouds(elapsed)
}

/** Bajo y a un lado al salir y al ponerse; alto a mediodía. */
private fun ScenePen.sunCenter(): Offset = when (spec.phase) {
    SunPhase.SUNRISE -> fromTop(0.255f, 158f)
    SunPhase.SUNSET -> fromTop(0.745f, 164f)
    else -> fromTop(0.85f, 134f)
}

private fun ScenePen.sway(elapsed: Float, turns: Int, amplitude: Float, phase: Float = 0f) =
    sin(cycleAngle(elapsed, turns) + phase) * amplitude * dp

private fun ScenePen.drawSun(center: Offset, elapsed: Float) = with(scope) {
    val color = when (spec.phase) {
        SunPhase.SUNRISE -> Color(0xFFFFC58F)
        SunPhase.SUNSET -> Color(0xFFFFB45E)
        else -> SUN
    }
    val radius = 25 * dp
    val breath = 1f + 0.03f * sin(cycleAngle(elapsed, 120))
    // Halos planos, con borde, en vez de un resplandor difuso: es lo que hace
    // que se lea como dibujo.
    drawCircle(color.copy(alpha = 0.14f), radius * 2.1f * breath, center)
    drawCircle(color.copy(alpha = 0.20f), radius * 1.75f * breath, center)

    rotate(degrees = 360f * 6 * elapsed / SCENE_CYCLE_SECONDS, pivot = center) {
        for (ray in 0 until SUN_RAYS) {
            val angle = TWO_PI * ray / SUN_RAYS
            val length = if (ray % 2 == 0) 1.62f else 1.48f
            val direction = Offset(cos(angle), sin(angle))
            drawLine(
                color,
                center + direction * (radius * 1.3f),
                center + direction * (radius * length * breath),
                strokeWidth = 3.5f * dp,
                cap = StrokeCap.Round,
            )
        }
    }
    drawCircle(color, radius, center)
    drawCircle(light.ink, radius, center, style = outline)
}

private fun ScenePen.drawMoon() = with(scope) {
    val center = fromTop(0.85f, 134f)
    val radius = 22 * dp
    // La nueva se queda en un disco oscuro y sin halo: está, pero no alumbra.
    if (spec.moon != SceneMoon.NEW) {
        drawCircle(CREAM.copy(alpha = 0.07f), radius * 2.2f, center)
        drawCircle(CREAM.copy(alpha = 0.09f), radius * 1.65f, center)
    }
    drawCircle(MOON_DARK, radius, center)
    if (spec.moon != SceneMoon.NEW) {
        clipPath(litMoon(center, radius)) {
            drawCircle(MOON, radius, center)
            for ((x, y, r) in MOON_CRATERS) {
                drawCircle(MOON_SHADE, r * dp, center + Offset(x * dp, y * dp))
            }
        }
    }
    drawCircle(light.ink, radius, center, style = outline)
}

/** Parte iluminada: el disco entero, o un gajo entre el borde y la línea de sombra. */
private fun ScenePen.litMoon(center: Offset, radius: Float) = Path().apply {
    val disc = Rect(center, radius)
    if (spec.moon == SceneMoon.FULL) {
        addOval(disc)
        return@apply
    }
    val shadow = Rect(center.x - radius * 0.3f, disc.top, center.x + radius * 0.3f, disc.bottom)
    val side = if (spec.moon == SceneMoon.LIT_RIGHT) 1f else -1f
    arcTo(disc, -90f, 180f * side, forceMoveTo = true)
    arcTo(shadow, 90f, -180f * side, forceMoveTo = false)
    close()
}

private fun ScenePen.drawStars(elapsed: Float) = with(scope) {
    val random = Random(29)
    repeat(if (spec.weather == SceneWeather.CLEAR) 46 else 20) { index ->
        val x = random.nextFloat()
        val y = -30f + random.nextFloat() * 215f
        val center = Offset(x * width, topInset + y * dp)
        val phase = random.nextFloat() * TWO_PI
        val size = (0.8f + random.nextFloat() * 1.1f) * dp
        val shine = 0.6f + 0.4f * sin(cycleAngle(elapsed, 70 + index % 5 * 9) + phase)
        val color = CREAM.copy(alpha = 0.85f * shine)
        // Junto a la temperatura, una estrella se lee como una coma decimal.
        if (x in 0.27f..0.73f && y > 60f) return@repeat
        if (index % 7 == 0) {
            // Unas pocas de cuatro puntas; todas iguales parecerían ruido.
            val arm = size * 2.6f
            drawLine(color, center - Offset(arm, 0f), center + Offset(arm, 0f), 1.2f * dp, StrokeCap.Round)
            drawLine(color, center - Offset(0f, arm), center + Offset(0f, arm), 1.2f * dp, StrokeCap.Round)
        } else {
            drawCircle(color, size, center)
        }
    }
}

/** Arcoíris de llovizna, pequeño y a un lado para no cruzar el texto. */
private fun ScenePen.drawRainbow() = with(scope) {
    val center = at(0.96f, 0f)
    RAINBOW.forEachIndexed { index, color ->
        drawCircle(
            light.tint(color).copy(alpha = 0.75f),
            radius = (112f - index * 6f) * dp,
            center = center,
            style = Stroke(6.4f * dp),
        )
    }
}

// ── Nubes ───────────────────────────────────────────────────────────────────

private fun ScenePen.drawLooseClouds(elapsed: Float) {
    // Se aparta del faro, que está justo debajo.
    val lighthouse = spec.landscape == Landscape(Terrain.COAST, Settlement.WILD)
    drawCloud((if (lighthouse) fromTop(0.235f, 106f) else fromTop(0.13f, 105f)) + Offset(sway(elapsed, 14, 5f), 0f), 1f, CREAM)
    drawCloud(fromTop(0.97f, 152f) + Offset(sway(elapsed, 11, 6f), 0f), 0.8f, CREAM)
    if (spec.weather == SceneWeather.PARTLY) {
        // Una delante del sol: es lo que distingue los intervalos del despejado.
        drawCloud(fromTop(0.80f, 146f) + Offset(sway(elapsed, 12, 7f, 1f), 0f), 1.15f, CREAM)
        drawCloud(fromTop(0.24f, 132f) + Offset(sway(elapsed, 10, 6f, 2f), 0f), 0.75f, CREAM)
    }
}

/**
 * Techo de nubes de los días cubiertos.
 *
 * Pasa por detrás del nombre de la ciudad, que es blanco: por eso es de un azul
 * medio y no crema, y su contorno es tenue.
 */
private fun ScenePen.drawCloudBank(elapsed: Float) {
    val base = lerp(light.sky.first(), Color.White, 0.12f)
    // De noche el cielo ya es casi negro: más oscuras, las nubes no se verían.
    val front = if (spec.phase == SunPhase.NIGHT) {
        lerp(light.sky.first(), Color.White, 0.05f)
    } else {
        lerp(light.sky.first(), Color.Black, 0.10f + 0.12f * spec.weather.gloom)
    }
    for ((x, y, scale) in CLOUD_BANK_BACK) {
        drawCloud(Offset(x * width, topInset + y * dp) + Offset(sway(elapsed, 9, 7f, x * 9), 0f), scale, base, 0.25f, raw = true)
    }
    for ((x, y, scale) in CLOUD_BANK_FRONT) {
        drawCloud(Offset(x * width, topInset + y * dp) + Offset(sway(elapsed, 12, 9f, x * 7), 0f), scale, front, 0.3f, raw = true)
    }
}

private fun ScenePen.drawCloud(
    center: Offset,
    scale: Float,
    color: Color,
    inkAlpha: Float = 1f,
    raw: Boolean = false,
) = with(scope) {
    val unit = dp * scale
    val body = if (raw) color else light.tint(color)
    val shade = if (raw) lerp(body, light.ink, 0.12f) else light.tint(CLOUD_SHADE)
    // Primero todos los círculos un poco mayores en tinta y luego el relleno:
    // queda solo el contorno de la unión. La tinta va ya mezclada y opaca, que
    // con transparencia se vería cada círculo por separado.
    val edge = lerp(body, light.ink, inkAlpha)
    for ((x, y, r) in CLOUD_PUFFS) {
        drawCircle(edge, r * unit + INK_DP * dp, center + Offset(x * unit, y * unit))
    }
    for ((x, y, r) in CLOUD_PUFFS) {
        drawCircle(shade, r * unit, center + Offset(x * unit, y * unit))
    }
    for ((x, y, r) in CLOUD_PUFFS) {
        drawCircle(body, (r - 2f) * unit, center + Offset((x + 1f) * unit, (y - 2f) * unit))
    }
}

private fun ScenePen.drawBirds(elapsed: Float) = with(scope) {
    val gulls = spec.landscape.terrain == Terrain.COAST
    val color = if (gulls) light.tint(CREAM) else light.ink
    val travel = (elapsed / SCENE_CYCLE_SECONDS * 14).mod(1f)
    val lead = (travel * 1.4f - 0.2f) * width
    for (index in 0 until 3) {
        val flap = sin(cycleAngle(elapsed, 540) + index * 1.3f)
        val span = (if (gulls) 7.5f else 6f - index * 0.8f) * dp
        val center = Offset(
            lead - index * 17 * dp,
            fromTop(0f, 100f + (index % 2) * 9).y + sway(elapsed, 60, 4f, index.toFloat()),
        )
        val tip = center.y - span * (0.25f + 0.35f * flap)
        val wings = Path().apply {
            moveTo(center.x - span, tip)
            quadraticTo(center.x - span * 0.4f, center.y - span * 0.5f, center.x, center.y)
            quadraticTo(center.x + span * 0.4f, center.y - span * 0.5f, center.x + span, tip)
        }
        drawPath(wings, color, style = Stroke(1.7f * dp, cap = StrokeCap.Round))
    }
}

/** Jirones de niebla a los lados; por el centro pasa el texto. */
internal fun ScenePen.drawFog(elapsed: Float) = with(scope) {
    val color = lerp(light.sky.last(), Color.White, 0.45f)
    FOG_WISPS.forEachIndexed { index, (x, y, w) ->
        val left = fromTop(x, y) + Offset(sway(elapsed, 16 + index, 12f, index.toFloat()), 0f)
        val size = Size(w * dp, 13 * dp)
        drawRoundRect(
            color.copy(alpha = 0.5f), left - Offset(size.width / 2, 0f), size,
            androidx.compose.ui.geometry.CornerRadius(size.height / 2),
        )
    }
}

private val SUN = Color(0xFFFFD27A)
private val MOON = Color(0xFFF6EBCB)
private val MOON_DARK = Color(0xFF3A4670)
private val MOON_SHADE = Color(0xFFD9CDB4)
private val CLOUD_SHADE = Color(0xFFEBCDB4)
private const val SUN_RAYS = 12

private val MOON_CRATERS = listOf(
    Triple(-7f, -6f, 4.5f), Triple(6f, 4f, 5.5f), Triple(-6f, 9f, 3f), Triple(8f, -9f, 2.4f),
)
private val RAINBOW = listOf(
    Color(0xFFE8776A), Color(0xFFF0A860), Color(0xFFF3D479), Color(0xFF8CC78A),
    Color(0xFF6BB0CF), Color(0xFF9A86C4),
)
private val CLOUD_PUFFS = listOf(
    Triple(-23f, 4f, 9f), Triple(-10f, -3f, 14f), Triple(8f, -1f, 12f),
    Triple(22f, 5f, 8f), Triple(0f, 5f, 9f),
)
private val CLOUD_BANK_BACK = listOf(
    Triple(0.02f, 78f, 2.1f), Triple(0.33f, 60f, 2.4f), Triple(0.68f, 66f, 2.3f), Triple(1.0f, 82f, 2.2f),
)
private val CLOUD_BANK_FRONT = listOf(
    Triple(0.15f, 6f, 2.9f), Triple(0.52f, -4f, 3.3f), Triple(0.88f, 8f, 3.0f),
)
private val FOG_WISPS = listOf(
    Triple(0.08f, 128f, 120f), Triple(0.95f, 150f, 130f), Triple(0.02f, 172f, 150f),
    Triple(0.90f, 190f, 140f), Triple(0.12f, 212f, 130f), Triple(1.0f, 222f, 150f),
)
