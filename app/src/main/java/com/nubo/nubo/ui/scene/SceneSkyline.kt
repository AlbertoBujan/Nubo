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
 * Cruzan la pantalla por detrás del texto: por eso son oscuras y bajan al acercarse a él.
 * Cada ciudad tiene las suyas, con el centro alto a un lado: iguales por los dos lados
 * parecían un valle dibujado con regla.
 */
internal fun ScenePen.drawSkyline() {
    val rise = when (spec.landscape.settlement) {
        Settlement.METROPOLIS -> 1f
        Settlement.CITY -> 0.78f
        Settlement.MEDIUM_CITY -> 0.6f
        else -> return
    }
    val leftTaller = spec.randomFor(3).nextBoolean()
    drawTowers(skyline(width / dp, FAR_PLANE, leftTaller, spec.randomFor(6)), light.tint(FAR_TOWERS, 1f), rise, seed = 0)
    drawTowers(skyline(width / dp, NEAR_PLANE, leftTaller, spec.randomFor(7)), light.tint(NEAR_TOWERS, 0.7f), rise, seed = 50)
}

/** Una torre del fondo, en dp: [x] es su borde izquierdo. */
internal class Tower(
    val x: Float,
    val w: Float,
    val h: Float,
    val antenna: Float = 0f,
    /** Con el último tramo más estrecho. */
    val stepped: Boolean = false,
)

/** Alturas de un plano de torres, en dp: lo más bajo y lo que alcanza en el lado alto y en el bajo. */
internal class TowerPlane(val low: Float, val tall: Float, val short: Float)

/** Reparte torres a lo ancho. El punto más bajo cae cerca del texto, pero nunca en el centro justo. */
internal fun skyline(widthDp: Float, plane: TowerPlane, leftTaller: Boolean, random: Random): List<Tower> = buildList {
    val aside = 0.07f + 0.10f * random.nextFloat()
    val valley = if (leftTaller) 0.5f + aside else 0.5f - aside
    var x = -random.nextFloat() * 12f
    while (x < widthDp) {
        val w = 9f + 17f * random.nextFloat()
        val at = ((x + w / 2) / widthDp).coerceIn(0f, 1f)
        val left = at < valley
        val away = if (left) (valley - at) / valley else (at - valley) / (1f - valley)
        val top = if (left == leftTaller) plane.tall else plane.short
        // A saltos y no en rampa: cada una mide lo suyo.
        val h = (plane.low + (top - plane.low) * away) * (0.72f + 0.46f * random.nextFloat())
        val crown = random.nextFloat()
        add(Tower(x, w, h, antenna = if (crown < 0.12f) 16f else 0f, stepped = crown > 0.8f && w > 15f))
        x += w
    }
}

private fun ScenePen.drawTowers(towers: List<Tower>, color: Color, rise: Float, seed: Int) {
    // Un solo trazado: con un rectángulo por torre se verían las juntas.
    val outline = Path()
    val bodies = mutableListOf<Rect>()
    for (tower in towers) {
        val left = tower.x * dp
        val right = left + tower.w * dp
        val toEdge = minOf(right, width - left) / dp
        // En la costa solo a los lados: en medio está el mar.
        if (spec.landscape.terrain == Terrain.COAST && (toEdge > COAST_REACH || !fits(toEdge))) continue

        val top = horizon - tower.h * rise * dp
        val body = Rect(left, top, right, horizon + BURIED_DP * dp)
        bodies += body
        outline.addRect(if (tower.stepped) body.copy(top = top + STEP_DP * dp) else body)
        if (tower.stepped) {
            val inset = body.width * 0.22f
            outline.addRect(Rect(body.left + inset, top, body.right - inset, body.bottom))
        }
        if (tower.antenna > 0f) {
            val x = body.center.x
            outline.addRect(Rect(x - 0.6f * dp, top - tower.antenna * dp, x + 0.6f * dp, body.bottom))
        }
    }
    scope.drawPath(outline, color)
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
internal val NEAR_TOWERS = Color(0xFF28536B)

/** Lo que las torres bajan del horizonte, para que el prado tape siempre su pie. */
private const val BURIED_DP = 10f
private const val STEP_DP = 7f
private const val COAST_REACH = 92f

internal val FAR_PLANE = TowerPlane(low = 54f, tall = 128f, short = 92f)
internal val NEAR_PLANE = TowerPlane(low = 38f, tall = 88f, short = 62f)
