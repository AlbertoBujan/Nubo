package com.nubo.nubo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nubo.nubo.ui.scene.SCENE_CHANGE_MILLIS
import com.nubo.nubo.ui.theme.LocalNuboStyle

/**
 * Tarjeta de la página: de cristal en el estilo clásico, de color plano con
 * contorno de tinta en el ilustrado.
 *
 * El cristal lleva un velo oscuro bajo el tinte claro para que **ocluya la
 * lluvia** que cae por detrás. En la app Flutter las tarjetas eran de un 5-10 %
 * de opacidad y las gotas se veían a través casi sin atenuar, con lo que parecía
 * que la lluvia pasaba por delante.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    /** Solo del cristal: en el ilustrado el contorno es siempre de tinta, o de [accent]. */
    borderColor: Color = Color.White.copy(alpha = 0.12f),
    tint: Color = Color.White.copy(alpha = 0.08f),
    /** Contorno de color, para lo que tiene que saltar a la vista. */
    accent: Color? = null,
    contentPadding: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = LocalNuboStyle.current
    val shape = RoundedCornerShape(cornerRadius)
    // Al anochecer el paisaje se funde, y la tarjeta va con él.
    val fill by animateColorAsState(
        if (accent != null) style.alertCard else style.card,
        tween(SCENE_CHANGE_MILLIS),
        label = "card",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .background(tint)
            .border(
                if (style.illustrated) CARD_INK_WIDTH else 1.dp,
                accent ?: if (style.illustrated) style.ink else borderColor,
                shape,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Contorno de tinta de un botón en el estilo ilustrado; en el clásico, nada. */
@Composable
internal fun Modifier.inkOutline(shape: Shape): Modifier {
    return inkStroke()?.let { border(it, shape) } ?: this
}

/**
 * Lo mismo para el parámetro `border` de un `Button`: por fuera rodearía también
 * su zona táctil, que es más alta que él.
 */
@Composable
internal fun inkStroke(): BorderStroke? = with(LocalNuboStyle.current) {
    if (illustrated) BorderStroke(CARD_INK_WIDTH, ink) else null
}

/** Contorno de las tarjetas ilustradas. */
internal val CARD_INK_WIDTH = 2.dp

/** Tinta a cada lado de una línea o de un punto dibujados sobre la tarjeta. */
internal val LINE_INK = 1.25.dp
