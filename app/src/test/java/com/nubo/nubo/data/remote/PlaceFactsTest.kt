package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.landscape.PlaceFacts
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceFactsTest {

    @Test
    fun `lee tipo, habitantes y altitud, y tolera que falten`() {
        val madrid = JSONObject("""{"feature_code":"PPLC","population":3255944,"elevation":665.0}""")
        assertEquals(PlaceFacts("PPLC", 3_255_944, 665.0), GeocodingApi.factsOf(madrid))
        assertEquals(PlaceFacts(), GeocodingApi.factsOf(JSONObject("{}")))
        // Así marca el buscador que no sabe la altitud.
        assertEquals(PlaceFacts(), GeocodingApi.factsOf(JSONObject("""{"elevation":-9999.0}""")))
    }

    @Test
    fun `sin id vale el homonimo cercano, nunca uno lejano`() {
        val curtis = JSONArray(
            """[{"latitude":40.63,"longitude":-100.51,"feature_code":"PPLA2","population":900},
                {"latitude":43.12,"longitude":-8.14,"feature_code":"PPL","population":4000}]""",
        )
        assertEquals(4000, GeocodingApi.nearestFacts(curtis, 43.13, -8.15).population)
        assertEquals(PlaceFacts(), GeocodingApi.nearestFacts(curtis, 0.0, 0.0))
        assertEquals(PlaceFacts(), GeocodingApi.nearestFacts(null, 43.13, -8.15))
    }

    @Test
    fun `una poblacion gana a un monte homonimo mas cercano`() {
        val results = JSONArray(
            """[{"latitude":43.0,"longitude":-8.0,"feature_code":"MT"},
                {"latitude":43.05,"longitude":-8.0,"feature_code":"PPL","population":300}]""",
        )
        assertEquals("PPL", GeocodingApi.nearestFacts(results, 43.0, -8.0).featureCode)
    }

    @Test
    fun `hay mar solo si el modelo da altura de ola`() {
        assertTrue(MarineApi.parse(JSONObject("""{"elevation":93.0,"current":{"wave_height":3.28}}""")).seaNearby)
        // Una mar en calma es cero, no nulo.
        assertTrue(MarineApi.parse(JSONObject("""{"current":{"wave_height":0.0}}""")).seaNearby)
        assertFalse(MarineApi.parse(JSONObject("""{"elevation":602.0,"current":{"wave_height":null}}""")).seaNearby)
    }
}
