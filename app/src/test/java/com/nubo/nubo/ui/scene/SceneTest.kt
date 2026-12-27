package com.nubo.nubo.ui.scene

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nubo.nubo.domain.astro.MoonPhase
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow
import kotlin.math.sin

class SceneWeatherTest {

    @Test
    fun `cada codigo lleva a su tiempo, tambien de noche`() {
        mapOf(
            null to SceneWeather.CLEAR, "abc" to SceneWeather.CLEAR,
            "0" to SceneWeather.CLEAR, "1n" to SceneWeather.CLEAR, "2" to SceneWeather.PARTLY,
            "3" to SceneWeather.CLOUDY, "45" to SceneWeather.FOG, "51" to SceneWeather.DRIZZLE,
            "61n" to SceneWeather.LIGHT_RAIN, "80" to SceneWeather.LIGHT_RAIN, "63" to SceneWeather.RAIN,
            "81" to SceneWeather.RAIN, "65" to SceneWeather.HEAVY_RAIN,
            "82" to SceneWeather.HEAVY_RAIN, "71" to SceneWeather.LIGHT_SNOW,
            "77" to SceneWeather.LIGHT_SNOW, "85" to SceneWeather.LIGHT_SNOW, "73" to SceneWeather.SNOW,
            "75" to SceneWeather.HEAVY_SNOW, "86" to SceneWeather.HEAVY_SNOW,
            "95" to SceneWeather.THUNDER, "96" to SceneWeather.HAIL, "99n" to SceneWeather.HAIL,
        ).forEach { (code, weather) -> assertEquals("$code", weather, SceneWeather.fromSkyCode(code)) }
    }

    @Test
    fun `a mas intensidad cae mas, y la nieve cae despacio`() {
        val rain = listOf(Fall.DRIZZLE, Fall.LIGHT_RAIN, Fall.RAIN, Fall.HEAVY_RAIN)
        val snow = listOf(Fall.LIGHT_SNOW, Fall.SNOW, Fall.HEAVY_SNOW)
        for (scale in listOf(rain, snow)) scale.zipWithNext { weaker, stronger ->
            assertTrue("$weaker y $stronger", weaker.count < stronger.count && weaker.speed < stronger.speed)
        }
        assertTrue(Fall.HEAVY_SNOW.speed < Fall.DRIZZLE.speed)
    }

    @Test
    fun `las ocho fases de la luna quedan en cuatro`() {
        fun seen(southern: Boolean) = MoonPhase.entries.map { SceneMoon.of(it, southern) }
        val north = listOf(SceneMoon.NEW) + List(3) { SceneMoon.LIT_RIGHT } +
            SceneMoon.FULL + List(3) { SceneMoon.LIT_LEFT }
        assertEquals(north, seen(southern = false))
        // Desde el hemisferio sur la creciente se ilumina por la izquierda.
        assertEquals(SceneMoon.LIT_LEFT, SceneMoon.of(MoonPhase.FIRST_QUARTER, southernSky = true))
        assertEquals(SceneMoon.LIT_RIGHT, SceneMoon.of(MoonPhase.LAST_QUARTER, southernSky = true))
    }

    @Test
    fun `el viento del oeste empuja la lluvia a la derecha`() {
        assertTrue(windSlant(40, 270) > 0f)
        assertTrue(windSlant(40, 90) < 0f)
        assertEquals(0f, windSlant(40, null), 0f)
    }

    @Test
    fun `el reloj da la vuelta sin saltos`() {
        assertEquals(sin(cycleAngle(0f, 14)), sin(cycleAngle(SCENE_CYCLE_SECONDS, 14)), 1e-3f)
    }
}

/**
 * El texto de la cabecera es blanco: ninguna combinación de paisaje, hora y
 * tiempo puede dejarlo ilegible. Se dibuja cada escena y se mide el fondo donde
 * va cada texto.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneContrastTest {

    /** Franja en dp bajo la barra de estado, media anchura en dp y opacidad del texto. */
    private class Zone(val name: String, val top: Int, val bottom: Int, val half: Int, val alpha: Float)

    private val zones = listOf(
        Zone("nombre", 58, 88, 160, 1f),
        Zone("temperatura", 108, 174, 62, 1f),
        Zone("cielo", 193, 214, 45, 0.75f),
        Zone("máxima y mínima", 219, 235, 60, 0.6f),
    )

    @Test
    fun `la cabecera se lee en todas las combinaciones`() {
        val worst = zones.associate { it.name to (99.0 to "") }.toMutableMap()
        // Móvil normal, letra al 130 % y la interfaz al máximo en un móvil estrecho.
        for ((widthDp, textScale) in listOf(411 to 1f, 411 to 1.3f, 360 to 1.15f, 248 to 1f))
        for (terrain in Terrain.entries) for (settlement in Settlement.entries)
            for (phase in SunPhase.entries) for (weather in SceneWeather.entries) {
                val spec = SceneSpec(Landscape(terrain, settlement), phase, weather)
                val image = render(spec, widthDp, textScale)
                for (zone in zones) {
                    val contrast = contrast(image, zone, textScale)
                    if (contrast < worst.getValue(zone.name).first) {
                        worst[zone.name] = contrast to "$widthDp dp, letra $textScale, $spec"
                    }
                }
            }
        println("PEOR CONTRASTE $worst")
        worst.forEach { (zone, value) -> assertTrue("$zone: $value", value.first >= MIN_CONTRAST) }
    }

    private fun render(spec: SceneSpec, widthDp: Int, textScale: Float): Bitmap {
        val bitmap = Bitmap.createBitmap((widthDp * SCALE).toInt(), (320 * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(Density(SCALE), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) {
            with(ScenePen(this, SceneLight(spec), size.width, size.height, 0f, HeaderText(textScale, textScale))) {
                drawSkyGradient()
                drawSky(2f)
                drawTerrain()
                drawBuildings()
                drawForeground(2f)
                if (spec.weather == SceneWeather.FOG) drawFog(2f)
            }
        }
        return bitmap
    }

    /** Contraste medio, según la fórmula de WCAG. */
    private fun contrast(image: Bitmap, zone: Zone, textScale: Float): Double {
        // La barra no crece con la letra; lo de debajo, sí.
        fun row(dp: Int) = ((BAR_DP + (dp - BAR_DP) * textScale) * SCALE).toInt()
        val center = image.width / 2
        val half = (zone.half * textScale * SCALE).toInt().coerceAtMost(center - 1)
        val values = buildList {
            for (y in row(zone.top)..row(zone.bottom) step 2)
                for (x in center - half..center + half step 3) {
                    val pixel = image.getPixel(x, y)
                    val back = listOf(pixel shr 16 and 255, pixel shr 8 and 255, pixel and 255).map { it / 255.0 }
                    val text = back.map { zone.alpha + (1 - zone.alpha) * it }
                    add((luminance(text) + 0.05) / (luminance(back) + 0.05))
                }
        }
        return values.average()
    }

    private fun luminance(rgb: List<Double>): Double {
        val (r, g, b) = rgb.map { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private companion object {
        const val BAR_DP = 48
        const val SCALE = 0.5f
        const val MIN_CONTRAST = 3.0
    }
}
