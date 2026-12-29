package com.nubo.nubo.ui.components

import com.nubo.nubo.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Desplegable de los días.
 *
 * Solo puede haber uno abierto: abrir otro cierra el que estuviera. Se
 * garantiza guardando **un solo día**, no cerrando los demás en cadena, que
 * es donde bastaría olvidarse de uno.
 */
class DailyExpansionTest {

    private val lunes = LocalDate.of(2026, 8, 24)
    private val martes = LocalDate.of(2026, 8, 25)

    @Test
    fun `tocar un dia cerrado lo abre`() {
        assertEquals(lunes, toggledExpansion(current = null, tapped = lunes))
    }

    @Test
    fun `tocar el que ya esta abierto lo cierra`() {
        assertNull(toggledExpansion(current = lunes, tapped = lunes))
    }

    @Test
    fun `abrir otro deja abierto solo el nuevo`() {
        assertEquals(martes, toggledExpansion(current = lunes, tapped = martes))
    }
}

/** Formato del rango de sensación térmica del día. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApparentRangeTest {

    private fun range(min: Int?, max: Int?) =
        apparentRange(min, max, RuntimeEnvironment.getApplication().getString(R.string.apparent_range))

    @Test
    @Config(qualifiers = "es")
    fun `en español se escribe con a`() {
        assertEquals("14° a 20°", range(14, 20))
    }

    @Test
    @Config(qualifiers = "en")
    fun `en ingles se escribe con to`() {
        assertEquals("14° to 20°", range(14, 20))
    }

    @Test
    fun `con uno solo se escribe ese`() {
        assertEquals("20°", range(null, 20))
        assertEquals("14°", range(14, null))
    }

    @Test
    fun `sin datos no se inventa nada`() {
        assertNull(range(null, null))
    }
}
