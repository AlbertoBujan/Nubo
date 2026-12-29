package com.nubo.nubo.ui.theme

import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.ui.scene.INK
import com.nubo.nubo.ui.scene.SceneLight
import com.nubo.nubo.ui.scene.SceneSpec

/**
 * Colores y letra de la app, aparte del fondo: tinta y color plano, como el paisaje.
 *
 * Cada página lo lleva con la luz de su ciudad; ver [litBy].
 */
@Immutable
data class NuboStyle(
    /** Relleno de las tarjetas de la página. */
    val card: Color,
    /** Contorno de las tarjetas y de lo que se dibuja en ellas. */
    val ink: Color,
    /** Lo que está elegido o se puede pulsar. */
    val accent: Color,
    val onAccent: Color,
    /** Probabilidad de lluvia. */
    val rain: Color,
    val drawer: Color,
    /** Hojas inferiores y diálogos. */
    val sheet: Color,
    /** Tarjetas del cajón. Opacas: detrás asoma el rojo de borrar. */
    val listIdle: Color,
    val listSelected: Color,
    val alertRed: Color,
    val alertOrange: Color,
    val alertYellow: Color,
    /** Grosor de las cifras sueltas grandes. */
    val figureWeight: FontWeight,
    val header: HeaderStyle,
) {
    fun alertColor(level: AlertLevel): Color = when (level) {
        AlertLevel.RED -> alertRed
        AlertLevel.ORANGE -> alertOrange
        AlertLevel.YELLOW -> alertYellow
    }

    /** Fondo de un aviso: más oscuro, para que destaque el color de su nivel. */
    val alertCard: Color get() = lerp(card, ink, 0.5f)

    /**
     * Un color de escala (viento, aire, UV) que se lee sobre las tarjetas.
     *
     * Lo aclara solo lo que falte, así que los que ya se leen no cambian.
     */
    fun onCard(color: Color): Color {
        // La de hoy es la más clara: lleva encima un 12 % de blanco.
        val back = Color.White.copy(alpha = 0.12f).compositeOver(card).luminance()
        val needed = MIN_CONTRAST * (back + 0.05f) - 0.05f
        return (0..20).firstNotNullOfOrNull { step ->
            lerp(color, Color.White, step / 20f).takeIf { it.luminance() >= needed }
        } ?: Color.White
    }

    /** El mismo estilo con la luz de una escena: de noche las tarjetas también se apagan. */
    fun litBy(spec: SceneSpec): NuboStyle {
        val light = SceneLight(spec)
        return copy(card = lerp(light.tint(card), card, KEPT_COLOR), ink = light.ink)
    }

    companion object {
        /** Lo que una tarjeta conserva de su color de día: del todo a oscuras se perdería. */
        private const val KEPT_COLOR = 0.15f

        private const val MIN_CONTRAST = 3.1f

        val Default = NuboStyle(
            card = Color(0xFF35586C),
            ink = INK,
            accent = Color(0xFFF6C65B),
            onAccent = INK,
            rain = Color(0xFF9AD4F0),
            drawer = Color(0xFF243A4E),
            sheet = Color(0xFF2B4459),
            listIdle = Color(0xFF35586C),
            listSelected = Color(0xFF4A7587),
            // Los mismos tonos aclarados: el rojo de AEMET no se lee sobre la pizarra.
            alertRed = Color(0xFFF7857A),
            alertOrange = Color(0xFFF9A04A),
            alertYellow = Color(0xFFF9DC6B),
            figureWeight = FontWeight.W700,
            header = HeaderStyle(
                // Nunito es más alta de línea que Roboto, la de Android 7: con
                // estos cuerpos la cabecera mide lo mismo con cualquiera de las
                // dos y el texto no cae sobre el prado.
                nameSize = if (HAS_NUNITO) 28 else 30, nameWeight = FontWeight.W800,
                temperatureSize = if (HAS_NUNITO) 72 else 92, temperatureWeight = FontWeight.W700,
                skySize = if (HAS_NUNITO) 21 else 22, skyAlpha = 0.9f,
                rangeSize = 15, rangeAlpha = 0.8f,
                smallWeight = FontWeight.W600,
            ),
        )
    }
}

/** Android 7 no sabe variar una fuente, y Nunito es un solo fichero variable. */
internal val HAS_NUNITO = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

/** Los textos de la cabecera; los tamaños, en sp. [rangeSize] es el de las dos últimas líneas. */
@Immutable
data class HeaderStyle(
    val nameSize: Int,
    val nameWeight: FontWeight,
    val temperatureSize: Int,
    val temperatureWeight: FontWeight,
    val skySize: Int,
    val skyAlpha: Float,
    val rangeSize: Int,
    val rangeAlpha: Float,
    val smallWeight: FontWeight,
) {
    val sizes: List<Int> get() = listOf(nameSize, temperatureSize, skySize, rangeSize, rangeSize)
}

/** Estático porque cambia con la luz, y entonces cambia todo. */
val LocalNuboStyle = staticCompositionLocalOf { NuboStyle.Default }
