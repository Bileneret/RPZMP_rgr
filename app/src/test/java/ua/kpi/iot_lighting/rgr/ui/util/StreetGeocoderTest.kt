package ua.kpi.iot_lighting.rgr.ui.util

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreetGeocoderTest {

    @Test
    fun `verified catalog contains twenty five unique Kryvyi Rih addresses`() {
        val streets = StreetGeocoder.verifiedKryvyiRihStreets

        assertEquals(25, streets.size)
        assertEquals(streets.size, streets.map { it.displayAddress }.distinct().size)
        streets.forEach { suggestion ->
            assertTrue("empty display address", suggestion.displayAddress.isNotBlank())
            assertTrue("empty suggested name", suggestion.suggestedName.isNotBlank())
            assertTrue("empty suggested zone", suggestion.suggestedZone.isNotBlank())
            assertTrue(
                "latitude out of Kryvyi Rih bounds: ${suggestion.latitude}",
                suggestion.latitude in 47.60..48.10,
            )
            assertTrue(
                "longitude out of Kryvyi Rih bounds: ${suggestion.longitude}",
                suggestion.longitude in 33.10..33.60,
            )
        }
    }

    @Test
    fun `catalog zones belong to demo zone vocabulary`() {
        val allowedZones = Messages.DEMO_ZONES.toSet()

        assertTrue(
            StreetGeocoder.verifiedKryvyiRihStreets.all { it.suggestedZone in allowedZones },
        )
    }

    @Test
    fun `empty or blank query returns first six local suggestions without network`() = runTest {
        val expected = StreetGeocoder.verifiedKryvyiRihStreets.take(6)

        assertEquals(expected, StreetGeocoder.searchByAddress(""))
        assertEquals(expected, StreetGeocoder.searchByAddress("   "))
    }
}
