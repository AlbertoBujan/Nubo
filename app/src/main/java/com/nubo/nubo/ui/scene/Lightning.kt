package com.nubo.nubo.ui.scene

import kotlin.random.Random

/**
 * Instantes en los que cae un relámpago dentro de un ciclo del reloj.
 *
 * La semilla es fija para que el patrón sea el mismo en cada ciclo y no haya
 * que guardar estado entre fotogramas.
 */
internal fun flashTimes(seed: Int = 23): List<Float> {
    val random = Random(seed)
    return buildList {
        var t = FIRST_FLASH_SECONDS + random.nextFloat() * FLASH_GAP_SPREAD
        while (t < FLASH_CYCLE_SECONDS - 1) {
            add(t)
            t += MIN_FLASH_GAP_SECONDS + random.nextFloat() * FLASH_GAP_SPREAD
        }
    }
}

/**
 * Opacidad del destello en un instante.
 *
 * Cada relámpago dura 300 ms y describe un doble pico —brilla, cae, vuelve a
 * brillar más fuerte y se apaga—, que es como se percibe una descarga real.
 */
internal fun flashAlphaAt(elapsed: Float, flashes: List<Float>): Float {
    for (start in flashes) {
        val t = elapsed - start
        if (t < 0f || t > 0.3f) continue

        return when {
            t < 0.05f -> (t / 0.05f) * 0.55f
            t < 0.10f -> 0.55f - ((t - 0.05f) / 0.05f) * 0.35f
            t < 0.16f -> 0.20f + ((t - 0.10f) / 0.06f) * 0.80f
            else -> 1f - ((t - 0.16f) / 0.14f)
        }
    }
    return 0f
}

/** Periodo en el que se reparten los relámpagos. */
internal const val FLASH_CYCLE_SECONDS = 60f

/**
 * Ritmo e intensidad de los relámpagos.
 *
 * Iban cada 3-8 s y llegaban al 50 % de blanco. Se ve muy bien, pero una
 * pantalla que fogonazea cada pocos segundos cansa, y a quien tenga
 * sensibilidad a los destellos le molesta de verdad. Con una cada 9-20 s el
 * efecto sigue leyéndose como tormenta sin convertirse en un parpadeo
 * constante, y bajando el velo a la mitad el destello se insinúa en lugar de
 * blanquear la pantalla.
 *
 * El primero se retrasa además para que abrir una ciudad con tormenta no
 * reciba con un fogonazo.
 */
internal const val FIRST_FLASH_SECONDS = 5f
internal const val MIN_FLASH_GAP_SECONDS = 9f
internal const val FLASH_GAP_SPREAD = 11f
internal const val MAX_FLASH_ALPHA = 0.26f
