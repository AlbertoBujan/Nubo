package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import com.nubo.nubo.domain.weather.SunPhase
import kotlin.math.sin
import kotlin.random.Random

/** Lo construido, que no se mueve: se dibuja una vez junto al terreno. */
internal fun ScenePen.drawBuildings() {
    val coast = spec.landscape.terrain == Terrain.COAST
    when (spec.landscape.settlement) {
        Settlement.CITY -> {
            CITY_LEFT.forEachIndexed { i, block ->
                if (fits(block.reach)) drawBlock(ground(true, block.x), block, coast, i)
            }
            CITY_RIGHT.forEachIndexed { i, block ->
                if (fits(block.reach)) drawBlock(ground(false, block.x), block, coast, i + 9)
            }
        }
        Settlement.VILLAGE -> {
            if (fits(70f)) drawChurch(ground(true, 60f))
            drawHouse(ground(true, 24f), 30f, 19f, WALLS[0], coast)
            if (fits(110f)) drawHouse(ground(true, 93f), 27f, 16f, WALLS[1], coast)
            if (fits(93f)) drawHouse(ground(false, 76f), 28f, 17f, WALLS[2], coast)
            drawHouse(ground(false, 36f), 33f, 20f, WALLS[3], coast)
        }
        Settlement.WILD -> if (coast) {
            drawLighthouse()
        } else {
            drawCairn(ground(true, 41f))
            if (fits(99f)) drawTent(ground(false, 82f))
        }
    }
}

/** Lo que se mece, humea o flota; se repinta con el reloj. */
internal fun ScenePen.drawForeground(elapsed: Float) {
    val terrain = spec.landscape.terrain
    if (terrain == Terrain.COAST) {
        drawWaves(elapsed)
        // El velero va entre el texto y la orilla: si no hay hueco, no sale.
        if (fits(width / dp * 0.295f + 14f)) drawSailboat(elapsed)
    }
    when (spec.landscape.settlement) {
        Settlement.CITY -> {
            if (fits(112f)) drawTree(ground(true, 104f), 25f, elapsed, 0f)
            if (fits(112f)) drawTree(ground(false, 104f), 22f, elapsed, 1.4f)
        }
        Settlement.VILLAGE -> {
            drawSmoke(ground(true, 24f) + Offset(8 * dp, -37 * dp), elapsed, 0f)
            drawSmoke(ground(false, 36f) + Offset(8 * dp, -39 * dp), elapsed, 0.4f)
            drawTree(ground(false, 11f), 32f, elapsed, 0.6f)
            if (fits(120f)) drawTree(ground(true, 114f), 20f, elapsed, 2f)
        }
        Settlement.WILD -> when (terrain) {
            Terrain.COAST -> {
                if (light.lampsOn) drawBeam(elapsed)
                drawPine(ground(false, 40f), 40f, elapsed, 0f)
                drawPine(ground(false, 16f), 31f, elapsed, 1.1f)
            }
            Terrain.MOUNTAIN -> {
                drawPine(ground(false, 41f), 46f, elapsed, 0f)
                drawPine(ground(false, 14f), 34f, elapsed, 1.1f)
                if (fits(94f)) drawPine(ground(true, 86f), 27f, elapsed, 2.3f)
            }
            Terrain.INLAND -> {
                if (fits(104f)) drawRoundTree(ground(true, 88f), 40f, elapsed, 0f)
                drawRoundTree(ground(false, 30f), 58f, elapsed, 1.1f)
            }
        }
    }
}

private fun ScenePen.drawTree(base: Offset, height: Float, elapsed: Float, phase: Float) =
    if (spec.landscape.terrain == Terrain.INLAND) {
        drawRoundTree(base, height, elapsed, phase)
    } else {
        drawPine(base, height, elapsed, phase)
    }

private val ScenePen.snowy get() = spec.weather == SceneWeather.SNOW

// ── Ciudad ──────────────────────────────────────────────────────────────────

/** Un edificio: a qué distancia del borde va su centro y cuánto mide, en dp. */
private class Block(val x: Float, val w: Float, val h: Float, val color: Color, val roof: Roof) {
    val reach get() = x + w / 2
}

private enum class Roof { FLAT, GABLE, TANK, DOME }

