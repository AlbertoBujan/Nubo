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
            "61n" to SceneWeather.LIGHT_RAIN, "80" to SceneWeather.LIGHT_SHOWERS, "48" to SceneWeather.ICY_FOG,
            "57" to SceneWeather.FREEZING_DRIZZLE, "66" to SceneWeather.FREEZING_RAIN, "67n" to SceneWeather.FREEZING_RAIN, "63" to SceneWeather.RAIN,
            "81" to SceneWeather.SHOWERS, "65" to SceneWeather.HEAVY_RAIN,
            "82" to SceneWeather.HEAVY_SHOWERS, "71" to SceneWeather.LIGHT_SNOW,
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
    fun `calima, calor y escarcha salen solo cuando toca`() {
        fun air(weather: SceneWeather, temperature: Int?, dust: Double? = null, phase: SunPhase = SunPhase.DAY) =
            SceneAir.of(weather, phase, temperature, dust)

        assertEquals(SceneAir.NORMAL, air(SceneWeather.CLEAR, 20, 30.0))
        assertEquals(SceneAir.DUST, air(SceneWeather.CLEAR, 38, 150.0))
        assertEquals(SceneAir.DUST, air(SceneWeather.CLOUDY, 20, 150.0))
        assertEquals(SceneAir.HEAT, air(SceneWeather.PARTLY, 35))
        assertEquals(SceneAir.NORMAL, air(SceneWeather.CLEAR, 36, phase = SunPhase.NIGHT))
        assertEquals(SceneAir.FROST, air(SceneWeather.CLEAR, 0, phase = SunPhase.NIGHT))
        assertEquals(SceneAir.NORMAL, air(SceneWeather.CLOUDY, -5))
        // Con lluvia, nieve o niebla manda eso, y sin datos no se inventa nada.
        listOf(SceneWeather.RAIN, SceneWeather.SNOW, SceneWeather.FOG).forEach {
            assertEquals(SceneAir.NORMAL, air(it, -5, 300.0))
        }
        assertEquals(SceneAir.NORMAL, air(SceneWeather.CLEAR, null, null))
    }

    @Test
    fun `el viento fuerte cuenta por media o por rachas`() {
        assertTrue(isWindy(40, null))
        assertTrue(isWindy(25, 60))
        assertTrue(!isWindy(39, 59) && !isWindy(null, null))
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
        Zone("nombre", 55, 80, 160, 1f),
        Zone("temperatura", 106, 161, 62, 1f),
        Zone("cielo", 189, 211, 70, 0.9f),
        Zone("máxima y mínima", 215, 231, 60, 0.8f),
        Zone("respecto a ayer", 235, 251, 62, 0.8f),
    )

    private val busy = SceneLife(
        lights = 82, smoke = 3, beach = true, fishing = true,
    )

    /** Cada tiempo, más lo que el aire y el viento añaden a un cielo abierto. */
    private val skies = SceneWeather.entries.map { SceneSpec(weather = it) } +
        listOf(SceneWeather.CLEAR, SceneWeather.PARTLY).flatMap { weather ->
            SceneAir.entries.drop(1).map { SceneSpec(weather = weather, air = it) }
        } + SceneSpec(windy = true) + SceneSpec(weather = SceneWeather.RAIN, windy = true) +
        SceneSpec(windy = true, windToLeft = true) + SceneSpec(weather = SceneWeather.CLOUDY, air = SceneAir.DUST) +
        Season.entries.drop(1).map { SceneSpec(life = busy.copy(season = it)) } +
        SceneSpec(weather = SceneWeather.RAIN, life = busy)

    @Test
    fun `la cabecera se lee en todas las combinaciones`() {
        val worst = zones.associate { it.name to (99.0 to "") }.toMutableMap()
        // Móvil normal, letra al 130 % y la interfaz al máximo en un móvil estrecho.
        for ((widthDp, textScale) in listOf(411 to 1f, 411 to 1.3f, 360 to 1.15f, 248 to 1f)) {
            // Las cuatro fases en el móvil normal; en los demás, de día, que es
            // siempre el peor caso porque el fondo es más claro.
            val phases = if (widthDp == 411 && textScale == 1f) SunPhase.entries else listOf(SunPhase.DAY)
            for (terrain in Terrain.entries) for (settlement in Settlement.entries)
                for (phase in phases) for (sky in skies) {
                    val spec = sky.copy(landscape = Landscape(terrain, settlement), phase = phase)
                    val image = render(spec, widthDp, textScale)
                    for (zone in zones) {
                        val contrast = contrast(image, zone, textScale)
                        if (contrast < worst.getValue(zone.name).first) {
                            worst[zone.name] = contrast to "$widthDp dp, letra $textScale, $spec"
                        }
                    }
                }
        }
        println("PEOR CONTRASTE $worst")
        worst.forEach { (zone, value) -> assertTrue("$zone: $value", value.first >= MIN_CONTRAST) }
    }

    @Test
    fun `a las once ninguna poblacion se queda a oscuras`() {
        for ((widthDp, textScale) in listOf(411 to 1f, 360 to 1f, 248 to 1f, 248 to 1.3f)) for (terrain in Terrain.entries)
            for (settlement in Settlement.entries - Settlement.WILD) for (hour in listOf(23f, 23.9f)) {
                fun at(lights: Int) = render(
                    SceneSpec(Landscape(terrain, settlement), SunPhase.NIGHT, life = SceneLife(lights = lights)), widthDp, textScale,
                )
                // Una ventana entera mide unos 10 píxeles a esta escala.
                val lit = changed(at(lightsAt(hour, settlement)), at(0))
                assertTrue("$settlement, $terrain, $widthDp dp, letra $textScale, $hour h: $lit", lit >= 8)
            }
    }

    @Test
    fun `cada poblacion ocupa mas que la anterior`() {
        val sizes = Settlement.entries - Settlement.WILD
        for (terrain in Terrain.entries) {
            val built = sizes.map { size ->
                val spec = SceneSpec(Landscape(terrain, size))
                changed(render(spec, 411, 1f), render(spec, 411, 1f, buildings = false))
            }
            built.zipWithNext { smaller, bigger -> assertTrue("$terrain: $built", bigger > smaller * 1.05) }
        }
    }

    /** Cuántos píxeles cambian de un dibujo a otro. */
    private fun changed(a: Bitmap, b: Bitmap): Int {
        fun pixels(image: Bitmap) =
            IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
        val other = pixels(b)
        return pixels(a).withIndex().count { (i, pixel) -> pixel != other[i] }
    }

    @Test
    fun `el sol no estorba al texto en ningun momento del dia`() {
        val spec = SceneSpec(Landscape(Terrain.COAST, Settlement.TOWN))
        for (percent in 0..100 step 2) {
            val image = render(spec, 411, 1f, SkyPosition(sun = percent / 100f))
            for (zone in zones) {
                val contrast = contrast(image, zone, 1f)
                assertTrue("sol al $percent %, ${zone.name}: $contrast", contrast >= MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `de noche tampoco estorban la luna ni los fuegos`() {
        val spec = SceneSpec(Landscape(Terrain.COAST, Settlement.CITY), SunPhase.NIGHT, life = SceneLife(fireworks = true))
        for (percent in 0..100 step 4) {
            val image = render(spec, 411, 1f, SkyPosition(moon = percent / 100f), elapsed = percent * 0.37f)
            for (zone in zones) {
                val contrast = contrast(image, zone, 1f)
                assertTrue("luna al $percent %, ${zone.name}: $contrast", contrast >= MIN_CONTRAST)
            }
        }
    }

    @Test
    fun `la luna conserva su fase tambien con niebla`() {
        val landscape = Landscape(Terrain.COAST, Settlement.WILD)
        val spot = skySpot(SkyPosition().moon!!)
        for (weather in listOf(SceneWeather.CLEAR, SceneWeather.FOG)) {
            fun brightness(moon: SceneMoon, sideDp: Int): Double {
                val image = render(SceneSpec(landscape, SunPhase.NIGHT, weather, moon), 411, 1f)
                val pixel = image.getPixel(((411 * spot.x + sideDp) * SCALE).toInt(), (spot.y * SCALE).toInt())
                return luminance(listOf(pixel shr 16 and 255, pixel shr 8 and 255, pixel and 255).map { it / 255.0 })
            }
            val dark = brightness(SceneMoon.NEW, 0)
            assertTrue("$weather llena", brightness(SceneMoon.FULL, 0) > dark * 2)
            assertTrue("$weather creciente", brightness(SceneMoon.LIT_RIGHT, 14) > brightness(SceneMoon.LIT_RIGHT, -14) * 2)
            assertTrue("$weather menguante", brightness(SceneMoon.LIT_LEFT, -14) > brightness(SceneMoon.LIT_LEFT, 14) * 2)
        }
    }

    private fun render(
        spec: SceneSpec,
        widthDp: Int,
        textScale: Float,
        sky: SkyPosition = SkyPosition(),
        elapsed: Float = 2f,
        buildings: Boolean = true,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap((widthDp * SCALE).toInt(), (320 * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(Density(SCALE), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) {
            with(ScenePen(this, SceneLight(spec), size.width, size.height, 0f, HeaderText(textScale, textScale), sky = sky)) {
                drawSkyGradient()
                drawSky(elapsed)
                drawTerrain()
                if (buildings) drawBuildings()
                drawForeground(elapsed)
                drawParasols()
                drawHeatShimmer(elapsed)
                drawFrostSparkles(elapsed)
                if (spec.weather.isFog) drawFog(elapsed)
                drawWind(elapsed)
                if (spec.life.fireworks) drawFireworks(elapsed)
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
