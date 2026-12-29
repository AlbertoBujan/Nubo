package com.nubo.nubo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nubo.nubo.R
import com.nubo.nubo.ui.theme.LocalNuboStyle
import kotlin.math.abs

/**
 * Mínima y máxima de hoy en la cabecera, con la barra de las filas de días y un
 * punto en la temperatura de ahora.
 */
@Composable
internal fun DayRange(min: Int?, max: Int?, current: Int?, animateFrom: Any?, modifier: Modifier = Modifier) {
    val units = LocalUnits.current
    val style = LocalNuboStyle.current
    val header = style.header
    val lowest = min?.let(units::temperature)
    val highest = max?.let(units::temperature)
    val low = countUpTo(lowest, animateFrom)
    val high = countUpTo(highest, animateFrom)

    val none = stringResource(R.string.no_value)
    val spoken = stringResource(
        R.string.low_high,
        lowest?.let { "$it°" } ?: none,
        highest?.let { "$it°" } ?: none,
    )
    // Las dos columnas miden lo mismo para que la barra quede en el centro.
    val room = widestOf(
        listOf(lowest?.let { "$it°" } ?: none, highest?.let { "$it°" } ?: none),
        header.rangeSize.sp,
        header.smallWeight,
    )

    Row(
        modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun figure(value: Int?, align: TextAlign) = Text(
            value?.let { "$it°" } ?: none,
            color = Color.White.copy(alpha = header.rangeAlpha),
            fontSize = header.rangeSize.sp,
            fontWeight = header.smallWeight,
            textAlign = align,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(room),
        )

        figure(low, TextAlign.End)
        if (min != null && max != null) {
            val reveal = fillProgress(animateFrom)
            Box(Modifier.padding(horizontal = 7.dp).width(BAR_WIDTH), contentAlignment = Alignment.Center) {
                TemperatureRangeBar(
                    min = min,
                    max = max,
                    globalMin = min,
                    globalMax = max,
                    reveal = reveal,
                    height = 8.dp,
                    modifier = Modifier.width(BAR_WIDTH),
                )
                if (current != null) {
                    Canvas(Modifier.matchParentSize()) {
                        val radius = DOT_RADIUS.toPx()
                        val travel = size.width - 2 * radius
                        val center = Offset(radius + travel * rangePosition(current, min, max) * reveal, size.height / 2)
                        drawCircle(style.ink, radius + 1.5.dp.toPx(), center)
                        drawCircle(CREAM, radius, center)
                    }
                }
            }
        } else {
            Text(" · ", color = Color.White.copy(alpha = header.rangeAlpha), fontSize = header.rangeSize.sp)
        }
        figure(high, TextAlign.Start)
    }
}

/** Dónde cae [current] entre [min] y [max], de 0 a 1; fuera de ellas, en el extremo. */
internal fun rangePosition(current: Int, min: Int, max: Int): Float =
    if (max <= min) 0.5f else ((current - min).toFloat() / (max - min)).coerceIn(0f, 1f)

/**
 * La máxima de hoy frente a la de ayer, en °C en [maxTodayAndYesterday].
 *
 * Sin dato la línea se queda en blanco en vez de quitarse: el paisaje cuenta con
 * que la cabecera mide siempre lo mismo.
 */
@Composable
internal fun VersusYesterday(maxTodayAndYesterday: Pair<Int, Int>?, modifier: Modifier = Modifier) {
    val header = LocalNuboStyle.current.header
    val units = LocalUnits.current
    val text = maxTodayAndYesterday?.let { (today, yesterday) ->
        // Se resta lo que se ve en pantalla, para que la cuenta cuadre también en °F.
        val change = units.temperature(today) - units.temperature(yesterday)
        when {
            isSimilar(today, yesterday) -> stringResource(R.string.similar_to_yesterday)
            change > 0 -> stringResource(R.string.warmer_than_yesterday, change)
            else -> stringResource(R.string.cooler_than_yesterday, -change)
        }
    }
    Text(
        text.orEmpty(),
        color = Color.White.copy(alpha = header.rangeAlpha),
        fontSize = header.rangeSize.sp,
        fontWeight = header.smallWeight,
        maxLines = 1,
        modifier = modifier,
    )
}

/** Un grado, en °C, no se nota y cabe en el redondeo. */
internal fun isSimilar(today: Int, yesterday: Int): Boolean = abs(today - yesterday) <= 1

private val BAR_WIDTH = 56.dp
private val DOT_RADIUS = 5.dp
