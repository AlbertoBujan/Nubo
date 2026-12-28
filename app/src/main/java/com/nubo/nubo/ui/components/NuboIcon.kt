package com.nubo.nubo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brightness1
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Brightness1
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flood
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.nubo.nubo.ui.theme.LocalNuboStyle
import kotlin.math.cos
import kotlin.math.sin

/** Los iconos de la app que no son del tiempo, con su versión de línea para el clásico. */
enum class Glyph(val line: ImageVector) {
    WIND(Icons.Outlined.Air),
    WAVE(Icons.Outlined.Waves),
    DROP(Icons.Outlined.WaterDrop),
    SNOWFLAKE(Icons.Outlined.AcUnit),
    BOLT(Icons.Outlined.Bolt),
    THERMOMETER(Icons.Outlined.Thermostat),
    FOG(Icons.Outlined.CloudQueue),
    FLOOD(Icons.Outlined.Flood),
    FIRE(Icons.Outlined.LocalFireDepartment),
    WARNING(Icons.Outlined.Warning),
    CLOCK(Icons.Outlined.Schedule),
    CALENDAR(Icons.Outlined.CalendarMonth),
    PIN(Icons.Outlined.LocationOn),
    LOCATE(Icons.Outlined.MyLocation),
    SEARCH(Icons.Outlined.Search),
    GEAR(Icons.Outlined.Settings),
    PALETTE(Icons.Outlined.Palette),
    LANDSCAPE(Icons.Outlined.Landscape),
    TEXT_SIZE(Icons.Outlined.FormatSize),
    RULER(Icons.Outlined.Straighten),
    SYNC(Icons.Outlined.Sync),
    UPDATE(Icons.Outlined.SystemUpdate),
    INFO(Icons.Outlined.Info),
    TRASH(Icons.Outlined.Delete),
    CLOUD_OFF(Icons.Outlined.CloudOff),
    HOURGLASS(Icons.Outlined.HourglassEmpty),
    FULL_MOON(Icons.Filled.Brightness1),
    NEW_MOON(Icons.Outlined.Brightness1),
    TREND_UP(Icons.Outlined.TrendingUp),
    TREND_DOWN(Icons.Outlined.TrendingDown),
    MENU(Icons.Filled.Menu),
    BACK(Icons.AutoMirrored.Filled.ArrowBack),
    PLUS(Icons.Filled.Add),
    CHECK(Icons.Filled.Check),
    CHEVRON(Icons.AutoMirrored.Filled.KeyboardArrowRight),
    COLLAPSE(Icons.Filled.ExpandLess),
}

/** Un icono de la app, en el estilo que esté puesto. El tamaño va en [modifier]. */
@Composable
fun NuboIcon(
    glyph: Glyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    /** Solo del icono de línea; el dibujado lleva sus colores. */
    tint: Color = LocalContentColor.current,
    /** Cambia el color principal del dibujado: en un aviso es el de su nivel. */
    fill: Color? = null,
    /** Cuánto se sale el dibujado de su hueco. */
    growth: Float = 1.15f,
) {
    val style = LocalNuboStyle.current
    if (!style.illustrated) {
        Icon(glyph.line, contentDescription, modifier, tint)
        return
    }
    val labelled = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    Canvas(labelled) {
        val unit = size.minDimension / 24f * growth
        translate(center.x - 12f * unit, center.y - 12f * unit) {
            scale(unit, Offset.Zero) { IconPen(this, style.ink).draw(glyph, fill) }
        }
    }
}

/** Dibuja sobre 24×24, con la misma tinta y los mismos colores que los del tiempo. */
private class IconPen(scope: DrawScope, ink: Color) : InkPen(scope, ink) {