private fun ScenePen.drawBlock(base: Offset, block: Block, coast: Boolean, seed: Int) {
    val half = block.w / 2
    val h = block.h
    when (block.roof) {
        Roof.GABLE -> shape(poly(base, -half - 1.5f, -h, 0f, -h - 13f, half + 1.5f, -h), ROOF)
        Roof.TANK -> {
            box(base, -5f, -h - 10f, 10f, 8f, STONE_SHADE)
            box(base, -3f, -h - 3f, 6f, 3f, STONE_SHADE)
        }
        Roof.DOME -> {
            scope.drawCircle(light.tint(TEAL), half * 0.62f * dp, base + Offset(0f, -h * dp))
            scope.drawCircle(light.ink, half * 0.62f * dp, base + Offset(0f, -h * dp), style = outline)
        }
        Roof.FLAT -> Unit
    }
    box(base, -half, -h, block.w, h + 6f, block.color)
    box(base, -half, -h, block.w * 0.24f, h + 6f, lerpInk(block.color), inked = false)
    if (block.roof != Roof.GABLE) box(base, -half - 1.5f, -h - 1f, block.w + 3f, 4f, if (snowy) CREAM else block.color)
    scope.drawRect(light.ink, base + Offset(-half * dp, -h * dp), Size(block.w * dp, (h + 6f) * dp), style = outline)

    val random = Random(seed)
    val columns = (block.w / 8f).toInt()
    val step = block.w / columns
    var y = -h + 8f
    while (y < -9f) {
        for (column in 0 until columns) {
            val x = -half + step * (column + 0.5f)
            // En la costa, galerías: ventanas anchas con el marco blanco.
            if (coast) box(base, x - 3.2f, y - 1f, 6.4f, 8f, CREAM, inked = false)
            window(base, x - 2.2f, y, 4.4f, 6f, light.lampsOn && random.nextFloat() < 0.62f)
        }
        y += 11f
    }
}

/** La cara en sombra de un color. */
private fun lerpInk(color: Color) = androidx.compose.ui.graphics.lerp(color, INK, 0.28f)

// ── Pueblo ──────────────────────────────────────────────────────────────────

private fun ScenePen.drawHouse(base: Offset, w: Float, h: Float, wall: Color, coast: Boolean) {
    val half = w / 2
    val roof = when {
        snowy -> CREAM
        spec.landscape.terrain == Terrain.MOUNTAIN -> SLATE
        else -> ROOF
    }
    box(base, half * 0.35f, -h - 16f, 5.5f, 12f, STONE)
    box(base, -half, -h, w, h + 5f, wall)
    box(base, -half, -h, w * 0.3f, h + 5f, lerpInk(wall), inked = false)
    if (coast) box(base, -half, -4f, w, 9f, TEAL, inked = false)
    scope.drawRect(light.ink, base + Offset(-half * dp, -h * dp), Size(w * dp, (h + 5f) * dp), style = outline)
    shape(poly(base, -half - 3.5f, -h + 1f, -half * 0.55f, -h - 12f, half * 0.55f, -h - 12f, half + 3.5f, -h + 1f), roof)
    window(base, -half + 4f, -h + 5f, 6f, 6.5f, light.lampsOn)
    window(base, half - 10f, -h + 5f, 6f, 6.5f, light.lampsOn)
    box(base, -2.6f, -9f, 5.2f, 11f, DOOR)
}

private fun ScenePen.drawChurch(base: Offset) {
    box(base, -8f, -48f, 16f, 53f, CREAM)
    box(base, -8f, -48f, 5f, 53f, lerpInk(CREAM), inked = false)
    shape(poly(base, -10f, -48f, 0f, -66f, 10f, -48f), if (snowy) CREAM else SLATE)
    scope.drawLine(light.ink, base + Offset(0f, -66 * dp), base + Offset(0f, -73 * dp), 1.6f * dp, StrokeCap.Round)
    scope.drawLine(light.ink, base + Offset(-2.4f * dp, -70.5f * dp), base + Offset(2.4f * dp, -70.5f * dp), 1.6f * dp, StrokeCap.Round)
    window(base, -2.8f, -42f, 5.6f, 9f, light.lampsOn)
    scope.drawCircle(light.tint(LAMP), 2f * dp, base + Offset(0f, -36 * dp))
}

private fun ScenePen.drawSmoke(base: Offset, elapsed: Float, phase: Float) {
    for (puff in 0 until 4) {
        val t = (elapsed / SCENE_CYCLE_SECONDS * 110 + phase + puff / 4f).mod(1f)
        val drift = sin(t * 4f + puff) * 3f + t * 7f
        scope.drawCircle(
            light.tint(CREAM).copy(alpha = 0.6f * (1f - t)),
            (2f + t * 4.5f) * dp,
            base + Offset(drift * dp, -t * 34 * dp),
        )
    }
}

// ── Aislado ─────────────────────────────────────────────────────────────────

/** El hito de piedras que marca el camino en la montaña. */
private fun ScenePen.drawCairn(base: Offset) = with(scope) {
    var y = base.y
    for ((w, h, shift) in CAIRN_STONES) {
        val stone = Size(w * dp, h * dp)
        val topLeft = Offset(base.x - stone.width / 2 + shift * dp, y - stone.height)
        drawOval(light.tint(STONE_SHADE), topLeft, stone)
        drawOval(
            light.tint(if (snowy) CREAM else STONE),
            topLeft + Offset(stone.width * 0.2f, stone.height * 0.06f),
            Size(stone.width * 0.78f, stone.height * 0.72f),
        )
        drawOval(light.ink, topLeft, stone, style = outline)
        y -= stone.height * 0.88f
    }
}

