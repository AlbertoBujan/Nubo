package com.nubo.nubo.domain.landscape

import org.junit.Assert.assertEquals
import org.junit.Test

class RegionTest {

    @Test
    fun `la region sale de la zona horaria`() {
        mapOf(
            "Europe/Madrid" to Region.EUROPE, "Africa/Lagos" to Region.AFRICA,
            "America/Argentina/Ushuaia" to Region.AMERICA, "Asia/Tokyo" to Region.ASIA,
            "Australia/Sydney" to Region.OCEANIA, "Pacific/Auckland" to Region.OCEANIA,
        ).forEach { (zone, region) -> assertEquals(zone, region, Region.of(zone)) }
    }

    @Test
    fun `las islas van con su continente y no con su oceano`() {
        mapOf(
            "Atlantic/Canary" to Region.EUROPE, "Atlantic/Reykjavik" to Region.EUROPE,
            "Atlantic/Cape_Verde" to Region.AFRICA, "Atlantic/Bermuda" to Region.AMERICA,
            "Indian/Mauritius" to Region.AFRICA, "Indian/Maldives" to Region.ASIA,
            "Pacific/Galapagos" to Region.AMERICA, "Asia/Nicosia" to Region.EUROPE,
            "Africa/Ceuta" to Region.EUROPE,
        ).forEach { (zone, region) -> assertEquals(zone, region, Region.of(zone)) }
    }

    @Test
    fun `Oriente Medio va aparte y la Rusia asiatica con Europa`() {
        for (zone in listOf("Asia/Dubai", "Asia/Tehran", "Asia/Jerusalem", "Europe/Istanbul")) {
            assertEquals(zone, Region.MIDDLE_EAST, Region.of(zone))
        }
        assertEquals(Region.EUROPE, Region.of("Asia/Vladivostok"))
        assertEquals(Region.ASIA, Region.of("Asia/Kolkata"))
    }

    @Test
    fun `sin zona horaria es Europa`() {
        assertEquals(Region.EUROPE, Region.of(null))
        assertEquals(Region.EUROPE, Region.of("UTC"))
    }
}