    fun draw(glyph: Glyph, fill: Color?) {
        when (glyph) {
            Glyph.WIND -> stroke(WIND, fill ?: CREAM, 2.2f)
            Glyph.WAVE -> {
                inked(WAVE, fill ?: RAIN)
                mark(6f, 17f, 11f, 17f)
            }
            Glyph.DROP -> {
                inked(DROP, fill ?: RAIN)
                mark(8.6f, 14.5f, 9.8f, 17.4f)
            }
            Glyph.SNOWFLAKE -> stroke(FLAKE, fill ?: Color.White, 2f)
            Glyph.BOLT -> inked(BOLT, fill ?: SUN)
            Glyph.THERMOMETER -> {
                inked(THERMOMETER, fill ?: CREAM)
                val mercury = if (fill == null) CORAL else ink
                bare(12f, 8.5f, 12f, 17f, mercury, 2f)
                scope.drawCircle(mercury, 2.4f, Offset(12f, 17f))
            }
            Glyph.FOG -> {
                scope.translate(0f, -1f) { inked(CLOUD, fill ?: GREY) }
                line(5f, 18.5f, 19f, 18.5f, fill ?: CREAM)
                line(8f, 21.8f, 16f, 21.8f, fill ?: CREAM)
            }
            Glyph.FLOOD -> {
                inked(HOUSE, fill ?: CREAM)
                bare(12f, 10.6f, 12f, 13.2f, ink, 2.6f)
                stroke(FLOOD_WATER, fill ?: RAIN, 2.1f)
            }
            Glyph.FIRE -> {
                inked(FLAME, fill ?: CORAL)
                scope.drawPath(FLAME_CORE, if (fill == null) SUN else ink)
            }
            Glyph.WARNING -> {
                inked(TRIANGLE, fill ?: SUN)
                bare(12f, 9.3f, 12f, 13.6f, ink, 2.1f)
                scope.drawCircle(ink, 1.25f, Offset(12f, 17f))
            }
            Glyph.CLOCK -> {
                inked(circle(12f, 12f, 9f), CREAM)
                bare(12f, 12f, 12f, 6.8f, ink, 2f)
                bare(12f, 12f, 15.6f, 14.2f, ink, 2f)
            }
            Glyph.CALENDAR -> {
                inked(PAGE, CREAM)
                inked(PAGE_TOP, CORAL)
                line(8f, 3f, 8f, 6f, CREAM, 1.3f)
                line(16f, 3f, 16f, 6f, CREAM, 1.3f)
                for (y in listOf(13.4f, 17.2f)) for (x in listOf(8f, 12f, 16f)) {
                    scope.drawCircle(ink, 1.15f, Offset(x, y))
                }
            }
            Glyph.PIN -> {
                inked(PIN, fill ?: CORAL)
                inked(circle(12f, 9.6f, 2.5f), CREAM)
            }
            Glyph.LOCATE -> {
                for ((x, y) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                    line(12f + x * 7f, 12f + y * 7f, 12f + x * 10f, 12f + y * 10f, CREAM)
                }
                inked(circle(12f, 12f, 6.6f), CREAM)
                inked(circle(12f, 12f, 2.8f), CORAL)
            }
            Glyph.SEARCH -> {
                line(15.5f, 15.5f, 20.5f, 20.5f, CORAL, 2.8f)
                inked(circle(10f, 10f, 6.8f), CREAM)
                inked(circle(10f, 10f, 4.3f), RAIN)
            }
            Glyph.GEAR -> {
                inked(GEAR, GREY)
                scope.drawCircle(ink, 3f, Offset(12f, 12f))
            }
            Glyph.PALETTE -> {
                inked(PALETTE, WOOD)
                for ((color, spot) in listOf(
                    CORAL to Offset(7.4f, 11.6f), SUN to Offset(10f, 7.2f),
                    GREEN to Offset(15f, 7.4f), RAIN to Offset(9.4f, 16.4f),
                )) scope.drawCircle(color, 1.9f, spot)
            }
            Glyph.LANDSCAPE -> {
                inked(PEAK_BACK, DARK)
                inked(PEAK, GREEN)
                inked(PEAK_SNOW, CREAM)
            }
            Glyph.TEXT_SIZE -> stroke(LETTERS, CREAM, 1.9f)
            Glyph.RULER -> {
                inked(RULER, SUN)
                for (i in 0..3) {
                    val x = 6.6f + i * 3.6f
                    bare(x, 8f, x, if (i % 2 == 0) 11.6f else 10.4f, ink, 1.4f)
                }
            }
            Glyph.SYNC -> stroke(SYNC, RAIN, 2.2f)
            Glyph.UPDATE -> {
                inked(PHONE, CREAM)
                bare(12f, 6.8f, 12f, 14f, ink, 2f)
                bare(9f, 11.6f, 12f, 14.6f, ink, 2f)
                bare(15f, 11.6f, 12f, 14.6f, ink, 2f)
                bare(10.8f, 18.6f, 13.2f, 18.6f, ink, 1.4f)
            }
            Glyph.INFO -> {
                inked(circle(12f, 12f, 9f), RAIN)
                scope.drawCircle(ink, 1.35f, Offset(12f, 7.6f))
                bare(12f, 11.2f, 12f, 16.8f, ink, 2.3f)
            }
            Glyph.TRASH -> {
                inked(BIN, CREAM)
                line(4.5f, 6f, 19.5f, 6f, CREAM, 2.2f)
                line(10.5f, 3.4f, 13.5f, 3.4f, CREAM, 1.5f)
                bare(10f, 11f, 10f, 17f, ink, 1.4f)
                bare(14f, 11f, 14f, 17f, ink, 1.4f)
            }
            Glyph.CLOUD_OFF -> {
                scope.translate(0f, 3f) { inked(CLOUD, GREY) }
                line(4.5f, 3.5f, 19.5f, 21.5f, CORAL, 2f)
            }
            Glyph.HOURGLASS -> {
                inked(SAND, SUN)
                line(5.5f, 3.4f, 18.5f, 3.4f, CREAM, 2f)
                line(5.5f, 20.6f, 18.5f, 20.6f, CREAM, 2f)
            }
            Glyph.FULL_MOON -> inked(circle(12f, 12f, 8.5f), MOON)
            Glyph.NEW_MOON -> inked(circle(12f, 12f, 8.5f), DARK)
            Glyph.TREND_UP -> stroke(TREND_UP, SUN, 2.4f)
            Glyph.TREND_DOWN -> stroke(TREND_DOWN, SUN, 2.4f)
            Glyph.MENU -> for (y in listOf(5.8f, 12f, 18.2f)) line(4f, y, 20f, y, CREAM, 2.3f)
            Glyph.BACK -> stroke(ARROW, CREAM, 2.4f)
            Glyph.PLUS -> stroke(PLUS, fill ?: CREAM, 2.6f)
            Glyph.CHECK -> stroke(CHECK, SUN, 2.6f)
            Glyph.CHEVRON -> stroke(CHEVRON, CREAM, 2.2f)
            Glyph.COLLAPSE -> stroke(COLLAPSE, CREAM, 2.2f)
        }
    }