private fun ScenePen.drawTent(base: Offset) {
    shape(poly(base, -4f, -20f, 12f, -18f, 20f, 0f, 8f, 1f), Color(0xFFC9603F))
    val front = poly(base, -4f, -20f, 8f, 1f, -17f, 1f)
    fill(front, Color(0xFFF08A4B))
    // Con mal tiempo o de noche hay un farol dentro.
    scope.drawPath(poly(base, -4f, -13f, 1f, 1f, -9f, 1f), if (light.lampsOn) LAMP else light.ink)
    ink(front)
}

private val ScenePen.lighthouseBase get() = Offset(46 * dp, horizon - 72 * dp)

private fun ScenePen.drawLighthouse() {
    val base = lighthouseBase
    box(base, -26f, -9f, 17f, 12f, CREAM)
    shape(poly(base, -28f, -9f, -17.5f, -17f, -7f, -9f), ROOF)
    window(base, -20f, -6f, 4.5f, 5f, light.lampsOn)

    shape(poly(base, -8f, 4f, -5.5f, -36f, 5.5f, -36f, 8f, 4f), CREAM)
    fill(poly(base, -7.4f, -5f, -6.7f, -15f, 6.7f, -15f, 7.4f, -5f), Color(0xFFD9604F))
    fill(poly(base, -6.1f, -25f, -5.5f, -34f, 5.5f, -34f, 6.1f, -25f), Color(0xFFD9604F))
    ink(poly(base, -8f, 4f, -5.5f, -36f, 5.5f, -36f, 8f, 4f))
    box(base, -4.5f, -45f, 9f, 9f, if (light.lampsOn) LAMP else CREAM)
    if (light.lampsOn) scope.drawRect(LAMP, base + Offset(-3.6f * dp, -44 * dp), Size(7.2f * dp, 7.2f * dp))
    shape(poly(base, -7f, -36f, -7f, -38f, 7f, -38f, 7f, -36f), INK)
    shape(poly(base, -6f, -45f, 0f, -53f, 6f, -45f), Color(0xFFD9604F))
}

/** Haz del faro: barre despacio y se aparta del texto quedándose en lo alto. */
private fun ScenePen.drawBeam(elapsed: Float) {
    val lamp = lighthouseBase + Offset(0f, -40.5f * dp)
    val strength = 0.5f + 0.5f * sin(cycleAngle(elapsed, 75))
    rotate(scope, 7f * sin(cycleAngle(elapsed, 40)), lamp) {
        for (side in listOf(-1f, 1f)) {
            scope.drawPath(
                poly(lamp, 4f * side, -2f, 74f * side, -15f, 74f * side, 9f, 4f * side, 2f),
                Brush.horizontalGradient(
                    listOf(LAMP.copy(alpha = 0.25f + 0.25f * strength), Color.Transparent),
                    startX = lamp.x,
                    endX = lamp.x + 74f * side * dp,
                ),
            )
        }
    }
    scope.drawCircle(LAMP.copy(alpha = 0.25f + 0.2f * strength), 11 * dp, lamp)
}

private inline fun rotate(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    degrees: Float,
    pivot: Offset,
    crossinline block: () -> Unit,
) = scope.rotate(degrees, pivot) { block() }

// ── Árboles y mar ───────────────────────────────────────────────────────────

private fun ScenePen.drawPine(base: Offset, heightDp: Float, elapsed: Float, phase: Float) {
    val height = heightDp * dp
    rotate(scope, 1.8f * sin(cycleAngle(elapsed, 150) + phase), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, height * 0.3f), strokeWidth = 3.5f * dp)
        for (tier in 0 until 3) {
            val bottom = base.y - height * (0.16f + tier * 0.24f)
            val half = height * (0.27f - tier * 0.055f)
            val top = bottom - height * 0.38f
            val body = Path().apply {
                moveTo(base.x, top)
                lineTo(base.x + half, bottom)
                quadraticTo(base.x, bottom + height * 0.06f, base.x - half, bottom)
                close()
            }
            fill(body, Color(0xFF3F8265))
            fill(
                polygon(
                    listOf(
                        Offset(base.x, top),
                        Offset(base.x - half * 0.1f, bottom + height * 0.03f),
                        Offset(base.x - half, bottom),
                    ),
                ),
                Color(0xFF2B6058),
            )
            if (snowy) {
                fill(
                    polygon(
                        listOf(
                            Offset(base.x, top),
                            Offset(base.x + half * 0.5f, (top + bottom) / 2),
                            Offset(base.x, top + (bottom - top) * 0.38f),
                            Offset(base.x - half * 0.5f, (top + bottom) / 2),
                        ),
                    ),
                    CREAM,
                )
            }
            ink(body)
        }
    }
}

