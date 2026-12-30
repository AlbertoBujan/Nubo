package com.nubo.nubo.domain.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RainStepTest {

    @Test
    fun `lee la hora de alli, salta los huecos y distingue la nieve`() {
        // Nevada real de Nueva York: 1,3 mm de agua que casi todos son nieve.
        val steps = RainStep.fromOpenMeteoJson(
            JSONObject(
                """
                {"timezone":"America/New_York","utc_offset_seconds":-18000,
                 "minutely_15":{"time":["2026-12-30T04:15","2026-12-30T04:30","2026-12-30T04:45"],
                                "precipitation":[1.3,null,0.4],"snowfall":[0.77,null,0.0]}}
                """,
            ),
        )

        assertEquals(
            listOf(
                RainStep(Instant.parse("2026-12-30T09:15:00Z"), 1.3, snow = true),
                RainStep(Instant.parse("2026-12-30T09:45:00Z"), 0.4, snow = false),
            ),
            steps,
        )
    }

    @Test
    fun `sin cobertura no hay nada`() {
        assertTrue(RainStep.fromOpenMeteoJson(JSONObject("{}")).isEmpty())
        val nulls = """{"minutely_15":{"time":["2026-12-30T04:15"],"precipitation":[null]}}"""
        assertTrue(RainStep.fromOpenMeteoJson(JSONObject(nulls)).isEmpty())
    }
}
