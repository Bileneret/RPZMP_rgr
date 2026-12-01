package ua.kpi.iot_lighting.rgr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.data.local.LightDeviceEntity
import ua.kpi.iot_lighting.rgr.data.remote.dto.CurrentWeatherDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LightDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.WeatherResponseDto
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice

class MappersTest {
    @Test
    fun `LightDeviceEntity maps back and forth preserving coordinates and timestamps`() {
        val domain = LightDevice(
            id = 42L,
            name = "Опора #42",
            zone = "Вулиця",
            powerW = 150,
            isPoweredOn = true,
            latitude = 47.915,
            longitude = 33.401,
            lastUpdatedAt = 999_000L,
        )
        val roundTrip = domain.toEntity().toDomain()
        assertEquals(domain, roundTrip)
    }

    @Test
    fun `LightDto falls back to Kryvyi Rih defaults when coordinates omitted`() {
        val dto = LightDto(id = 7L, name = " Новий ", zone = " Фасад ", powerW = 90, isPoweredOn = false)
        val entity = dto.toEntity(nowMillis = 123_456L)
        assertEquals("Новий", entity.name)
        assertEquals("Фасад", entity.zone)
        assertEquals(LightDevice.DEFAULT_LAT, entity.latitude, 0.0001)
        assertEquals(LightDevice.DEFAULT_LNG, entity.longitude, 0.0001)
        assertEquals(123_456L, entity.lastUpdatedAt)
        assertEquals(LightDeviceEntity::class, entity::class)
    }

    @Test
    fun `WeatherResponseDto maps night and cloudiness accurately`() {
        val dto = WeatherResponseDto(
            current = CurrentWeatherDto(
                temperatureC = 6.4,
                cloudCoverPercent = 85,
                isDay = 0,
                windSpeedKmh = 12.5,
            ),
        )
        val insight = dto.toDomain(nowMillis = 55_000L)
        assertFalse(insight.isDay)
        assertEquals(85, insight.cloudCoverPercent)
        assertTrue(insight.summary.contains("Темний час доби"))
    }

    @Test
    fun `LightDto trims text clamps negative power and keeps provided geo data`() {
        val dto = LightDto(
            id = 9L,
            name = "  Лампа  ",
            zone = "  Парк  ",
            powerW = -25,
            isPoweredOn = true,
            latitude = 47.9001,
            longitude = 33.4002,
            lastUpdatedAt = 777L,
        )

        val entity = dto.toEntity(nowMillis = 1L)

        assertEquals("Лампа", entity.name)
        assertEquals("Парк", entity.zone)
        assertEquals(0, entity.powerW)
        assertEquals(47.9001, entity.latitude, 0.0)
        assertEquals(33.4002, entity.longitude, 0.0)
        assertEquals(777L, entity.lastUpdatedAt)
    }

    @Test
    fun `LightDto toDomain preserves every field`() {
        val dto = LightDto(11L, "Опора", "Фасад", 150, false, 47.91, 33.39, 500L)

        val device = dto.toDomain(nowMillis = 9_999L)

        assertEquals(11L, device.id)
        assertEquals("Опора", device.name)
        assertEquals("Фасад", device.zone)
        assertEquals(150, device.powerW)
        assertFalse(device.isPoweredOn)
        assertEquals(47.91, device.latitude, 0.0)
        assertEquals(33.39, device.longitude, 0.0)
        assertEquals(500L, device.lastUpdatedAt)
    }

    @Test
    fun `WeatherResponseDto without current block uses neutral defaults`() {
        val insight = WeatherResponseDto(current = null).toDomain(nowMillis = 42L)

        assertEquals(0.0, insight.temperatureC, 0.0)
        assertEquals(0, insight.cloudCoverPercent)
        assertTrue(insight.isDay)
        assertEquals(0.0, insight.windSpeedKmh, 0.0)
        assertEquals(42L, insight.fetchedAtMillis)
        assertEquals("Ясна світла пора · 0°C · хмарність 0%", insight.summary)
    }

    @Test
    fun `weather cloud cover is clamped and summary reflects sky state`() {
        val overcast = WeatherResponseDto(
            current = CurrentWeatherDto(temperatureC = 12.6, cloudCoverPercent = 150, isDay = 1),
        ).toDomain(nowMillis = 1L)
        assertEquals(100, overcast.cloudCoverPercent)
        assertTrue(overcast.summary.contains("Щільна хмарність"))
        assertTrue(overcast.summary.contains("13°C"))

        val clear = WeatherResponseDto(
            current = CurrentWeatherDto(temperatureC = 3.2, cloudCoverPercent = -20, isDay = 1),
        ).toDomain(nowMillis = 1L)
        assertEquals(0, clear.cloudCoverPercent)
        assertTrue(clear.summary.contains("Ясна світла пора"))

        val night = WeatherResponseDto(
            current = CurrentWeatherDto(temperatureC = 5.0, cloudCoverPercent = 55, isDay = 0),
        ).toDomain(nowMillis = 1L)
        assertFalse(night.isDay)
        assertEquals(0, night.daylightPercent)
        assertTrue(night.summary.contains("Темний час доби"))
    }
}
