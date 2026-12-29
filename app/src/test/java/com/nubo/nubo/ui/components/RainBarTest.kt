package com.nubo.nubo.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RainBarTest {

    @Test
    fun `sin lluvia o sin dato no hay barra`() {
        assertEquals(0f, rainBarFraction(null), 0f)
        assertEquals(0f, rainBarFraction(0.0), 0f)
    }

    @Test
    fun `cuanto mas llueve mas alta, hasta el tope`() {
        val bars = listOf(0.1, 0.5, 2.0, 5.0, 15.0).map { rainBarFraction(it) }
        assertEquals(bars.sorted().distinct(), bars)
        assertEquals(1f, bars.last(), 0f)
        assertEquals(1f, rainBarFraction(40.0), 0f)
    }

    @Test
    fun `la llovizna mas fina se ve y no parece un chaparron`() {
        assertTrue(rainBarFraction(0.1) >= 0.08f)
        assertTrue(rainBarFraction(0.5) < 0.3f)
    }
}
