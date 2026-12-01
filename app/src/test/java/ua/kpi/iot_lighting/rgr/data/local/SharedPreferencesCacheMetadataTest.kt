package ua.kpi.iot_lighting.rgr.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.WeatherInsight
import ua.kpi.iot_lighting.rgr.testing.FakeSharedPreferences

class SharedPreferencesCacheMetadataTest {

    private val prefs = FakeSharedPreferences()
    private val metadata = SharedPreferencesCacheMetadata(prefs)

    @Test
    fun `sync timestamp roundtrip and clear`() {
        assertNull(metadata.lastSyncedAtMillis())

        metadata.markSyncedNow(123_456L)
        assertEquals(123_456L, metadata.lastSyncedAtMillis())

        metadata.clearSyncTimestamp()
        assertNull(metadata.lastSyncedAtMillis())
    }

    @Test
    fun `non-positive timestamps are treated as absent`() {
        metadata.markSyncedNow(0L)
        assertNull(metadata.lastSyncedAtMillis())

        metadata.markSyncedNow(-5L)
        assertNull(metadata.lastSyncedAtMillis())
    }

    @Test
    fun `weather cache roundtrip preserves every field`() {
        val insight = WeatherInsight(
            temperatureC = 12.5,
            cloudCoverPercent = 40,
            isDay = true,
            windSpeedKmh = 7.5,
            fetchedAtMillis = 1_000L,
            summary = "Мінлива хмарність · 13°C · хмарність 40%",
        )

        metadata.saveWeatherCache(insight)

        assertEquals(insight, metadata.readWeatherCache())
    }

    @Test
    fun `corrupted weather json is ignored`() {
        prefs.edit().putString("last_weather_insight", "{not-json").apply()

        assertNull(metadata.readWeatherCache())
    }

    @Test
    fun `missing weather cache returns null`() {
        assertNull(metadata.readWeatherCache())
    }

    @Test
    fun `clearAll removes timestamp and weather snapshot`() {
        metadata.markSyncedNow(1_000L)
        metadata.saveWeatherCache(
            WeatherInsight(
                temperatureC = 5.0,
                cloudCoverPercent = 80,
                isDay = false,
                windSpeedKmh = 3.0,
                fetchedAtMillis = 500L,
                summary = "Темний час доби",
            ),
        )

        metadata.clearAll()

        assertNull(metadata.lastSyncedAtMillis())
        assertNull(metadata.readWeatherCache())
    }
}