private fun ScenePen.drawRoundTree(base: Offset, heightDp: Float, elapsed: Float, phase: Float) {
    val height = heightDp * dp
    rotate(scope, 1.4f * sin(cycleAngle(elapsed, 130) + phase), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, height * 0.5f), strokeWidth = heightDp * 0.11f * dp)
        fun puffs(color: Color, grow: Float, shift: Offset) {
            for ((x, y, r) in TREE_PUFFS) {
                scope.drawCircle(
                    color, r * height + grow, base + Offset(x * height, -y * height) + shift,
                )
            }
        }
        puffs(light.ink, INK_DP * dp, Offset.Zero)
        puffs(light.tint(Color(0xFF4F7F4C)), 0f, Offset.Zero)
        val shine = Offset(height * 0.03f, -height * 0.035f)
        puffs(light.tint(if (snowy) CREAM else Color(0xFF7BA653)), -height * 0.05f, shine)
    }
}

private fun ScenePen.drawWaves(elapsed: Float) {
    val color = light.tint(Color(0xFF8FD0D6)).copy(alpha = 0.32f)
    val random = Random(5)
    repeat(11) { index ->
        val x = 0.30f + random.nextFloat() * 0.5f
        val y = SEA_TOP + 7f + random.nextFloat() * 40f
        val center = at(x, y) + Offset(sin(cycleAngle(elapsed, 90) + index) * 4 * dp, 0f)
        val half = (5f + random.nextFloat() * 7f) * dp
        scope.drawLine(color, center - Offset(half, 0f), center + Offset(half, 0f), 1.8f * dp, StrokeCap.Round)
    }
}

private fun ScenePen.drawSailboat(elapsed: Float) {
    // Se queda a un lado: por el centro va el texto.
    val x = 0.705f + 0.012f * sin(cycleAngle(elapsed, 8))
    val base = at(x, SEA_TOP + 9f + 1.2f * sin(cycleAngle(elapsed, 110)))
    rotate(scope, 3f * sin(cycleAngle(elapsed, 95)), base) {
        scope.drawLine(light.ink, base, base - Offset(0f, 25 * dp), 1.6f * dp)
        shape(poly(base, 1.5f, -24f, 1.5f, -5f, 12f, -5f), CREAM)
        shape(poly(base, -1.5f, -20f, -1.5f, -5f, -8f, -5f), Color(0xFFF08A4B))
        shape(poly(base, -11f, -3f, 13f, -3f, 8f, 3f, -7f, 3f), Color(0xFFD9604F))
    }
}

// ── Paleta y medidas ────────────────────────────────────────────────────────

private val ROOF = Color(0xFFCF6B4A)
private val SLATE = Color(0xFF66708C)
private val DOOR = Color(0xFF7A4B3A)
private val STONE = Color(0xFFE2C3A0)
private val STONE_SHADE = Color(0xFF9A8290)
private val TEAL = Color(0xFF4FA3A0)
private val WALLS = listOf(Color(0xFFF6DDB5), Color(0xFFE9A98A), Color(0xFFF3E6CB), Color(0xFFF0C27A))

private val CITY_LEFT = listOf(
    Block(14f, 28f, 72f, Color(0xFFE9A07C), Roof.TANK),
    Block(62f, 24f, 82f, Color(0xFF6FA8AE), Roof.FLAT),
    Block(38f, 24f, 55f, Color(0xFFF2D6A2), Roof.GABLE),
    Block(85f, 25f, 48f, Color(0xFFDF8A74), Roof.DOME),
)
private val CITY_RIGHT = listOf(
    Block(62f, 24f, 84f, Color(0xFF8D86B0), Roof.TANK),
    Block(13f, 28f, 66f, Color(0xFFF0BE72), Roof.FLAT),
    Block(38f, 25f, 58f, Color(0xFFE9A98A), Roof.GABLE),
    Block(85f, 24f, 45f, Color(0xFF7FB2A4), Roof.FLAT),
)

/** Ancho, alto y desvío de cada piedra, de abajo arriba. */
private val CAIRN_STONES = listOf(
    Triple(31f, 12f, 0f), Triple(24f, 10f, 1.5f), Triple(18f, 9f, -1.5f),
    Triple(12f, 7f, 1f), Triple(7f, 5.5f, 0f),
)

/** Centro y radio de cada bola de la copa, en fracción de la altura del árbol. */
private val TREE_PUFFS = listOf(
    Triple(-0.20f, 0.52f, 0.20f), Triple(0.20f, 0.54f, 0.20f), Triple(0f, 0.72f, 0.26f), Triple(0f, 0.50f, 0.20f),
)
