package com.nubo.nubo.ui.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ritmo e intensidad de los relámpagos.
 *
 * Se bajaron porque un fogonazo cada pocos segundos cansa y a quien tenga
 * sensibilidad a los destellos le molesta. Estos tests fijan los dos límites
 * para que no vuelvan a subir sin querer.
 */
class LightningTest {

    @Test
    fun `entre destello y destello pasan al menos nueve segundos`() {
        val times = flashTimes()
        assertTrue("apenas hay destellos: $times", times.size >= 2)

        times.zipWithNext { previous, next ->
            val gap = next - previous
            assertTrue("destellos a $gap s de distancia", gap >= MIN_FLASH_GAP_SECONDS)
            assertTrue(
                "destellos a $gap s: hueco demasiado largo",
                gap <= MIN_FLASH_GAP_SECONDS + FLASH_GAP_SPREAD,
            )
        }
    }

    @Test
    fun `abrir una ciudad con tormenta no recibe con un fogonazo`() {
        assertTrue(flashTimes().first() >= FIRST_FLASH_SECONDS)
    }

    @Test
    fun `el velo nunca blanquea la pantalla`() {
        val times = flashTimes()
        // Se recorre el destello completo en pasos de 10 ms.
        val peak = (0..40).maxOf { step ->
            flashAlphaAt(times.first() + step * 0.01f, times)
        }
        assertTrue("pico de $peak fuera de rango", peak in 0.9f..1f)
        assertTrue("velo al ${peak * MAX_FLASH_ALPHA}", peak * MAX_FLASH_ALPHA <= 0.3f)
    }

    @Test
    fun `fuera del destello no hay velo`() {
        val times = flashTimes()
        assertEquals(0f, flashAlphaAt(times.first() - 0.5f, times), 0f)
        assertEquals(0f, flashAlphaAt(times.first() + 1f, times), 0f)
    }
}