    /** Un trazo de tinta o de color, sin contorno. */
    private fun bare(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float) =
        scope.drawLine(color, Offset(x1, y1), Offset(x2, y2), width, ROUND)

    /** El brillo que da volumen a un color plano. */
    private fun mark(x1: Float, y1: Float, x2: Float, y2: Float) =
        bare(x1, y1, x2, y2, Color.White.copy(alpha = 0.75f), 1.6f)
}

private val CORAL = Color(0xFFEE8468)
private val WOOD = Color(0xFFE6BE8E)
private val GREEN = Color(0xFF8DBB6B)

/** Líneas que pasan por esos puntos: x, y, x, y… */
private fun Path.through(vararg points: Float, close: Boolean = false) {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    if (close) close()
}

private fun shape(vararg points: Float) = Path().apply { through(*points, close = true) }

private fun box(left: Float, top: Float, right: Float, bottom: Float, corner: Float) =
    Path().apply { addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(corner))) }

private val WIND = Path().apply {
    moveTo(3f, 9f)
    lineTo(13.5f, 9f)
    cubicTo(17.4f, 9f, 17.4f, 3.6f, 13.8f, 3.6f)
    cubicTo(12.4f, 3.6f, 11.5f, 4.4f, 11.3f, 5.4f)
    moveTo(3f, 13.4f)
    lineTo(18f, 13.4f)
    cubicTo(22f, 13.4f, 22f, 19f, 18.4f, 19f)
    cubicTo(17f, 19f, 16.1f, 18.2f, 15.9f, 17.2f)
    moveTo(5f, 17.8f)
    lineTo(10.5f, 17.8f)
    cubicTo(13f, 17.8f, 13f, 21.4f, 10.8f, 21.4f)
}

/** Una ola que rompe hacia la derecha. */
private val WAVE = Path().apply {
    moveTo(2f, 20.5f)
    cubicTo(2f, 10.5f, 7.5f, 4f, 14f, 4f)
    cubicTo(18.5f, 4f, 21.4f, 6.8f, 21.6f, 10.4f)
    cubicTo(19.6f, 8.6f, 16.4f, 8.8f, 15.6f, 11.4f)
    cubicTo(14.8f, 14.2f, 17.4f, 16.8f, 22f, 16.8f)
    lineTo(22f, 20.5f)
    close()
}

