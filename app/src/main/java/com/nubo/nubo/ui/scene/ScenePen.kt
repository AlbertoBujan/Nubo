package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nubo.nubo.ui.theme.NuboStyle
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * Lápiz de la escena: mide en dp y tiñe los colores con la luz del momento.
 *
 * El origen vertical es el **horizonte**, donde acaba la cabecera, y no una
 * fracción de pantalla: la cabecera mide lo mismo en un móvil alto que en uno
 * bajo, y el paisaje tiene que caber en ella.
 */
internal class ScenePen(
    val scope: DrawScope,
    val light: SceneLight,
    /** Ancho de la escena en píxeles; no es el del lienzo en las miniaturas. */
    val width: Float,
    val height: Float,
    val topInset: Float,
    /** Cuánto ha crecido el texto con la letra del sistema. */
    val text: HeaderText = HeaderText(),
    /** Inclinación de lo que cae. Ver [windSlant]. */
    val slant: Float = 0f,
    val sky: SkyPosition = SkyPosition(),
) {
    val dp = scope.density
    val spec get() = light.spec
    val life get() = light.spec.life

    /** 1 si el viento va a la derecha y -1 si va a la izquierda. */
    val windward = if (spec.windToLeft) -1f else 1f
    val horizon = topInset + text.horizonDp * dp

    /** Dp libres desde cada borde hasta el texto del centro. */
    private val sideRoom = width / dp / 2 - TEXT_HALF_DP * text.widthScale

    /** Si algo que llega a [reach] dp del borde deja libre el texto. */
    fun fits(reach: Float) = reach <= sideRoom

    /** Perfil del primer prado; en pantallas estrechas no sube hasta el texto. */
    val ground = if (fits(100f)) GROUND else NARROW_GROUND

    /** Recorta a lo que cabe sin meterse bajo el texto. */
    fun limited(reach: Float) = min(reach, max(sideRoom, 40f))
    val outline = Stroke(INK_DP * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)

    /** Fracción del ancho y dp desde el horizonte (negativo, hacia arriba). */
    fun at(x: Float, y: Float) = Offset(x * width, horizon + y * dp)

    /** En dp desde la barra de estado con letra normal; baja con el horizonte. */
    fun fromTop(x: Float, y: Float) = at(x, y - SCENE_HORIZON_DP)

    fun fill(path: Path, color: Color, distance: Float = 0f) =
        scope.drawPath(path, light.tint(color, distance))

    fun ink(path: Path, alpha: Float = 1f, distance: Float = 0f) =
        scope.drawPath(
            path,
            androidx.compose.ui.graphics.lerp(
                light.ink, light.sky.last(), light.inkFade(distance),
            ).copy(alpha = alpha),
            style = outline,
        )

    fun shape(path: Path, color: Color, distance: Float = 0f) {
        fill(path, color, distance)
        ink(path, distance = distance)
    }

    /** Polígono en dp alrededor de [base]: x, y, x, y… */
    fun poly(base: Offset, vararg xy: Float) = Path().apply {
        for (i in xy.indices step 2) {
            val x = base.x + xy[i] * dp
            val y = base.y + xy[i + 1] * dp
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    fun box(base: Offset, x: Float, y: Float, w: Float, h: Float, color: Color, inked: Boolean = true) {
        val topLeft = base + Offset(x * dp, y * dp)
        val size = Size(w * dp, h * dp)
        scope.drawRect(light.tint(color), topLeft, size)
        if (inked) scope.drawRect(light.ink, topLeft, size, style = outline)
    }

    /** Si la ventana está encendida: cada una se apaga a su hora, según [seed] de 0 a 1. */
    fun lit(seed: Float) = light.lampsOn && seed * 100 < life.lights

    /** Altura del primer prado en [x] píxeles: donde se apoyan las cosas. */
    fun groundAt(x: Float): Float = ridgeAt(ground, x)

    /** Altura en [x] píxeles del perfil que dibuja [ridge]. */
    fun ridgeAt(offsets: List<Float>, x: Float): Float {
        val along = (x / width).coerceIn(0f, 1f) * (offsets.size - 1)
        val from = along.toInt().coerceAtMost(offsets.size - 2)
        val t = along - from
        val eased = t * t * (3 - 2 * t)
        return horizon + (offsets[from] + (offsets[from + 1] - offsets[from]) * eased) * dp
    }

    /** Punto del suelo a [dpFromEdge] de un borde: así los grupos no se separan. */
    fun ground(left: Boolean, dpFromEdge: Float, sink: Float = 4f): Offset {
        val x = if (left) dpFromEdge * dp else width - dpFromEdge * dp
        return Offset(x, groundAt(x) + sink * dp)
    }

    /** Perfil ondulado que pasa por [offsets], repartidos a lo ancho. */
    fun ridge(offsets: List<Float>) = Path().apply {
        val ys = offsets.map { horizon + it * dp }
        moveTo(0f, ys[0])
        for (i in 1 until ys.size) {
            val x0 = width * (i - 1) / (ys.size - 1)
            val x1 = width * i / (ys.size - 1)
            cubicTo((x0 + x1) / 2, ys[i - 1], (x0 + x1) / 2, ys[i], x1, ys[i])
        }
    }

    /** Como [ridge], pero sin un rellano en cada punto: para lomas lejanas, donde parecían mesetas. */
    fun slope(offsets: List<Float>) = Path().apply {
        val step = width / (offsets.size - 1)
        val ys = offsets.map { horizon + it * dp }
        moveTo(0f, ys[0])
        for (i in 1 until ys.size - 1) {
            val last = i == ys.size - 2
            quadraticTo(i * step, ys[i], if (last) width else (i + 0.5f) * step, if (last) ys[i + 1] else (ys[i] + ys[i + 1]) / 2)
        }
    }

    /** Terreno desde un perfil hasta muy por debajo de la pantalla, para poder subir. */
    fun land(ridge: Path) = Path().apply {
        addPath(ridge)
        lineTo(width, height * 2)
        lineTo(0f, height * 2)
        close()
    }

    companion object {
        private val GROUND = listOf(-30f, -12f, 0f, -8f, -24f)
        private val NARROW_GROUND = listOf(-30f, 0f, 2f, 0f, -24f)
    }
}

internal fun polygon(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

/** Ángulo que da [turns] vueltas enteras por ciclo, para no saltar al reiniciarse. */
internal fun cycleAngle(elapsed: Float, turns: Int): Float =
    TWO_PI * turns * (elapsed / SCENE_CYCLE_SECONDS)

internal const val TWO_PI = 2f * PI.toFloat()

/** De la barra de estado al título «Próximas horas», que cae así sobre hierba lisa. */
internal const val SCENE_HORIZON_DP = 262f

/** Lo que de la cabecera no es texto y no crece con la letra: la barra y un margen. */
private const val FIXED_HEADER_DP = 56f

/** Media anchura de «4° menos que ayer», con aire. */
private const val TEXT_HALF_DP = 66f

/** Cuerpos de los cinco textos de la cabecera, en sp; ver `CityContent`. */
private val HEADER_SIZES = NuboStyle.Default.header.sizes

/**
 * Cuánto crece la cabecera con la letra del sistema.
 *
 * Son dos factores porque desde Android 14 los textos grandes crecen menos que
 * los pequeños: el alto lo manda la temperatura, y el ancho, la última línea.
 */
internal data class HeaderText(val heightScale: Float = 1f, val widthScale: Float = 1f) {
    val horizonDp: Float
        get() = FIXED_HEADER_DP + (SCENE_HORIZON_DP - FIXED_HEADER_DP) * heightScale

    companion object {
        fun of(density: Density) = with(density) {
            HeaderText(
                heightScale = HEADER_SIZES.map { it.sp.toPx() }.sum() / HEADER_SIZES.sum().dp.toPx(),
                widthScale = HEADER_SIZES.last().sp.toPx() / HEADER_SIZES.last().dp.toPx(),
            )
        }
    }
}
internal const val SCENE_CYCLE_SECONDS = 600f
internal const val INK_DP = 1.6f

internal val LAMP = Color(0xFFFFD98A)
internal val CREAM = Color(0xFFFFF1DC)
