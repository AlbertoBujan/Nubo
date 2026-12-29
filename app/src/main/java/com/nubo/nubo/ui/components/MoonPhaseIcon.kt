package com.nubo.nubo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nubo.nubo.ui.theme.LocalNuboStyle
import kotlin.math.abs
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation

/**
 * La luna tal y como se ve ahora mismo: el disco entero apagado y encima la
 * parte iluminada.
 *
 * Es el único icono de la app que se dibuja a partir del dato en vez de
 * elegirse de una tabla, y la razón es que el icono de Material era siempre el
 * mismo creciente: con luna llena enseñaba un cuarto igualmente, y encima
 * abierto hacia el lado contrario al que se ve desde el hemisferio norte.
 *
 * La parte iluminada se arma como **un solo camino** y se pinta de una vez:
 * la mitad del disco que da la luz, y de ahí se resta la elipse del terminador
 * si es creciente —lo que deja la hoz— o se le suma si es convexa, que la
 * desborda hacia el lado oscuro. En la mitad exacta la elipse no tiene ancho y
 * queda el medio disco limpio.
 */
@Composable
fun MoonPhaseIcon(
    /** Fracción del disco iluminada, 0..1. */
    illumination: Double,
    /** Creciendo hacia la llena; si no, menguando. */
    waxing: Boolean,
    /**
     * Desde el hemisferio sur la luna se ve al revés: el creciente abre hacia
     * el otro lado. La app enseña ciudades de todo el mundo, así que el lado
     * iluminado no puede darse por sabido.
     */
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    val style = LocalNuboStyle.current
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val centre = Offset(size.width / 2f, size.height / 2f)
        val lit = illumination.coerceIn(0.0, 1.0).toFloat()

        fun outline() {
            drawCircle(style.ink, radius, centre, style = Stroke(1.5.dp.toPx()))
        }

        drawCircle(DARK, radius, centre)

        if (lit <= 0.01f) {
            outline()
            return@Canvas
        }
        if (lit >= 0.99f) {
            drawCircle(MOON, radius, centre)
            outline()
            return@Canvas
        }

        // Con la luna creciendo, la luz viene por la derecha; menguando, por la
        // izquierda. Al otro lado del ecuador, al revés.
        val litOnRight = waxing != mirrored
        val disc = Rect(centre.x - radius, centre.y - radius, centre.x + radius, centre.y + radius)

        val half = Path().apply {
            moveTo(centre.x, centre.y - radius)
            arcTo(disc, -90f, if (litOnRight) 180f else -180f, false)
            close()
        }

        val terminator = radius * abs(1f - 2f * lit)
        val ellipse = Path().apply {
            addOval(
                Rect(
                    centre.x - terminator,
                    centre.y - radius,
                    centre.x + terminator,
                    centre.y + radius,
                ),
            )
        }

        val shape = Path()
        shape.op(
            half,
            ellipse,
            if (lit < 0.5f) PathOperation.Difference else PathOperation.Union,
        )

        drawPath(shape, MOON)
        outline()
    }
}