private val DROP = Path().apply {
    moveTo(12f, 2.5f)
    cubicTo(9.5f, 6f, 5.2f, 10.8f, 5.2f, 15f)
    cubicTo(5.2f, 18.8f, 8.2f, 21.6f, 12f, 21.6f)
    cubicTo(15.8f, 21.6f, 18.8f, 18.8f, 18.8f, 15f)
    cubicTo(18.8f, 10.8f, 14.5f, 6f, 12f, 2.5f)
    close()
}

private val FLAKE = Path().apply {
    for (i in 0 until 6) {
        val angle = Math.PI.toFloat() * (i / 3f + 0.5f)
        fun at(radius: Float, turn: Float = 0f) =
            Offset(12f + cos(angle + turn) * radius, 12f + sin(angle + turn) * radius)
        val fork = at(5.4f)
        moveTo(12f, 12f)
        at(9.6f).let { lineTo(it.x, it.y) }
        at(8.6f, 0.36f).let { moveTo(it.x, it.y) }
        lineTo(fork.x, fork.y)
        at(8.6f, -0.36f).let { lineTo(it.x, it.y) }
    }
}

private val HOUSE = shape(12f, 2.6f, 3.4f, 9.6f, 5.6f, 9.6f, 5.6f, 17f, 18.4f, 17f, 18.4f, 9.6f, 20.6f, 9.6f)

private val FLOOD_WATER = Path().apply {
    moveTo(2.6f, 19f)
    cubicTo(4.8f, 16.6f, 6.6f, 16.6f, 8.8f, 19f)
    cubicTo(11f, 21.4f, 13f, 21.4f, 15.2f, 19f)
    cubicTo(17.4f, 16.6f, 19.2f, 16.6f, 21.4f, 19f)
}

private val FLAME = Path().apply {
    moveTo(12.6f, 2f)
    cubicTo(13f, 6f, 19f, 8.6f, 19f, 14.6f)
    cubicTo(19f, 19f, 16f, 22f, 12f, 22f)
    cubicTo(8f, 22f, 5f, 19f, 5f, 14.8f)
    cubicTo(5f, 11.8f, 6.6f, 9.6f, 8f, 8f)
    cubicTo(8.3f, 9.6f, 8.9f, 10.6f, 9.8f, 11.2f)
    cubicTo(9.6f, 7.6f, 10.4f, 4.4f, 12.6f, 2f)
    close()
}

private val FLAME_CORE = Path().apply {
    moveTo(12.4f, 12.4f)
    cubicTo(13f, 14.4f, 15f, 15.2f, 15f, 17.4f)
    cubicTo(15f, 19.2f, 13.7f, 20.2f, 12f, 20.2f)
    cubicTo(10.3f, 20.2f, 9f, 19.2f, 9f, 17.4f)
    cubicTo(9f, 15.4f, 11.4f, 14.6f, 12.4f, 12.4f)
    close()
}

private val BOLT = shape(14f, 2.2f, 5f, 13.6f, 11f, 13.6f, 9.4f, 21.8f, 19f, 9.8f, 13f, 9.8f)

private val THERMOMETER = Path.combine(
    PathOperation.Union,
    box(9f, 2.4f, 15f, 17f, 3f),
    Path().apply { addOval(Rect(Offset(12f, 17f), 4.6f)) },
)

private val TRIANGLE = Path().apply {
    moveTo(10.3f, 4f)
    quadraticTo(12f, 1.4f, 13.7f, 4f)
    lineTo(21.8f, 18f)
    quadraticTo(22.8f, 20.8f, 20f, 21f)
    lineTo(4f, 21f)
    quadraticTo(1.2f, 20.8f, 2.2f, 18f)
    close()
}

private val PAGE = box(3.5f, 4.8f, 20.5f, 21f, 2.6f)
private val PAGE_TOP = Path.combine(
    PathOperation.Intersect, PAGE, shape(0f, 0f, 24f, 0f, 24f, 9.8f, 0f, 9.8f),
)

