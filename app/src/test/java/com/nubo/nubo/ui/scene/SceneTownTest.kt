package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nubo.nubo.domain.landscape.Region
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneTownTest {

    private val cities = listOf(Settlement.TOWN, Settlement.MEDIUM_CITY, Settlement.CITY, Settlement.METROPOLIS)

    private fun town(settlement: Settlement, region: Region, decor: Int) =
        SceneTown(SceneSpec(Landscape(Terrain.INLAND, settlement), decor = decor, region = region))

    @Test
    fun `una ciudad tiene siempre los mismos edificios, y otra, otros`() {
        for (region in Region.entries) for (settlement in cities) {
            fun lots(decor: Int) = town(settlement, region, decor).blocks.map { it.model to it.wall }
            assertEquals("$settlement, $region", lots(3), lots(3))
            assertEquals("$settlement, $region", 40, (1..40).map(::lots).distinct().size)
        }
    }

    @Test
    fun `en una ciudad no hay dos edificios iguales`() {
        for (region in Region.entries) for (settlement in cities) for (decor in 1..40) {
            val lots = town(settlement, region, decor).blocks
            // Los de pared en varias piezas no se repintan: esos solo pueden no repetirse.
            assertEquals("$settlement, $region, $decor", lots.size, lots.distinctBy { it.model to it.wall }.size)
            val most = lots.groupingBy { it.model }.eachCount().values.max()
            assertTrue("$settlement, $region, $decor: $most veces", most <= 3)
        }
    }

    @Test
    fun `las matas no tapan escalones ni cuelgan de la pared de otra casa`() {
        for (region in Region.entries) for (settlement in Settlement.entries) for (wide in listOf(360, 411)) for (decor in 1..15) {
            val spec = SceneSpec(Landscape(Terrain.INLAND, settlement), decor = decor, region = region)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(wide.toFloat(), 900f)) {
                val pen = ScenePen(this, SceneLight(spec), size.width, size.height, 0f)
                val fronts = listOf(true, false).flatMap { left -> pen.frontsOf(left).map { left to it } }
                for (plant in pen.footPlants()) for ((left, front) in fronts) {
                    val case = "$region, $settlement, $wide dp, $decor"
                    val art = front.art ?: continue
                    val half = plant.art.solidWidth / ART_UNITS_PER_DP / 2
                    val toDoor = kotlin.math.abs(plant.base.x - pen.doorOf(left, front, art))
                    if (plant.bush) assertTrue("$case: tapa un escalón", toDoor - half >= pen.stepReach(front, art) - 0.01f)
                    val inside = kotlin.math.abs(plant.base.x - pen.footOf(left, front).x) < front.w / 2 - 2f
                    if (front.sink > plant.front.sink) assertTrue("$case: cuelga de una pared", !inside)
                }
            }
        }
    }

    @Test
    fun `la toalla cabe en la arena sin pisar las líneas`() {
        val spec = SceneSpec(Landscape(Terrain.COAST, Settlement.SMALL_HAMLET), life = SceneLife(beach = true))
        var seen = 0
        for (wide in 320..480 step 4) {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(wide.toFloat(), 900f)) {
                val pen = ScenePen(this, SceneLight(spec), size.width, size.height, 0f)
                for ((_, x) in pen.parasolSpots()) for (at in listOf(x - TOWEL_LEFT_DP, x, x + TOWEL_RIGHT_DP)) {
                    seen++
                    val y = pen.sandAt(at).y
                    // Medio grueso de la toalla más medio trazo de tinta.
                    val free = TOWEL_THICK_DP / 2 + 0.8f
                    val room = minOf(pen.groundAt(at) - y, y - pen.ridgeAt(SHORE, at))
                    assertTrue("$wide dp, en $at: $room", room >= free)
                }
            }
        }
        assertTrue("ninguna sombrilla", seen > 0)
    }

    @Test
    fun `solo humean edificios que se ven`() {
        val spec = SceneSpec(Landscape(Terrain.COAST, Settlement.TOWN))
        for (region in Region.entries) for (decor in 1..40) {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(411f, 900f)) {
                val pen = ScenePen(this, SceneLight(spec.copy(decor = decor, region = region)), 411f, 900f, 0f)
                // Por la derecha de la costa no se construye más allá de donde navega el velero.
                assertTrue("$region, $decor", pen.smokingLots().all { it.block.left || it.block.reach <= 107f })
            }
        }
    }

    @Test
    fun `ningun edificio se pasa de su solar`() {
        // Hacia el centro va el texto: ahí uno más alto o más ancho no puede salir.
        for (region in Region.entries) for (settlement in cities) for (decor in 1..40) {
            for (lot in town(settlement, region, decor).blocks) {
                val art = lot.art
                assertTrue("$region: ${art.heightDp} dp en ${lot.block.h}", art.heightDp <= lot.block.h + 8f)
                assertTrue("$region: ${art.widthDp} dp en ${lot.block.w}", art.widthDp <= lot.block.w + 4f)
            }
        }
    }

    @Test
    fun `los hitos traen las ventanas que la app sabe encender`() {
        for (region in Region.entries) {
            val catalog = catalogOf(region)
            assertEquals("$region", 1, catalog.church.art.windows.size)
            assertEquals("$region", 1, catalog.chapel.art.windows.size)
            assertTrue("$region", catalog.townHall.art.windows.size in 3..6)
        }
    }

    @Test
    fun `las hileras intermedias cruzan la pantalla y son edificios de su region`() {
        for (region in Region.entries) for (settlement in Settlement.entries - Settlement.WILD) for (decor in 1..6) for (widthDp in listOf(248f, 411f, 800f)) {
            val spec = SceneSpec(decor = decor, region = region)
            val rows = middleRows(settlement)
            assertEquals(3, rows.size)
            rows.forEachIndexed { i, row ->
                val lots = middleLots(widthDp, row, catalogOf(region), spec.randomFor(12 + i))
                fun half(lot: MiddleLot) = (lot.model?.art?.widthDp ?: 0f) * row.scale / 2
                val name = "$region, $settlement, ciudad $decor, hilera $i, $widthDp dp"
                assertTrue("de fuera: $name", lots.all { it.model?.local ?: true })
                assertTrue("repetidos: $name", lots.mapNotNull { it.model }.zipWithNext().none { (a, b) -> a == b })
                assertTrue("se pisan: $name", lots.zipWithNext().all { (a, b) -> b.x - half(b) >= a.x + half(a) - 0.5f })
                if (row.density < 1f) return@forEachIndexed
                assertTrue(name, lots.first().let { it.x - half(it) } <= 0f && lots.last().let { it.x + half(it) } >= widthDp)
                assertTrue("hueco: $name", lots.zipWithNext().all { (a, b) -> b.x - half(b) <= a.x + half(a) })
            }
        }
    }

    @Test
    fun `cuanto mayor es la poblacion, mas se construye en medio, y en la ciudad no quedan claros`() {
        fun built(settlement: Settlement) = (1..40).sumOf { decor ->
            middleRows(settlement).withIndex().sumOf { (i, row) ->
                middleLots(411f, row, catalogOf(Region.EUROPE), SceneSpec(decor = decor).randomFor(12 + i)).sumOf {
                    ((it.model?.art?.run { widthDp * heightDp } ?: 0f) * row.scale * row.scale).toDouble()
                }
            }
        }
        val sizes = (Settlement.entries - Settlement.WILD - Settlement.METROPOLIS).map { it to built(it) }
        sizes.zipWithNext { (small, less), (big, more) -> assertTrue("$small $less, $big $more", more > less) }
        assertTrue((Settlement.TOWN..Settlement.METROPOLIS).let { range -> Settlement.entries.filter { it in range } }.all { size -> middleRows(size).all { it.density == 1f } })
    }

    @Test
    fun `en la costa el horizonte queda abierto en medio`() {
        for (settlement in Settlement.entries) for (cape in capesOf(settlement)) {
            // Al menos un tercio de la pantalla de mar.
            assertTrue("$settlement", cape.left <= 0.38f && 1f - cape.right - cape.left >= 0.33f)
        }
        // La tierra lejana tampoco lo cierra; las islas sí pueden estar en medio.
        for (coast in COASTS) for (shore in coast.far) {
            val (from, to) = shore.points.first().first to shore.points.last().first
            assertTrue("$from a $to", to <= 0.38f || from >= 0.70f || to - from <= 0.14f)
        }
    }

    @Test
    fun `cada poblacion tiene su centro y salen todos los de su tamano`() {
        for (region in Region.entries) for (settlement in Settlement.entries - Settlement.WILD) {
            val kinds = (1..160).map { promenadeOf(SceneSpec(Landscape(Terrain.INLAND, settlement), decor = it, region = region)) }.groupingBy { it }.eachCount()
            assertEquals("$region, $settlement", promenadesOf(settlement, region.isDry).toSet(), kinds.keys)
            assertTrue("$region, $settlement: $kinds", kinds.values.min() >= 8)
        }
    }

    @Test
    fun `el centro empieza donde acaba lo construido, iglesia incluida`() {
        for (region in Region.entries) for (settlement in Settlement.entries - Settlement.WILD) for (wide in listOf(248f, 320f, 360f, 411f, 600f)) for (letter in listOf(1f, 1.3f, 2f)) {
            val spec = SceneSpec(Landscape(Terrain.INLAND, settlement), region = region)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(wide, 900f)) {
                with(ScenePen(this, SceneLight(spec), wide, 900f, 0f, HeaderText(letter, letter))) {
                    val church = catalogOf(region).church.art.widthDp / 2
                    val end = when (settlement) {
                        Settlement.VILLAGE -> if (fits(54f)) 46f + church else 0f
                        Settlement.MEDIUM_VILLAGE -> 40f + church
                        Settlement.TOWN -> if (fits(81f)) 72f + church else 0f
                        else -> 0f
                    }
                    assertTrue("$region, $settlement, $wide, $letter", takenReach(true) >= maxOf(end, builtReach(true)))
                }
            }
        }
    }

    @Test
    fun `las piezas del paseo caben entre los edificios sin pisarse`() {
        for (region in Region.entries) for (kind in Promenade.entries) for (room in listOf(20f, 60f, 140f, 400f)) for (seed in 1..10) {
            val pieces = promenadePieces(kind, room, catalogOf(region), Random(seed))
            fun half(piece: PromenadePiece) = piece.decor.solidWidth / ART_UNITS_PER_DP / 2
            val name = "$region, $kind, $room dp"
            if (room >= 60f) assertTrue(name, pieces.isNotEmpty())
            pieces.forEach { assertTrue(name, it.x - half(it) >= -1f && it.x + half(it) <= room + 1f) }
            pieces.zipWithNext { a, b -> assertTrue("se pisan: $name", b.x - half(b) >= a.x + half(a) - 1f) }
        }
    }

    @Test
    fun `las torres del fondo no son iguales por los dos lados`() {
        for (decor in 1..40) {
            val random = SceneSpec(decor = decor).randomFor(6)
            val towers = skyline(411f, FAR_PLANE, leftTaller = decor % 2 == 0, random)
            fun mean(from: Float, to: Float) = towers.filter { it.x in from..to }.map { it.h }.average()
            val (tall, short) = listOf(mean(0f, 130f), mean(280f, 411f)).let { if (decor % 2 == 0) it else it.reversed() }
            assertTrue("$decor: $tall y $short", tall > short * 1.05)
            assertTrue("$decor", towers.first().x <= 0f && towers.last().let { it.x + it.w } >= 411f)
        }
    }

    @Test
    fun `ninguna costa llega al velero y el faro se apoya en tierra`() {
        for (coast in COASTS) {
            assertTrue(coast.left.reach <= MAX_LEFT_REACH && coast.right.reach <= MAX_RIGHT_REACH)
            for (land in listOf(coast.left, coast.right)) {
                val heights = (0..20).map { land.heightAt(it / 20f) }
                assertTrue("sube hacia el agua: $heights", heights.zipWithNext().all { (a, b) -> b <= a + 0.01f })
            }
        }
    }

    /** Un lienzo de costa sin nadie, con la costa [coast]. */
    private fun onCoast(coast: Coast, wide: Float, letter: Float = 1f, check: ScenePen.() -> Unit) {
        val spec = (1..400).map { SceneSpec(Landscape(Terrain.COAST, Settlement.WILD), decor = it) }.first { coastOf(it) === coast }
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(wide, 900f)) {
            ScenePen(this, SceneLight(spec), wide, 900f, 0f, HeaderText(letter, letter)).check()
        }
    }

    @Test
    fun `el faro queda en lo alto del acantilado tambien en pantallas estrechas`() {
        for (coast in COASTS.filter { it.left.shape != Shape.HILL }) for (wide in listOf(248f, 320f, 360f, 411f)) for (letter in listOf(1f, 1.15f, 1.3f)) {
            onCoast(coast, wide, letter) {
                val height = horizon - lighthouseBase.y
                assertTrue("$wide, $letter: $height de ${coast.left.top}", height >= coast.left.top - 10f)
            }
        }
    }

    @Test
    fun `un sol tapado por la otra orilla no deja reflejo`() {
        fun hidden(coast: Coast, x: Float, height: Float) =
            booleanArrayOf(false).also { onCoast(coast, 411f) { it[0] = isBehindFarShore(at(x, -height)) } }[0]
        assertTrue("tras los montes", hidden(COASTS[3], 0.27f, 64f))
        assertTrue("por encima", !hidden(COASTS[3], 0.27f, 125f))
        assertTrue("mar abierto", !hidden(COASTS[0], 0.27f, 64f))
    }

    @Test
    fun `en la bahia de una gran ciudad los barcos no pisan los muelles y el sol tapado no deja reflejo`() {
        for (settlement in listOf(Settlement.CITY, Settlement.METROPOLIS)) for (wide in 248..840 step 7) for (letter in listOf(1f, 1.3f)) {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(1, 1)), Size(wide.toFloat(), 900f)) {
                with(ScenePen(this, SceneLight(SceneSpec(Landscape(Terrain.COAST, settlement))), wide.toFloat(), 900f, 0f, HeaderText(letter, letter))) {
                    val name = "$settlement, $wide dp, letra $letter"
                    assertTrue("pesquero: $name", fishingX() - FISHING_HALF_DP >= leftQuayEnd())
                    // El casco del velero acaba 13 dp a la derecha de su centro.
                    for (quay in QUAYS) assertTrue(
                        "velero: $name", wide - quayReach(quay, left = false) - QUAY_MARGIN_DP >= wide * 0.701f + 13f,
                    )
                    assertTrue("tras la ciudad: $name", isBehindFarShore(at(0.9f, -64f)))
                    assertTrue("mediodía: $name", !isBehindFarShore(at(0.73f, -130f)))
                }
            }
        }
    }

    @Test
    fun `el azar de una parte sale parejo entre ciudades`() {
        for (part in 0..22) {
            val yes = (1..400).count { SceneSpec(decor = it * 1313).randomFor(part).nextBoolean() }
            assertTrue("parte $part: $yes de 400", yes in 150..250)
        }
    }

    @Test
    fun `se rellena entre fachadas y junto al borde, pero no el campo abierto`() {
        val fronts = listOf(Front(60f, 20f, 8f), Front(20f, 20f, 4f), Front(130f, 20f, 8f))
        val gaps = gapsBetween(fronts)
        assertEquals(listOf(0f to 10f, 30f to 50f), gaps.map { it.from to it.to })
        assertEquals(listOf(4f, 6f), gaps.map { it.sink })
        // Pisándose o pegadas no hay nada que tapar.
        assertTrue(gapsBetween(listOf(Front(10f, 20f, 8f), Front(29f, 20f, 8f))).isEmpty())
    }
}
