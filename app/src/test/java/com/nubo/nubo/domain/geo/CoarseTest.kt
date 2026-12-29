package com.nubo.nubo.domain.geo

import org.junit.Assert.assertEquals
import org.junit.Test

class CoarseTest {

    @Test
    fun `se queda en dos decimales, tambien en negativo`() {
        assertEquals(43.37, coarse(43.36712), 0.0)
        assertEquals(-8.42, coarse(-8.41987), 0.0)
        assertEquals(-179.99, coarse(-179.99231), 0.0)
    }

    @Test
    fun `renombra las posiciones de cuatro decimales y nada mas`() {
        assertEquals("711501|geo:43.37,-8.42", coarseGeoIds("711501|geo:43.3671,-8.4199"))
        assertEquals("geo:43.37,-8.42", coarseGeoIds("geo:43.37,-8.42"))
        assertEquals("om:3119841", coarseGeoIds("om:3119841"))
    }
}
