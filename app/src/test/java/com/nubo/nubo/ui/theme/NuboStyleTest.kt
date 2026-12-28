package com.nubo.nubo.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.weather.AirQualityBand
import com.nubo.nubo.domain.weather.SunPhase
import com.nubo.nubo.domain.weather.UvBand
import com.nubo.nubo.ui.components.toColor
import com.nubo.nubo.ui.scene.SceneAir
import com.nubo.nubo.ui.scene.SceneSpec
import com.nubo.nubo.ui.scene.SceneWeather
import com.nubo.nubo.ui.weather.WeatherUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NuboStyleTest {

    private val lights = SunPhase.entries.flatMap { phase ->
        SceneWeather.entries.map { SceneSpec(phase = phase, weather = it) } +
            SceneAir.entries.map { SceneSpec(phase = phase, air = it) }
    }

    @Test
    fun `las tarjetas se leen con cualquier luz`() {
        for (spec in lights) {
            val style = NuboStyle.Illustrated.litBy(spec)
            // La de hoy lleva encima un 12 % de blanco: es la más clara.
            val today = Color.White.copy(alpha = 0.12f).compositeOver(style.card)
            assertContrast("texto, $spec", Color.White, today, 4.5)
            assertContrast("lluvia, $spec", style.rain, today, 3.0)
            val scales = AirQualityBand.entries.map { it.toColor() } +
                UvBand.entries.map { it.toColor() } + Color(0xFFEF5350)
            for (color in scales) assertContrast("escala, $spec", style.onCard(color), today, 3.0)
            for (level in AlertLevel.entries) {
                val color = style.alertColor(level)
                assertContrast("$level en una hora, $spec", color, style.card, 3.0)
                val alert = color.copy(alpha = 0.12f).compositeOver(style.alertCard)
                assertContrast("$level en su tarjeta, $spec", color, alert, 3.0)
            }
        }
    }

    @Test
    fun `el cajon, las hojas y los botones se leen`() = with(NuboStyle.Illustrated) {
        for (back in listOf(drawer, sheet, listIdle, listSelected)) {
            assertContrast("texto", Color.White, back, 4.5)
        }
        for (back in listOf(drawer, sheet)) assertContrast("acento", accent, back, 4.5)
        assertContrast("boton", onAccent, accent, 4.5)
    }

    @Test
    fun `de noche la tarjeta se apaga y sigue siendo opaca`() {
        fun card(phase: SunPhase) = NuboStyle.Illustrated.litBy(SceneSpec(phase = phase)).card
        assertTrue(card(SunPhase.NIGHT).luminance() < card(SunPhase.DAY).luminance() / 2)
        assertEquals(1f, card(SunPhase.NIGHT).alpha, 0f)
    }

    @Test
    fun `el clasico no cambia con la luz`() {
        for (spec in lights) assertEquals(NuboStyle.Classic, NuboStyle.Classic.litBy(spec))
        val red = UvBand.VERY_HIGH.toColor()
        assertEquals(red, NuboStyle.Classic.onCard(red))
    }

    @Test
    fun `hasta leer los ajustes se pinta el clasico`() {
        assertFalse(WeatherUiState(isInitialized = false, illustratedBackground = true).illustrated)
        assertTrue(WeatherUiState(isInitialized = true, illustratedBackground = true).illustrated)
        assertFalse(WeatherUiState(isInitialized = true, illustratedBackground = false).illustrated)
    }

    private fun assertContrast(what: String, text: Color, back: Color, minimum: Double) {
        val (dark, light) = listOf(text.luminance(), back.luminance()).sorted()
        val contrast = (light + 0.05) / (dark + 0.05)
        assertTrue("$what: $contrast", contrast >= minimum)
    }
}
