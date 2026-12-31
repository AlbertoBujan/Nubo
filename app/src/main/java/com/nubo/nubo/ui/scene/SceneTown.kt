package com.nubo.nubo.ui.scene

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.random.Random

/** Lo que le ha tocado a un solar. */
internal class Lot(val block: Block, val model: Model, val wall: Color?) {
    val art get() = model.art
}

/** Lo que le ha tocado a una casa. */
internal class Home(val model: Model, val wall: Color)

/**
 * Qué edificios lleva una ciudad.
 *
 * Los solares y sus alturas son los mismos en todas las de su tamaño, que es lo que
 * deja leer la cabecera; qué se levanta en cada uno y de qué color sale de
 * [SceneSpec.decor], así que cada ciudad tiene los suyos y siempre los mismos.
 */
internal class SceneTown(spec: SceneSpec) {
    val catalog = catalogOf(spec.region)

    private val random = spec.randomFor(0)

    val homes: Map<House, Home> = run {
        val walls = catalog.walls.shuffled(random)
        housesOf(spec.landscape.settlement).withIndex().associate { (i, house) ->
            house to Home(catalog.houses[house.lamps.size - 1].random(random), walls[i % walls.size])
        }
    }

    /** En el orden de [blocksOf]. */
    val blocks: List<Lot> = run {
        // De qué colores ha salido ya cada edificio; nulo es el del dibujo.
        val used = mutableMapOf<Model, MutableSet<Color?>>()
        val walls = catalog.walls.shuffled(random)
        blocksOf(spec.landscape.settlement).mapIndexed { i, block ->
            val model = candidates(block).minBy {
                abs(it.art.heightDp - block.h) + random.nextFloat() * CHANCE_DP +
                    (used[it]?.size ?: 0) * REPEATED_DP + if (it.local) 0f else FOREIGN_DP
            }
            val colors = used.getOrPut(model) { mutableSetOf() }
            // Uno repetido va siempre de otro color.
            val repaint = random.nextFloat() < REPAINTED_SHARE || colors.isNotEmpty()
            val turned = walls.drop(i % walls.size) + walls.take(i % walls.size)
            val wall = turned.firstOrNull { it !in colors }.takeIf { repaint && model.art.wall.size == 1 }
            colors += wall
            Lot(block, model, wall)
        }
    }

    /** Los edificios que caben en un solar. Más altos no: hacia el centro taparían el texto. */
    private fun candidates(block: Block): List<Model> {
        fun fitting(kind: BlockKind) = catalog.of(kind).filter {
            it.art.widthDp <= block.w + SPARE_WIDTH_DP && it.art.heightDp <= block.h + SPARE_HEIGHT_DP
        }
        val own = fitting(block.kind)
        // En los solares estrechos y bajos caben pocos bloques: se completa con edificios de ciudad pequeña.
        return if (own.size >= MIN_CHOICES || block.kind == BlockKind.TOWN) own else own + fitting(BlockKind.TOWN)
    }
}

/**
 * El azar de una ciudad para una de sus partes.
 *
 * Revuelve los bits porque [Random] da casi lo mismo con dos semillas parecidas.
 */
internal fun SceneSpec.randomFor(part: Int): Random {
    var mixed = (decor * 31 + part) * -0x61c88647
    mixed = (mixed xor (mixed ushr 15)) * -0x7a143589
    return Random(mixed xor (mixed ushr 13))
}

/** Lo que un edificio puede pasarse de su solar. */
private const val SPARE_WIDTH_DP = 4f
private const val SPARE_HEIGHT_DP = 8f
private const val MIN_CHOICES = 4

/** Peso en dp de altura de cada cosa al elegir: el azar, haber salido ya y no ser de la región. */
private const val CHANCE_DP = 26f
private const val REPEATED_DP = 60f
private const val FOREIGN_DP = 14f
private const val REPAINTED_SHARE = 0.5f
