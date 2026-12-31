package com.nubo.nubo.ui.scene

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nubo.nubo.domain.astro.MoonPhase
import com.nubo.nubo.domain.landscape.Region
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
import kotlin.math.abs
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
        Rain.entries.zipWithNext { weaker, stronger ->
            assertTrue("$weaker y $stronger", weaker.drops < stronger.drops && weaker.speed < stronger.speed)
        }
        Snow.entries.zipWithNext { weaker, stronger ->
            assertTrue("$weaker y $stronger", weaker.flakes < stronger.flakes && weaker.speed < stronger.speed)
        }
        assertTrue(Snow.HEAVY.speed < Rain.DRIZZLE.speed)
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
        SceneSpec(weather = SceneWeather.RAIN, life = busy) +
        // Con el arcoíris al otro lado.
        SceneSpec(weather = SceneWeather.LIGHT_SHOWERS, lightOnRight = false)

    @Test
    fun `la cabecera se lee a cualquier hora`() = assertReadable(listOf(411 to 1f), SunPhase.entries)

    /**
     * Letra al 130 % y la interfaz al máximo en un móvil estrecho. Solo de día, que es
     * siempre el peor caso porque el fondo es más claro.
     */
    @Test
    fun `la cabecera se lee con letra grande y en pantallas estrechas`() =
        assertReadable(listOf(411 to 1.3f, 360 to 1.15f, 248 to 1f), listOf(SunPhase.DAY))

    @Test
    fun `la cabecera se lee con cualquier costa y sierra`() {
        val cities = (1..400).map { SceneSpec(decor = it) }
        val coasts = COASTS.map { coast -> cities.first { coastOf(it) === coast }.decor }
        // Cada sierra, del derecho y del revés.
        val sierras = cities.distinctBy { spec -> sierraOf(spec).peaks.map { it.x to it.height } }.map { it.decor }
        assertEquals(2 * SIERRAS.size, sierras.size)
        val places = coasts.map { Terrain.COAST to it } + sierras.map { Terrain.MOUNTAIN to it }
        for ((widthDp, textScale) in listOf(411 to 1f, 360 to 1.15f)) for ((terrain, city) in places) for (sky in skies) {
            // Sin casas es cuando más se ve el fondo.
            val spec = sky.copy(landscape = Landscape(terrain, Settlement.WILD), phase = SunPhase.DAY, decor = city)
            val image = render(spec, widthDp, textScale)
            for (zone in zones) {
                val contrast = contrast(image, zone, textScale)
                assertTrue("${zone.name}: $contrast, $widthDp dp, $spec", contrast >= MIN_CONTRAST)
            }
        }
    }

    private fun assertReadable(screens: List<Pair<Int, Float>>, phases: List<SunPhase>) {
        val worst = zones.associate { it.name to (99.0 to "") }.toMutableMap()
        var city = 0
        for ((widthDp, textScale) in screens) {
            for (terrain in Terrain.entries) for (settlement in Settlement.entries)
                for (phase in phases) for (sky in skies) {
                    // Cada escena, de una ciudad distinta: los edificios también se van turnando.
                    val region = Region.entries[++city % Region.entries.size]
                    val spec = sky.copy(landscape = Landscape(terrain, settlement), phase = phase, decor = city, region = region)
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
        for ((widthDp, textScale) in listOf(411 to 1f, 360 to 1f, 248 to 1f, 248 to 1.3f, 248 to 1.5f)) for (terrain in Terrain.entries)
            for (settlement in Settlement.entries - Settlement.WILD) for (hour in listOf(23f, 23.9f)) {
                fun at(lights: Int) = render(
                    SceneSpec(Landscape(terrain, settlement), SunPhase.NIGHT, life = SceneLife(lights = lights)), widthDp, textScale,
                )
                // Una ventana de las casas dibujadas son 6 píxeles a esta escala.
                val lit = changed(at(lightsAt(hour, settlement)), at(0))
                assertTrue("$settlement, $terrain, $widthDp dp, letra $textScale, $hour h: $lit", lit >= 5)
            }
    }

    @Test
    fun `cada poblacion ocupa mas que la anterior`() {
        val sizes = Settlement.entries - Settlement.WILD
        for (terrain in Terrain.entries) for (region in Region.entries) {
            // La media de unas cuantas ciudades: a una sola le pueden tocar los más bajos.
            val built = sizes.map { size ->
                (1..8).map { city ->
                    val spec = SceneSpec(Landscape(terrain, size), decor = city, region = region)
                    changed(render(spec, 411, 1f), render(spec, 411, 1f, buildings = false))
                }.average()
            }
            built.zipWithNext { smaller, bigger -> assertTrue("$terrain, $region: $built", bigger > smaller * 1.05) }
        }
    }

    @Test
    fun `el pueblo pequeno conserva una casa a cada lado aunque no quepa mas`() {
        val spec = SceneSpec(Landscape(Terrain.INLAND, Settlement.VILLAGE))
        val built = render(spec, 248, 1.3f)
        val empty = render(spec, 248, 1.3f, buildings = false)
        val half = built.width / 2
        for (from in listOf(0, half)) {
            fun side(image: Bitmap) = Bitmap.createBitmap(image, from, 0, half, image.height)
            assertTrue("lado que empieza en $from", changed(side(built), side(empty)) > 100)
        }
    }

    @Test
    fun `cada ciudad lleva siempre los mismos adornos, y otra ciudad, otros`() {
        for (settlement in Settlement.entries - Settlement.WILD) {
            fun city(decor: Int) = render(SceneSpec(Landscape(Terrain.INLAND, settlement), decor = decor), 411, 1f)
            assertEquals("$settlement", 0, changed(city(5), city(5)))
            assertTrue("$settlement", (6..9).any { changed(city(5), city(it)) > 0 })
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
    fun `el mar revuelto no estorba al texto`() {
        for (phase in SunPhase.entries) for (settlement in listOf(Settlement.WILD, Settlement.CITY)) {
            for (moment in 0..8) {
                // Cada momento, en una costa distinta.
                val spec = SceneSpec(Landscape(Terrain.COAST, settlement), phase, roughSea = true, decor = moment)
                val image = render(spec, 411, 1f, elapsed = moment * 1.7f)
                for (zone in zones) {
                    val contrast = contrast(image, zone, 1f)
                    assertTrue("$phase $settlement ${zone.name}: $contrast", contrast >= MIN_CONTRAST)
                }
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

    @Test
    fun `lo que cae sale de las nubes y se queda en el suelo`() {
        for (weather in SceneWeather.entries.filter { it.isFalling })
            for (terrain in Terrain.entries) for (slant in listOf(-0.5f, 0f, 0.5f)) {
                val case = "$weather, $terrain, viento $slant"
                val wet = (0 until 20).flatMap { rainPixels(weather, terrain, slant, elapsed = it * 0.37f) }
                assertTrue("$case: no cae nada", wet.isNotEmpty())
                // Entre dos bolas la panza sube hasta unos 25 dp de la barra; junto al claro asoma además el costado.
                val highest = if (weather.isShower) 5 else 15
                assertTrue("$case: sale a ${wet.minOf { it.second }} dp", wet.minOf { it.second } >= highest)
                assertTrue("$case: llega a ${wet.maxOf { it.second }} dp", wet.maxOf { it.second } <= SCENE_HORIZON_DP + 30)
            }
    }

    @Test
    fun `llueve tambien de las nubes oscuras de delante`() {
        // Entre las dos panzas solo puede haber gotas de las de delante.
        fun high(layer: FallLayer) = (0 until 20)
            .flatMap { rainPixels(SceneWeather.HEAVY_RAIN, Terrain.COAST, 0f, it * 0.37f, listOf(layer)) }
            .count { it.second < 65 }
        FallLayer.entries.forEach { assertEquals("$it", it.fromFront, high(it) > 100) }
    }

    @Test
    fun `con viento llueve igual en los dos bordes`() {
        for (slant in listOf(-0.5f, -0.2f, 0f, 0.2f, 0.5f)) {
            val wet = (0 until 40).flatMap { rainPixels(SceneWeather.HEAVY_RAIN, Terrain.INLAND, slant, it * 0.37f) }
                .filter { it.second in 120..190 }
            val left = wet.count { it.first < 40 }
            val right = wet.count { it.first >= 411 - 40 }
            val typical = wet.size * 40 / 411
            assertTrue("viento $slant: $left y $right, lo normal es $typical", minOf(left, right) > typical * 0.6)
        }
    }

    @Test
    fun `en el claro de los chubascos no llueve`() {
        val wet = (0 until 20).flatMap { rainPixels(SceneWeather.HEAVY_SHOWERS, Terrain.COAST, 0f, it * 0.37f) }
        assertTrue("${wet.maxOf { it.first }}", wet.maxOf { it.first } < 411 * 0.8f)
    }

    @Test
    fun `en los chubascos con viento cada gota nace dentro de una nube`() {
        for (front in listOf(true, false)) for (lightOnRight in listOf(true, false)) for (slant in listOf(-0.6f, -0.4f, -0.2f, 0f, 0.2f, 0.4f, 0.6f)) {
            val spec = SceneSpec(weather = SceneWeather.SHOWERS, lightOnRight = lightOnRight)
            val bitmap = Bitmap.createBitmap(411, 900, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(411f, 900f)) {
                with(ScenePen(this, SceneLight(spec), 411f, 900f, 0f, slant = slant)) {
                    val y = SCENE_HORIZON_DP + 15f
                    val born = (0..410).mapNotNull { x -> fallTopFor(x.toFloat(), y, front)?.let { x - slant * (y - it) to it } }
                    assertTrue("claro a la derecha $lightOnRight, viento $slant: ${born.size}", born.size > 120)
                    for ((x, top) in born) {
                        // Fuera de la pantalla no se ve de dónde sale.
                        if (x !in 0f..411f) continue
                        val base = cloudBaseAt(x, front)
                        assertTrue(
                            "claro a la derecha $lightOnRight, viento $slant: nace en $x, $top y la nube acaba en $base",
                            base != null && top <= base + 6f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `lo que cae no salta cuando el reloj vuelve a cero`() {
        for (weather in listOf(SceneWeather.HEAVY_RAIN, SceneWeather.HEAVY_SNOW, SceneWeather.HAIL)) {
            fun at(elapsed: Float) = rainPixels(weather, Terrain.INLAND, 0.2f, elapsed).toSet()
            val start = at(0f)
            val end = at(SCENE_CYCLE_SECONDS)
            assertTrue("$weather", (start - end).size + (end - start).size < start.size / 20)
        }
    }

    @Test
    fun `el granizo bota dos veces y se queda quieto`() {
        assertEquals(0f, hailHop(0f), 0f)
        assertEquals(1f, hailHop(0.15f), 1e-3f)
        assertTrue(hailHop(0.4f) in 0.2f..0.5f)
        assertEquals(0f, hailHop(0.7f), 0f)
    }

    @Test
    fun `el rayo baja de una nube a los lados y el destello se queda en el cielo`() {
        for (terrain in Terrain.entries) for (seed in 0 until 12) {
            val bitmap = Bitmap.createBitmap(411, 900, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(411f, 900f)) {
                ScenePen(
                    this, SceneLight(SceneSpec(Landscape(terrain, Settlement.WILD), weather = SceneWeather.THUNDER)), 411f, 900f, 0f,
                ).drawLightning(1f, seed)
            }
            val pixels = IntArray(411 * 900).also { bitmap.getPixels(it, 0, 411, 0, 0, 411, 900) }
            val bolt = pixels.indices.filter { pixels[it] ushr 24 > 200 }
            assertTrue("$terrain, $seed: el rayo pisa el texto", bolt.all { abs(it % 411 - 205) > 100 })
            assertTrue("$terrain, $seed: nace a ${bolt.first() / 411} dp", bolt.first() / 411 in 60..115)
            assertTrue("$terrain, $seed: acaba a ${bolt.last() / 411} dp", bolt.last() / 411 in 190..240)
            assertTrue("$terrain, $seed: destello bajo el horizonte", pixels.drop((SCENE_HORIZON_DP.toInt() + 1) * 411).all { it == 0 })
        }
    }

    /** Dónde hay lluvia, en dp, dibujándola sola en una pantalla entera. */
    private fun rainPixels(
        weather: SceneWeather, terrain: Terrain, slant: Float, elapsed: Float,
        layers: List<FallLayer> = FallLayer.entries,
    ): List<Pair<Int, Int>> {
        val bitmap = Bitmap.createBitmap(411, 900, Bitmap.Config.ARGB_8888)
        val spec = SceneSpec(Landscape(terrain, Settlement.WILD), weather = weather)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(411f, 900f)) {
            with(ScenePen(this, SceneLight(spec), 411f, 900f, 0f, slant = slant)) {
                layers.forEach { drawFalling(elapsed, it) }
            }
        }
        val pixels = IntArray(411 * 900).also { bitmap.getPixels(it, 0, 411, 0, 0, 411, 900) }
        return pixels.indices.filter { pixels[it] ushr 24 > 8 }.map { it % 411 to it / 411 }
    }

    private fun render(
        spec: SceneSpec,
        widthDp: Int,
        textScale: Float,
        sky: SkyPosition = SkyPosition(),
        elapsed: Float = 2f,
        buildings: Boolean = true,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap((widthDp * SCALE).toInt(), (320 * maxOf(1f, textScale) * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(Density(SCALE), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) {
            with(ScenePen(this, SceneLight(spec), size.width, size.height, 0f, HeaderText(textScale, textScale), sky = sky)) {
                drawSkyGradient()
                drawSky(elapsed)
                if (spec.life.fireworks) drawFireworks(elapsed)
                drawFalling(elapsed, FallLayer.HORIZON)
                drawBackdrop()
                if (spec.landscape.terrain == Terrain.COAST) {
                    drawWater(elapsed)
                    drawHeadlands()
                }
                drawFalling(elapsed, FallLayer.FAR)
                if (buildings) drawRearBuildings()
                drawMeadows()
                drawWind(elapsed, front = false)
                drawFalling(elapsed, FallLayer.MIDDLE)
                if (buildings) drawBuildings()
                drawForeground(elapsed)
                drawParasols()
                drawHeatShimmer(elapsed)
                drawFrostSparkles(elapsed)
                if (spec.weather.isFog) drawFog(elapsed)
                drawFalling(elapsed, FallLayer.NEAR)
                drawWind(elapsed, front = true)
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
