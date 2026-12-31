package com.nubo.nubo.ui.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.Settlement
import com.nubo.nubo.domain.landscape.Terrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** La escena montada, con sus capas y sus fundidos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeSceneTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `el sol de antes se queda mientras aparece el nuevo`() {
        compose.mainClock.autoAdvance = false
        var progress by mutableStateOf(0.499f)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            val clock = remember { SceneClock() }
            LandscapeScene(
                SceneSpec(lightOnRight = progress > 0.5f), SkyPosition(sun = progress), clock, 0f, { 1f }, { 0 },
            )
        }
        compose.mainClock.advanceTimeBy(100)

        /** Cuánto rojo tiene el centro del disco a cada lado: el cielo de día casi no lleva. */
        fun reds(): Pair<Int, Int> {
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { view.draw(Canvas(image)) }
            fun red(at: Float): Int {
                val spot = skySpot(at)
                return image.getPixel((spot.x * image.width).toInt(), spot.y.toInt()) shr 16 and 255
            }
            return red(0.499f) to red(0.501f)
        }

        val (before, empty) = reds()
        assertTrue("$before, $empty", before > 200 && empty < 100)

        compose.runOnUiThread { progress = 0.501f }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SCENE_CHANGE_MILLIS * 2L / 5)
        val (leaving, arriving) = reds()
        assertTrue("a medias: $leaving, $arriving", leaving in (empty + 20)..<before && arriving in (empty + 20)..<before)

        compose.mainClock.advanceTimeBy(SCENE_CHANGE_MILLIS * 2L)
        val (gone, after) = reds()
        assertTrue("al final: $gone, $after", gone < 100 && after > 200)
    }

    @Test
    fun `las olas llegan de lado a lado y pasan por detras de los edificios`() {
        compose.mainClock.autoAdvance = false
        lateinit var view: View
        var spec by mutableStateOf(SceneSpec(Landscape(Terrain.COAST, Settlement.METROPOLIS), roughSea = true))
        val clock = SceneClock()
        compose.setContent {
            view = LocalView.current
            LandscapeScene(spec, SkyPosition(), clock, 0f, { 1f }, { 0 })
        }

        fun shot(moment: Float): Bitmap {
            compose.runOnUiThread { clock.slow.floatValue = moment }
            compose.mainClock.advanceTimeBy(100)
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { view.draw(Canvas(image)) }
            return image
        }

        val horizon = HeaderText(1f, 1f).horizonDp.toInt()
        fun changes(columns: IntRange, rows: IntRange = 18..44): Int {
            val images = listOf(1f, 2.3f, 4.1f).map(::shot)
            return columns.sumOf { x ->
                rows.count { up -> images.map { it.getPixel(x, horizon - up) }.distinct().size > 1 }
            }
        }
        // La última casa de la derecha empieza hacia el 306: su fachada no cambia, el agua de al lado sí.
        assertEquals(0, changes(309..324, rows = 18..34))
        assertTrue(changes(288..300) > 40)

        // Con viento la escena se parte en más capas; el orden es el mismo.
        compose.runOnUiThread { spec = spec.copy(roughSea = false, windy = true) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SCENE_CHANGE_MILLIS * 3L)
        assertEquals(0, changes(309..324, rows = 18..34))

        // En una costa sin casas las olas llegan hasta la orilla misma.
        compose.runOnUiThread { spec = SceneSpec(Landscape(Terrain.COAST, Settlement.WILD), roughSea = true) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SCENE_CHANGE_MILLIS * 3L)
        assertTrue(changes(411 - 90..411 - 80) > 40)
    }

    @Test
    fun `al subir la pagina el prado sigue hasta abajo`() {
        compose.mainClock.autoAdvance = false
        lateinit var view: View
        var scroll by mutableStateOf(0)
        var spec by mutableStateOf(SceneSpec(Landscape(Terrain.INLAND, Settlement.CITY)))
        val clock = SceneClock()
        compose.setContent {
            view = LocalView.current
            LandscapeScene(spec, SkyPosition(), clock, 0f, { 1f }, { scroll })
        }
        for (windy in listOf(false, true)) {
            compose.runOnUiThread { spec = spec.copy(windy = windy) }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(SCENE_CHANGE_MILLIS * 3L)
            fun bottom(at: Int): Int {
                compose.runOnUiThread { scroll = at }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(100)
                val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                compose.runOnUiThread { view.draw(Canvas(image)) }
                return image.getPixel(200, view.height - 10)
            }
            assertEquals("viento $windy", bottom(0), bottom(5000))
        }
    }
}
