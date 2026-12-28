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

/** Azul de marca de Nubo, heredado de la app Flutter. */
val NuboBlue = Color(0xFF1A73E8)

/** Fondo de arranque, antes de que se resuelva el gradiente del cielo. */
val NuboBackground = Color(0xFF1A1A2E)

private val ClassicColors = darkColorScheme(
    primary = NuboBlue,
    // Sin fijar los "on…", Material deriva tonos que sobre el azul de marca
    // quedan ilegibles (el texto de los botones salía granate).
    onPrimary = Color.White,
    secondary = Color(0xFF64B5F6),
    onSecondary = Color.White,
    background = NuboBackground,
    onBackground = Color.White,
    surface = Color(0xFF1E2A3A),
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.7f),
    surfaceVariant = Color(0xFF243447),
    error = Color(0xFFEF5350),
    onError = Color.White,
)

private val ClassicTypography = Typography(
    displayLarge = TextStyle(fontSize = 92.sp, fontWeight = FontWeight.Thin),
    headlineMedium = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.W500),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.W600),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
)

/** Los botones, interruptores y campos de Material, con la paleta del paisaje. */
private val IllustratedColors = with(NuboStyle.Illustrated) {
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
 * Letra del estilo ilustrado: Nunito, redonda como los dibujos.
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

private val IllustratedTypography = with(ClassicTypography) {
    Typography(
        displayLarge = displayLarge.copy(fontFamily = NuboFont),
        displayMedium = displayMedium.copy(fontFamily = NuboFont),
        displaySmall = displaySmall.copy(fontFamily = NuboFont),
        headlineLarge = headlineLarge.copy(fontFamily = NuboFont),
        headlineMedium = headlineMedium.copy(fontFamily = NuboFont),
        headlineSmall = headlineSmall.copy(fontFamily = NuboFont, fontWeight = FontWeight.W700),
        titleLarge = titleLarge.copy(fontFamily = NuboFont),
        titleMedium = titleMedium.copy(fontFamily = NuboFont),
        titleSmall = titleSmall.copy(fontFamily = NuboFont),
        bodyLarge = bodyLarge.copy(fontFamily = NuboFont),
        bodyMedium = bodyMedium.copy(fontFamily = NuboFont),
        bodySmall = bodySmall.copy(fontFamily = NuboFont),
        labelLarge = labelLarge.copy(fontFamily = NuboFont, fontWeight = FontWeight.W700),
        labelMedium = labelMedium.copy(fontFamily = NuboFont),
        labelSmall = labelSmall.copy(fontFamily = NuboFont),
    )
}

/**
 * Tema de la app.
 *
 * Nubo siempre va en oscuro: el fondo lo pinta un gradiente de cielo y el
 * contenido va en blanco sobre él, así que un esquema claro no encajaría.
 */
@Composable
fun NuboTheme(
    illustrated: Boolean,
    content: @Composable () -> Unit,
) {
    val style = if (illustrated) NuboStyle.Illustrated else NuboStyle.Classic
    CompositionLocalProvider(LocalNuboStyle provides style) {
        MaterialTheme(
            colorScheme = if (illustrated) IllustratedColors else ClassicColors,
            typography = if (illustrated) IllustratedTypography else ClassicTypography,
            content = content,
        )
    }
}
