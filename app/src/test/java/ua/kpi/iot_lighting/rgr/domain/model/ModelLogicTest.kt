package ua.kpi.iot_lighting.rgr.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelLogicTest {

    @Test
    fun `token payload expires exactly at expiration second`() {
        val payload = TokenPayload(
            subject = "operator@kpi.ua",
            role = Role.USER,
            issuedAtEpochSec = 100L,
            expiresAtEpochSec = 200L,
        )
        assertFalse(payload.isExpired(nowEpochSec = 199L))
        assertTrue(payload.isExpired(nowEpochSec = 200L))
        assertTrue(payload.isExpired(nowEpochSec = 201L))
    }

    @Test
    fun `role fromWire is case insensitive and falls back to operator`() {
        assertEquals(Role.ADMIN, Role.fromWire("admin"))
        assertEquals(Role.ADMIN, Role.fromWire("AdMiN"))
        assertEquals(Role.USER, Role.fromWire("user"))
        assertEquals(Role.USER, Role.fromWire(null))
        assertEquals(Role.USER, Role.fromWire(""))
        assertEquals(Role.USER, Role.fromWire("guest"))
    }

    @Test
    fun `role permissions separate operator and administrator`() {
        assertTrue(Role.USER.canTogglePower)
        assertFalse(Role.USER.canManageCatalog)
        assertTrue(Role.ADMIN.canTogglePower)
        assertTrue(Role.ADMIN.canManageCatalog)
        assertEquals("Оператор", Role.USER.displayName)
        assertEquals("Адміністратор", Role.ADMIN.displayName)
    }

    @Test
    fun `weather daylight percent derives from clouds and is clamped`() {
        assertEquals(100, insight(clouds = 0).daylightPercent)
        assertEquals(66, insight(clouds = 40).daylightPercent)
        assertEquals(15, insight(clouds = 100).daylightPercent)
        assertEquals(5, insight(clouds = 120).daylightPercent)
    }

    @Test
    fun `weather daylight percent is zero at night regardless of clouds`() {
        assertEquals(0, insight(clouds = 0, isDay = false).daylightPercent)
        assertEquals(0, insight(clouds = 100, isDay = false).daylightPercent)
    }

    @Test
    fun `lighting totals derive daily energy and cost from active power`() {
        val totals = LightingTotals(
            totalCount = 3,
            activeCount = 2,
            activePowerW = 270,
            totalPowerW = 350,
        )
        assertEquals(3.24, totals.energyKwhPerDay, 0.0001)
        assertEquals(14.58, totals.costPerDay, 0.0001)
    }

    @Test
    fun `custom daily energy drives default cost`() {
        val totals = LightingTotals(
            totalCount = 1,
            activeCount = 1,
            activePowerW = 100,
            totalPowerW = 100,
            energyKwhPerDay = 2.0,
        )
        assertEquals(9.0, totals.costPerDay, 0.0001)
    }

    @Test
    fun `lighting totals empty constant is neutral`() {
        assertEquals(0, LightingTotals.EMPTY.totalCount)
        assertEquals(0, LightingTotals.EMPTY.activeCount)
        assertEquals(0, LightingTotals.EMPTY.activePowerW)
        assertEquals(0, LightingTotals.EMPTY.totalPowerW)
        assertEquals(0.0, LightingTotals.EMPTY.energyKwhPerDay, 0.0)
        assertEquals(0.0, LightingTotals.EMPTY.costPerDay, 0.0)
    }

    @Test
    fun `light device defaults anchor to Kryvyi Rih center`() {
        val device = LightDevice(id = 1L, name = "Опора", zone = "Вулиця", powerW = 100, isPoweredOn = true)
        assertEquals(LightDevice.DEFAULT_LAT, device.latitude, 0.0)
        assertEquals(LightDevice.DEFAULT_LNG, device.longitude, 0.0)
        assertEquals(0L, device.lastUpdatedAt)
    }

    @Test
    fun `ui error retryability follows status codes and error type`() {
        assertTrue(UiError.Network("немає звʼязку").isRetryable)
        assertFalse(UiError.Network("немає звʼязку", isRetryable = false).isRetryable)
        assertTrue(UiError.Server(code = 500, message = "boom").isRetryable)
        assertTrue(UiError.Server(code = 429, message = "slow down").isRetryable)
        assertFalse(UiError.Server(code = 404, message = "missing").isRetryable)
        assertFalse(UiError.Unauthorized("expired").isRetryable)
        assertFalse(UiError.Validation("bad").isRetryable)
        assertFalse(UiError.Cache("stale").isRetryable)
        assertFalse(UiError.Unknown("?").isRetryable)
    }

    @Test
    fun `domain error exception exposes ui error message`() {
        val error = UiError.Validation("Перевірте поля")
        val exception = DomainErrorException(error)
        assertEquals("Перевірте поля", exception.message)
        assertEquals(error, exception.uiError)
    }

    private fun insight(
        clouds: Int,
        isDay: Boolean = true,
    ): WeatherInsight = WeatherInsight(
        temperatureC = 15.0,
        cloudCoverPercent = clouds,
        isDay = isDay,
        windSpeedKmh = 5.0,
        fetchedAtMillis = 1_000L,
        summary = "test",
    )
}
