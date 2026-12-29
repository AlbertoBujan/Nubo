package com.nubo.nubo.ui.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * Cuándo se animan los números y el trazado de la gráfica.
 *
 * La regla es "cuando el dato es nuevo", no "cuando se mira la ciudad": si
 * fuese lo segundo, ir y volver entre dos ciudades pondría a bailar cifras que
 * llevaban ahí un rato y la animación dejaría de significar nada.
 */
class DataAnimationTest {

    private val ayer: Instant = Instant.parse("2026-08-25T19:00:00Z")
    private val ahora: Instant = Instant.parse("2026-08-26T13:00:00Z")

    @Test
    fun `un dato que nunca se ha animado se anima`() {
        assertEquals(ahora, animationTrigger(ahora, alreadyAnimated = null))
    }

    @Test
    fun `el mismo dato no se anima dos veces`() {
        assertNull(animationTrigger(ahora, alreadyAnimated = ahora))
    }

    @Test
    fun `refrescar trae un dato nuevo y vuelve a animar`() {
        assertEquals(ahora, animationTrigger(ahora, alreadyAnimated = ayer))
    }

    @Test
    fun `sin dato no hay nada que animar`() {
        assertNull(animationTrigger(null, alreadyAnimated = null))
        assertNull(animationTrigger(null, alreadyAnimated = ayer))
    }
}