private val PIN = Path().apply {
    moveTo(12f, 21.4f)
    cubicTo(8.6f, 17.6f, 5.4f, 13.6f, 5.4f, 9.6f)
    cubicTo(5.4f, 5.8f, 8.3f, 3f, 12f, 3f)
    cubicTo(15.7f, 3f, 18.6f, 5.8f, 18.6f, 9.6f)
    cubicTo(18.6f, 13.6f, 15.4f, 17.6f, 12f, 21.4f)
    close()
}

private val GEAR = Path().apply {
    val turn = 2 * Math.PI.toFloat() / 8
    for (i in 0 until 8) {
        for ((offset, radius) in listOf(-0.30f to 7f, -0.18f to 9.8f, 0.18f to 9.8f, 0.30f to 7f)) {
            val angle = (i + offset) * turn
            val x = 12f + cos(angle) * radius
            val y = 12f + sin(angle) * radius
            if (i == 0 && offset == -0.30f) moveTo(x, y) else lineTo(x, y)
        }
    }
    close()
}

private val PALETTE = Path().apply {
    moveTo(12f, 3f)
    cubicTo(6.8f, 3f, 2.8f, 7f, 2.8f, 12f)
    cubicTo(2.8f, 17f, 6.8f, 21f, 12f, 21f)
    cubicTo(15f, 21f, 14.4f, 18.6f, 13.8f, 17.2f)
    cubicTo(13f, 15.2f, 14.4f, 14f, 16.4f, 14f)
    cubicTo(19.4f, 14f, 21.2f, 13.2f, 21.2f, 10.8f)
    cubicTo(21.2f, 6.2f, 17f, 3f, 12f, 3f)
    close()
}

private val PEAK_BACK = shape(9.5f, 20f, 16.5f, 8f, 22.5f, 20f)
private val PEAK = shape(1.8f, 20f, 9.4f, 5f, 17f, 20f)
private val PEAK_SNOW = shape(6.7f, 10.4f, 9.4f, 5f, 12.1f, 10.4f, 10.4f, 9.6f, 9.2f, 11.4f, 8f, 9.8f)

/** Una A grande y otra pequeña. */
private val LETTERS = Path().apply {
    through(1.8f, 19.5f, 6.9f, 4.5f, 12f, 19.5f)
    through(3.6f, 14.4f, 10.2f, 14.4f)
    through(16.4f, 19.5f, 19.4f, 11.8f, 22.4f, 19.5f)
    through(17.5f, 17f, 21.3f, 17f)
}

private val RULER = box(2.6f, 7.4f, 21.4f, 16.6f, 1.8f)

private val SYNC = Path().apply {
    moveTo(19.6f, 10f)
    cubicTo(18.2f, 3.4f, 9.4f, 2f, 5.6f, 7.4f)
    through(5f, 3.4f, 5.2f, 8f, 9.8f, 8f)
    moveTo(4.4f, 14f)
    cubicTo(5.8f, 20.6f, 14.6f, 22f, 18.4f, 16.6f)
    through(19f, 20.6f, 18.8f, 16f, 14.2f, 16f)
}

private val PHONE = box(5.6f, 2.2f, 18.4f, 21.8f, 2.8f)
private val BIN = shape(6f, 7f, 18f, 7f, 17f, 21f, 7f, 21f)
private val SAND = shape(6.6f, 4f, 17.4f, 4f, 13f, 12f, 17.4f, 20f, 6.6f, 20f, 11f, 12f)

private val TREND_UP = Path().apply {
    through(3f, 17f, 9f, 11f, 13f, 15f, 20.6f, 7.4f)
    through(15f, 7f, 21f, 7f, 21f, 13f)
}
private val TREND_DOWN = Path().apply {
    through(3f, 7f, 9f, 13f, 13f, 9f, 20.6f, 16.6f)
    through(15f, 17f, 21f, 17f, 21f, 11f)
}
private val ARROW = Path().apply {
    through(20f, 12f, 4.5f, 12f)
    through(11f, 5.5f, 4.5f, 12f, 11f, 18.5f)
}
private val PLUS = Path().apply {
    through(12f, 5f, 12f, 19f)
    through(5f, 12f, 19f, 12f)
}
private val CHECK = Path().apply { through(4.5f, 12.5f, 9.8f, 17.8f, 19.5f, 7f) }
private val CHEVRON = Path().apply { through(9.5f, 6.5f, 15f, 12f, 9.5f, 17.5f) }
private val COLLAPSE = Path().apply { through(6f, 15f, 12f, 9f, 18f, 15f) }
