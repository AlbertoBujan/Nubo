package com.nubo.nubo.ui.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneArtTest {

    @Test
    fun `cada dibujo trae las ventanas que se encienden`() {
        assertEquals(4, CASA_2_A.windows.size)
        assertEquals(1, IGLESIA.windows.size)
        assertEquals(listOf(2, 2, 4, 6, 6), listOf(CASA_1_A, CASA_1_B, CASA_2_B, CASA_3_A, CASA_3_B).map { it.windows.size })
    }

    @Test
    fun `cada dibujo mide lo que el edificio y se apoya en el suelo`() {
        // Ancho de la fachada y alto hasta el remate, en dp.
        for ((art, size) in mapOf(CASA_2_A to (28f to 44f), IGLESIA to (16f to 73f), METRO_1 to (22f to 125f), METRO_6 to (23f to 129f))) {
            val shapes = art.wall + art.roof + art.details + art.outline + art.windows
            val wall = art.wall.single().path.getBounds()
            val half = INK_DP / 2 * 10
            val top = shapes.minOf { it.path.getBounds().top - it.style.width / 2 }
            assertEquals(size.first, (wall.width + 2 * half) / 10, 0.5f)
            assertEquals(size.second, (art.groundY - top) / 10, 1f)
            assertEquals(art.centerX, wall.center.x, 0.5f)
            assertTrue(wall.bottom > art.groundY)
        }
    }
}
