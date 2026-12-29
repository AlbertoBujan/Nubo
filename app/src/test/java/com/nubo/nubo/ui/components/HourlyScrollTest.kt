package com.nubo.nubo.ui.components

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.nubo.nubo.domain.model.HourlyForecast
import com.nubo.nubo.ui.theme.NuboTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** Desplazar las horas redibuja la gráfica, sin recomponer la tarjeta. */
@OptIn(InternalComposeTracingApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HourlyScrollTest {

    @get:Rule
    val compose = createComposeRule()

    private val composed = mutableListOf<String>()

    @After
    fun tearDown() = Composer.setTracer(null)

    @Test
    fun `desplazar no recompone la tarjeta`() {
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                composed += info
            }
            override fun traceEventEnd() = Unit
            override fun isTraceInProgress() = true
        })
        val today = LocalDate.of(2099, 1, 1)
        val hours = List(24) { today.atStartOfDay().plusHours(it.toLong()) }
        val forecasts = HourlyForecast.fromOpenMeteoJson(
            JSONObject().put("timezone", "UTC").put(
                "hourly",
                JSONObject()
                    .put("time", JSONArray(hours.map { it.toString() }))
                    .put("temperature_2m", JSONArray(List(24) { 10 + it % 5 }))
                    .put("weather_code", JSONArray(List(24) { 0 })),
            ),
        )
        compose.setContent {
            NuboTheme {
                HourlyView(forecasts, emptyList(), today.atStartOfDay().toInstant(ZoneOffset.UTC), today)
            }
        }
        compose.waitForIdle()
        assertTrue("$composed", cards() > 0)

        composed.clear()
        compose.onNode(hasScrollAction()).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("$composed", 0, cards())
    }

    private fun cards() = composed.count { it.contains(".HourlyView ") || it.contains(".TemperatureChart ") }
}
