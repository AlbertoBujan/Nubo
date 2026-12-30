package com.nubo.nubo.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import kotlin.random.Random

/**
 * Las torres lejanas de las ciudades grandes, en dos planos lisos y sin tinta.
 *
 * Cruzan la pantalla por detrás del texto: por eso son oscuras y bajan hacia el centro.
 */
internal fun ScenePen.drawSkyline() {
    val rise = when (spec.landscape.settlement) {
        Settlement.METROPOLIS -> 1f
        Settlement.CITY -> 0.78f
        else -> return
    }
    drawTowers(FAR_LEFT, FAR_RIGHT, light.tint(FAR_TOWERS, 1f), rise, seed = 0)
    drawTowers(NEAR_LEFT, NEAR_RIGHT, light.tint(NEAR_TOWERS, 0.7f), rise, seed = 50)
}

/** Una torre del fondo, en dp. */
private class Tower(
    val w: Float,
    val h: Float,
    val antenna: Float = 0f,
    /** Con el último tramo más estrecho. */
    val stepped: Boolean = false,
)

/** Coloca las torres del centro hacia los bordes, y repite la lista si la pantalla es muy ancha. */
private fun ScenePen.drawTowers(left: List<Tower>, right: List<Tower>, color: Color, rise: Float, seed: Int) {
    // Un solo trazado: con un rectángulo por torre se verían las juntas.
    val towers = Path()
    val bodies = mutableListOf<Rect>()
    for ((side, list) in listOf(-1 to left, 1 to right)) {
        var from = 0f
        var next = 0
        while (from * dp < width / 2) {
            val tower = list[next++ % list.size]
            val toEdge = width / 2 / dp - from
            val near = width / 2 + side * from * dp
            val far = near + side * tower.w * dp
            from += tower.w
            // En la costa solo a los lados: en medio está el mar.
            if (spec.landscape.terrain == Terrain.COAST && (toEdge > COAST_REACH || !fits(toEdge))) continue

            val top = horizon - tower.h * rise * dp
            val body = Rect(minOf(near, far), top, maxOf(near, far), horizon + BURIED_DP * dp)
            bodies += body
            towers.addRect(if (tower.stepped) body.copy(top = top + STEP_DP * dp) else body)
            if (tower.stepped) {
                val inset = body.width * 0.22f
                towers.addRect(Rect(body.left + inset, top, body.right - inset, body.bottom))
            }
            if (tower.antenna > 0f) {
                val x = body.center.x
                towers.addRect(Rect(x - 0.6f * dp, top - tower.antenna * dp, x + 0.6f * dp, body.bottom))
            }
        }
    }
    scope.drawPath(towers, color)
    if (light.lampsOn) bodies.forEachIndexed { i, body -> drawTowerLights(body, Random(seed + i)) }
}

/** Unas pocas luces lejanas, que se apagan con las demás. Bajo el texto, ninguna. */
private fun ScenePen.drawTowerLights(body: Rect, random: Random) {
    val toEdge = minOf(body.right, width - body.left) / dp
    var y = body.top + (STEP_DP + 4f) * dp
    while (y < horizon - 30f * dp) {
        val seed = random.nextFloat()
        val x = body.left + body.width * (0.2f + 0.6f * random.nextFloat())
        if (fits(toEdge) && seed * 200 < life.lights) scope.drawCircle(LAMP.copy(alpha = 0.7f), dp, Offset(x, y))
        y += 6f * dp
    }
}

private val FAR_TOWERS = Color(0xFF3A7186)
private val NEAR_TOWERS = Color(0xFF28536B)

/** Lo que las torres bajan del horizonte, para que el prado tape siempre su pie. */
private const val BURIED_DP = 10f
private const val STEP_DP = 7f
private const val COAST_REACH = 92f

/** Del centro hacia fuera. */
private val FAR_LEFT = listOf(
    Tower(14f, 50f), Tower(22f, 63f), Tower(12f, 46f), Tower(24f, 82f), Tower(8f, 58f), Tower(26f, 96f, antenna = 16f),
    Tower(14f, 74f), Tower(22f, 112f, stepped = true), Tower(18f, 90f), Tower(24f, 122f), Tower(24f, 104f),
)
private val FAR_RIGHT = listOf(
    Tower(10f, 50f), Tower(18f, 58f), Tower(20f, 72f, antenna = 18f), Tower(10f, 52f), Tower(26f, 90f, stepped = true),
    Tower(12f, 66f), Tower(24f, 108f), Tower(16f, 84f), Tower(22f, 118f, stepped = true), Tower(22f, 98f), Tower(26f, 110f),
)
private val NEAR_LEFT = listOf(
    Tower(16f, 38f), Tower(20f, 44f), Tower(18f, 34f), Tower(20f, 56f), Tower(16f, 40f), Tower(22f, 70f),
    Tower(18f, 52f), Tower(24f, 84f), Tower(20f, 62f), Tower(30f, 78f),
)
private val NEAR_RIGHT = listOf(
    Tower(12f, 30f), Tower(18f, 42f), Tower(22f, 36f), Tower(18f, 50f, stepped = true), Tower(20f, 66f), Tower(14f, 44f),
    Tower(24f, 78f, stepped = true), Tower(20f, 56f), Tower(26f, 86f), Tower(28f, 70f),
)
