package com.nubo.nubo.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.domain.weather.RainOutlook
import com.nubo.nubo.ui.theme.NuboTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** El aviso de lluvia va junto al título y no mueve lo de debajo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w360dp-h800dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RainNoticeTest {

    @get:Rule
    val compose = createComposeRule()

    private val start = ZonedDateTime.of(2099, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
    private val hours = List(24) {
        HourlyForecast(start.plusHours(it.toLong()), 10, "0", 0, 50, 5, "N", 0, 5)
    }
    private var rain by mutableStateOf<RainOutlook?>(null)

    private fun show(scale: Float = 1f) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            NuboTheme { 
                // El margen de las tarjetas en la página.
                HourlyView(hours, emptyList(), start.toInstant(), start.toLocalDate(), Modifier.padding(horizontal = 12.dp), rain)
            }
        }
    }

    private fun cardTop() = compose.onNode(hasScrollAction()).getUnclippedBoundsInRoot().top

    @Test
    fun `todos los textos caben junto al titulo y no mueven la tarjeta`() {
        show()
        val top = cardTop()
        val titleRight = compose.onNodeWithText("Próximas horas").getUnclippedBoundsInRoot().right
        val at = start.plusHours(20)
        mapOf(
            RainOutlook.StartsIn(0, false) to "Lluvia en breve",
            RainOutlook.StartsIn(45, false) to "Lluvia en unos 45 min",
            RainOutlook.StartsIn(60, true) to "Nieve en una hora",
            RainOutlook.StartsIn(90, false) to "Lluvia en hora y media",
            RainOutlook.StopsIn(120, false) to "Para en dos horas",
            RainOutlook.StartsAt(at, false) to "Lluvia desde las 20:00",
            RainOutlook.StartsBefore(at, false) to "Lluvia antes de las 20:00",
            RainOutlook.StopsAt(at, false) to "Para sobre las 20:00",
        ).forEach { (outlook, text) ->
            rain = outlook
            compose.waitForIdle()
            compose.onNodeWithText(text).assertIsDisplayed()
            val gap = compose.onNodeWithText(text).getUnclippedBoundsInRoot().left - titleRight
            assertTrue(text, gap.value > 0)
            assertEquals(text, top.value, cardTop().value, 0.01f)
        }
    }

    @Test
    fun `con la interfaz al maximo baja de linea entero`() {
        rain = RainOutlook.StartsBefore(start.plusHours(20), false)
        show(scale = 1.45f)
        val title = compose.onNodeWithText("Próximas horas").getUnclippedBoundsInRoot()
        val notice = compose.onNodeWithText("Lluvia antes de las 20:00").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(notice.top >= title.bottom)
    }
}
