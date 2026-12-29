package com.nubo.nubo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nubo.nubo.R

/** Fondo de arranque, el de la ventana (`nubo_window_background`): hasta leer el disco no hay paisaje. */
val NuboBackground = Color(0xFF1A1A2E)

/** Los botones, interruptores y campos de Material, con la paleta del paisaje. */
private val NuboColors = with(NuboStyle.Default) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = listSelected,
        onPrimaryContainer = Color.White,
        secondary = rain,
        onSecondary = onAccent,
        secondaryContainer = listSelected,
        onSecondaryContainer = Color.White,
        background = NuboBackground,
        onBackground = Color.White,
        surface = sheet,
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = 0.75f),
        surfaceVariant = listIdle,
        surfaceContainerHighest = listIdle,
        outline = Color.White.copy(alpha = 0.5f),
        inverseSurface = Color(0xFFFFF1DC),
        inverseOnSurface = ink,
        inversePrimary = Color(0xFF1F6B80),
        error = alertRed,
        onError = ink,
    )
}

/**
 * Letra de la app: Nunito, redonda como los dibujos.
 *
 * Es un solo fichero variable. Android 7 no sabe variarlo y lo pintaría
 * finísimo, así que allí se queda la letra del sistema. El peso normal va un
 * punto más grueso, porque en claro sobre oscuro se ve flaco.
 */
@OptIn(ExperimentalTextApi::class)
val NuboFont: FontFamily = if (!HAS_NUNITO) {
    FontFamily.Default
} else {
    FontFamily(
        listOf(400 to 500, 500 to 550, 600 to 650, 700 to 700, 800 to 800).map { (weight, drawn) ->
            Font(
                R.font.nunito,
                FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(drawn)),
            )
        },
    )
}

private val NuboTypography = with(Typography()) {
    Typography(
        displayLarge = TextStyle(fontFamily = NuboFont, fontSize = 92.sp, fontWeight = FontWeight.Thin),
        displayMedium = displayMedium.copy(fontFamily = NuboFont),
        displaySmall = displaySmall.copy(fontFamily = NuboFont),
        headlineLarge = headlineLarge.copy(fontFamily = NuboFont),
        headlineMedium = TextStyle(fontFamily = NuboFont, fontSize = 30.sp, fontWeight = FontWeight.W500),
        headlineSmall = headlineSmall.copy(fontFamily = NuboFont, fontWeight = FontWeight.W700),
        titleLarge = titleLarge.copy(fontFamily = NuboFont),
        titleMedium = TextStyle(fontFamily = NuboFont, fontSize = 18.sp, fontWeight = FontWeight.W600),
        titleSmall = titleSmall.copy(fontFamily = NuboFont),
        bodyLarge = TextStyle(fontFamily = NuboFont, fontSize = 16.sp),
        bodyMedium = TextStyle(fontFamily = NuboFont, fontSize = 14.sp),
        bodySmall = TextStyle(fontFamily = NuboFont, fontSize = 12.sp),
        labelLarge = labelLarge.copy(fontFamily = NuboFont, fontWeight = FontWeight.W700),
        labelMedium = labelMedium.copy(fontFamily = NuboFont),
        labelSmall = labelSmall.copy(fontFamily = NuboFont),
    )
}

/**
 * Tema de la app.
 *
 * Nubo siempre va en oscuro: el contenido va en blanco sobre el paisaje, así que
 * un esquema claro no encajaría.
 */
@Composable
fun NuboTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNuboStyle provides NuboStyle.Default) {
        MaterialTheme(
            colorScheme = NuboColors,
            typography = NuboTypography,
            content = content,
        )
    }
}
