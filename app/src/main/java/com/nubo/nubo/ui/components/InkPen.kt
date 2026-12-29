package com.nubo.nubo.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** El trazo común de los iconos dibujados: color plano con contorno de tinta, sobre 24×24. */
internal open class InkPen(protected val scope: DrawScope, protected val ink: Color) {

    protected fun inked(path: Path, color: Color) {
        scope.drawPath(path, color)
        scope.drawPath(path, ink, style = pen(INK_WIDTH))
    }

    protected fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float = 1.9f) {
        scope.drawLine(ink, Offset(x1, y1), Offset(x2, y2), width + INK_AROUND, ROUND)
        scope.drawLine(color, Offset(x1, y1), Offset(x2, y2), width, ROUND)
    }

    /** Un dibujo de trazo: toda la tinta debajo, para que no parta los cruces. */
    protected fun stroke(path: Path, color: Color, width: Float) {
        scope.drawPath(path, ink, style = pen(width + INK_AROUND))
        scope.drawPath(path, color, style = pen(width))
    }

    protected fun circle(x: Float, y: Float, radius: Float) =
        Path().apply { addOval(Rect(Offset(x, y), radius)) }

    private fun pen(width: Float) = Stroke(width, cap = ROUND, join = StrokeJoin.Round)

    private companion object {
        const val INK_WIDTH = 1.5f
        const val INK_AROUND = 1.8f
    }
}

internal val ROUND = StrokeCap.Round

internal val SUN = Color(0xFFF6C65B)
internal val MOON = Color(0xFFF3E6BE)
internal val CREAM = Color(0xFFFFF0DC)
internal val GREY = Color(0xFFB9C8D0)
internal val DARK = Color(0xFF8397A6)
internal val RAIN = Color(0xFF7CC4E8)

/** La silueta de la nube, la de `Thunderstorm` de Material. */
internal val CLOUD = Path().apply {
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
