package com.nubo.nubo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.nubo.nubo.domain.weather.WeatherIcon
import com.nubo.nubo.ui.theme.LocalNuboStyle
import kotlin.math.cos
import kotlin.math.sin

/**
 * Icono del tiempo, en el estilo que esté puesto.
 *
 * El dibujado se sale un poco de su hueco: a color y con contorno necesita más
 * tamaño que uno de línea, y así no cambia el alto de ninguna fila.
 */
@Composable
fun SkyIcon(
    icon: WeatherIcon,
    contentDescription: String?,
    size: Dp,
    /** Solo del icono de línea; el dibujado lleva sus colores. */
    tint: Color = Color.White,
) {
    val style = LocalNuboStyle.current
    // Sin dato no hay dibujo: el interrogante es el de línea en los dos estilos.
    if (!style.illustrated || icon == WeatherIcon.UNKNOWN) {
        Icon(icon.toImageVector(), contentDescription, Modifier.size(size), tint)
        return
    }
    val labelled = if (contentDescription == null) {
        Modifier
    } else {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    Canvas(labelled.size(size).requiredSize(size * GLYPH_GROWTH)) {
        scale(this.size.minDimension / 24f, Offset.Zero) { GlyphPen(this, style.ink).draw(icon) }
    }
}

/** Dibuja los iconos sobre 24×24, con tinta y color plano como el paisaje. */
private class GlyphPen(private val scope: DrawScope, private val ink: Color) {

    fun draw(icon: WeatherIcon) = when (icon) {
        WeatherIcon.SUN -> sun(12f, 12f, 5f)
        WeatherIcon.MOON -> moon(12f, 12f, 8f)
        WeatherIcon.CLOUD_SUN -> {
            sun(16f, 8f, 4f)
            cloud(-1f, 5f, CREAM)
        }
        // La hoz mira al otro lado: si no, la nube tapa justo lo iluminado.
        WeatherIcon.CLOUD_MOON -> {
            moon(15.5f, 8f, 6.5f, biteSide = -1f)
            cloud(-1f, 5f, CREAM)
        }
        WeatherIcon.CLOUD -> cloud(0f, 3f, CREAM)
        WeatherIcon.CLOUD_FOG -> {
            cloud(0f, -1f, GREY)
            line(5f, 18.5f, 19f, 18.5f, CREAM)
            line(8f, 21.8f, 16f, 21.8f, CREAM)
        }
        // La misma escala que los de línea: la llovizna se separa por el largo del
        // trazo, y la lluvia por cuántos hay y por lo oscura que es la nube.
        WeatherIcon.CLOUD_DRIZZLE -> rainy(2, 2f, CREAM)
        WeatherIcon.CLOUD_RAIN_LIGHT -> rainy(2, 4f, GREY)
        WeatherIcon.CLOUD_RAIN -> rainy(3, 4f, GREY)
        WeatherIcon.CLOUD_RAIN_HEAVY -> rainy(4, 5f, DARK)
        WeatherIcon.CLOUD_SNOW_LIGHT -> snowy(1, CREAM)
        WeatherIcon.CLOUD_SNOW -> snowy(2, CREAM)
        WeatherIcon.CLOUD_SNOW_HEAVY -> snowy(3, GREY)
        WeatherIcon.CLOUD_LIGHTNING -> {
            inked(BOLT, SUN)
            cloud(0f, -2f, DARK)
        }
        WeatherIcon.UNKNOWN -> Unit
    }

    private fun inked(path: Path, color: Color) {
        scope.drawPath(path, color)
        scope.drawPath(
            path,
            ink,
            style = Stroke(INK_WIDTH, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float = 1.9f) {
        scope.drawLine(ink, Offset(x1, y1), Offset(x2, y2), width + 1.8f, StrokeCap.Round)
        scope.drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
    }

    private fun sun(x: Float, y: Float, radius: Float) {
        for (i in 0 until 8) {
            val angle = i * Math.PI.toFloat() / 4
            val near = radius + 2.6f
            val far = radius + 4.2f
            line(
                x + cos(angle) * near, y + sin(angle) * near,
                x + cos(angle) * far, y + sin(angle) * far,
                SUN, 1.5f,
            )
        }
        inked(circle(x, y, radius), SUN)
    }

    private fun moon(x: Float, y: Float, radius: Float, biteSide: Float = 1f) {
        val bite = circle(x + radius * 0.55f * biteSide, y - radius * 0.3f, radius * 0.85f)
        inked(Path.combine(PathOperation.Difference, circle(x, y, radius), bite), MOON)
    }

    private fun cloud(dx: Float, dy: Float, color: Color) =
        scope.translate(dx, dy) { inked(CLOUD, color) }

    private fun rainy(count: Int, length: Float, color: Color) {
        for (i in 0 until count) {
            val x = 12.6f + (i - (count - 1) / 2f) * 4.2f
            line(x, 17.6f, x - length * 0.3f, 17.6f + length, RAIN)
        }
        cloud(0f, -1f, color)
    }

    /** Asteriscos y no puntos, que a este tamaño se confunden con la llovizna. */
    private fun snowy(count: Int, color: Color) {
        // Toda la tinta antes que el blanco: si no, cada copo pisaría al de al lado.
        for ((stroke, width) in listOf(ink to 2.8f, Color.White to 1.1f)) {
            for (i in 0 until count) {
                val center = Offset(12f + (i - (count - 1) / 2f) * 6.2f, 20f)
                for (degrees in intArrayOf(90, 30, 150)) {
                    val radians = Math.toRadians(degrees.toDouble()).toFloat()
                    val arm = Offset(cos(radians), sin(radians)) * 2.4f
                    scope.drawLine(stroke, center - arm, center + arm, width, StrokeCap.Round)
                }
            }
        }
        cloud(0f, -1f, color)
    }

    private fun circle(x: Float, y: Float, radius: Float) =
        Path().apply { addOval(Rect(Offset(x, y), radius)) }

    private companion object {
        const val INK_WIDTH = 1.5f
        val SUN = Color(0xFFF6C65B)
        val MOON = Color(0xFFF3E6BE)
        val CREAM = Color(0xFFFFF0DC)
        val GREY = Color(0xFFB9C8D0)
        val DARK = Color(0xFF8397A6)
        val RAIN = Color(0xFF7CC4E8)

        /** La silueta de la nube de [NuboWeatherIcons], rellena. */
        val CLOUD = Path().apply {
            moveTo(17.92f, 7.02f)
            cubicTo(17.45f, 4.18f, 14.97f, 2f, 12f, 2f)
            cubicTo(9.82f, 2f, 7.83f, 3.18f, 6.78f, 5.06f)
            cubicTo(4.09f, 5.41f, 2f, 7.74f, 2f, 10.5f)
            cubicTo(2f, 13.53f, 4.47f, 16f, 7.5f, 16f)
            lineTo(17.5f, 16f)
            cubicTo(19.98f, 16f, 22f, 13.98f, 22f, 11.5f)
            cubicTo(22f, 9.16f, 20.21f, 7.23f, 17.92f, 7.02f)
            close()
        }

        val BOLT = Path().apply {
            moveTo(13f, 13f)
            lineTo(8.5f, 19f)
            lineTo(11.5f, 19f)
            lineTo(10f, 23.5f)
            lineTo(15.5f, 17f)
            lineTo(12.5f, 17f)
            lineTo(14.5f, 13f)
            close()
        }
    }
}

/** Cuánto mayor que el de línea es el icono dibujado. */
private const val GLYPH_GROWTH = 1.25f
