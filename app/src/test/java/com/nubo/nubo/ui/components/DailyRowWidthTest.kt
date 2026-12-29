package com.nubo.nubo.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nubo.nubo.domain.model.DailyForecast
import com.nubo.nubo.domain.model.TemperatureUnit
import com.nubo.nubo.domain.model.Units
import com.nubo.nubo.ui.theme.NuboTheme
import com.nubo.nubo.ui.weather.UiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Las cifras de la fila caben en una línea con cualquier tamaño de interfaz y en los dos estilos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DailyRowWidthTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `ninguna cifra se parte ni se corta`() {
        val today = LocalDate.of(2026, 12, 29)
        var scale by mutableStateOf(UiScale.SMALL)
        var illustrated by mutableStateOf(false)
        compose.setContent {
            val density = LocalDensity.current
            // Lo que mide la lista: la pantalla menos sus márgenes.
            CompositionLocalProvider(
                LocalDensity provides Density(density.density * scale.factor, density.fontScale),
                LocalUnits provides Units(temperature = TemperatureUnit.FAHRENHEIT),
            ) {
                NuboTheme(illustrated) {
                    DailyView(
                        // En Fahrenheit: de -9° a 104°, y de 50° a 68°.
                        forecasts = listOf(
                            DailyForecast(today, 40, -23, "61", 100),
                            DailyForecast(today.plusDays(1), 20, 10, "61", 5),
                        ),
                        alerts = emptyList(),
                        today = today,
                        modifier = Modifier.width((411 / scale.factor).dp - 24.dp),
                    )
                }
            }
        }

        // El nodo es la fila entera, porque al ser pulsable junta sus textos.
        fun rowHeight(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
            .let { (it.bottom - it.top).value }

        fun layoutOf(text: String): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.single()
        }

        for (style in listOf(false, true)) {
            for (size in UiScale.entries) {
                illustrated = style
                scale = size
                compose.waitForIdle()
                val case = "$size, ilustrado: $style"
                for (figure in listOf("100%", "104°", "-9°")) {
                    val layout = layoutOf(figure)
                    assertEquals("$figure en $case", 1, layout.lineCount)
                    val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                    val room = layout.layoutInput.constraints.maxWidth
                    assertTrue("$figure en $case: $needed en $room", needed <= room)
                }
                assertEquals(case, rowHeight("5%"), rowHeight("100%"), 0.5f)
            }
        }
    }
}
