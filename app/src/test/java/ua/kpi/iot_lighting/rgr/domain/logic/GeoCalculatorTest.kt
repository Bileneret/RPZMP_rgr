package ua.kpi.iot_lighting.rgr.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.GeoPoint
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice

class GeoCalculatorTest {
    @Test
    fun `distanceMeters between identical points is zero`() {
        val dist = GeoCalculator.distanceMeters(47.9635, 33.4325, 47.9635, 33.4325)
        assertEquals(0.0, dist, 0.01)
    }

    @Test
    fun `distanceMeters matches expected Kryvyi Rih span within tolerance`() {
        val dist = GeoCalculator.distanceMeters(47.9105, 33.3918, 47.8965, 33.3762)
        assertTrue("Expected ~1940m, got $dist", dist in 1800.0..2100.0)
    }

    @Test
    fun `findNearbyDistances filters devices by 1500m radius around Pokrovskyi district GPS`() {
        val userGps = GeoPoint(47.963458, 33.432501)
        val devices = listOf(
            LightDevice(1L, "5-й Зарічний #14", "Вулиця", 120, true, latitude = 47.9642, longitude = 33.4336),
            LightDevice(2L, "ТРЦ Терра Зарічний", "Паркування", 150, true, latitude = 47.9618, longitude = 33.4302),
            LightDevice(7L, "Парк Шахтарський", "Парк", 85, true, latitude = 47.9548, longitude = 33.4252),
            LightDevice(9L, "Вузол КРЕС", "Вулиця", 140, true, latitude = 47.9495, longitude = 33.4198),
            LightDevice(14L, "Сонячна Галерея", "Паркування", 110, true, latitude = 47.9288, longitude = 33.4148),
        )

        val nearby = GeoCalculator.findNearbyDistances(devices, userGps)
        assertTrue(1L in nearby)
        assertTrue(2L in nearby)
        assertTrue(7L in nearby)
        assertFalse(9L in nearby)
        assertFalse(14L in nearby)
        assertEquals(emptyMap<Long, Int>(), GeoCalculator.findNearbyDistances(devices, null))
    }

    @Test
    fun `distance is symmetric and one degree of latitude spans about 111 km`() {
        val forward = GeoCalculator.distanceMeters(0.0, 0.0, 1.0, 0.0)
        val backward = GeoCalculator.distanceMeters(1.0, 0.0, 0.0, 0.0)

        assertTrue("Expected ~111 km, got $forward", forward in 111_000.0..111_400.0)
        assertEquals(forward, backward, 0.000_001)
    }

    @Test
    fun `custom radius includes boundary device and rounds distances to whole meters`() {
        val origin = GeoPoint(47.9635, 33.4325)
        val samePoint = LightDevice(1L, "Точка", "Вулиця", 100, true, 47.9635, 33.4325)
        val nearby = LightDevice(2L, "Північ", "Вулиця", 100, true, 47.9645, 33.4325)
        val far = LightDevice(3L, "Далеко", "Вулиця", 100, true, 47.9735, 33.4325)

        val within = GeoCalculator.findNearbyDistances(
            devices = listOf(samePoint, nearby, far),
            userPoint = origin,
            radiusMeters = 150.0,
        )
        assertEquals(setOf(1L, 2L), within.keys)
        assertEquals(0, within[1L])
        assertTrue("Expected ~111m, got ${within[2L]}", within.getValue(2L) in 105..118)

        val narrower = GeoCalculator.findNearbyDistances(
            devices = listOf(samePoint, nearby),
            userPoint = origin,
            radiusMeters = 50.0,
        )
        assertEquals(setOf(1L), narrower.keys)
    }

    @Test
    fun `empty catalog produces no nearby entries`() {
        val result = GeoCalculator.findNearbyDistances(
            devices = emptyList(),
            userPoint = GeoPoint(47.9635, 33.4325),
        )
        assertEquals(emptyMap<Long, Int>(), result)
    }
}
