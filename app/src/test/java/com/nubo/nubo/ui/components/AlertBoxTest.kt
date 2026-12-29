package com.nubo.nubo.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import com.nubo.nubo.domain.weather.AlertKey
import com.nubo.nubo.ui.theme.NuboTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId

/** El aviso de la notificación se abre solo, y dice cuándo acaba. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlertBoxTest {

    @get:Rule
    val compose = createComposeRule()

    private val now = LocalDateTime.of(2026, 12, 29, 12, 0)

    private fun alert(type: AlertType, ends: LocalDateTime) =
        WeatherAlert("naranja", "", "", "", "", "", now.minusHours(1), ends, "", publishedType = type)

    @Test
    fun `el aviso pedido se abre aunque llegue despues, y una sola vez`() {
        var alerts by mutableStateOf(listOf(alert(AlertType.RAIN, now.plusHours(2))))
        var request by mutableStateOf<AlertKey?>(AlertKey(AlertType.WIND, AlertLevel.ORANGE))
        var opened = 0
        compose.setContent {
            NuboTheme {
                AlertBox(
                    alerts,
                    now.atZone(ZoneId.of("Europe/Madrid")),
                    openRequest = request,
                    onOpened = {
                        opened++
                        request = null
                    },
                )
            }
        }
        compose.waitForIdle()
        assertEquals(0, opened)
        compose.onAllNodesWithText("Hasta", substring = true).assertCountEquals(0)

        alerts = alerts + alert(AlertType.WIND, now.withHour(21))
        compose.onNodeWithText("Hasta las 21:00").assertIsDisplayed()
        assertEquals(1, opened)
    }
}
