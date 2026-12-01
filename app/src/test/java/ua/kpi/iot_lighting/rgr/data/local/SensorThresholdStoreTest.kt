package ua.kpi.iot_lighting.rgr.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.testing.FakeSharedPreferences

class SensorThresholdStoreTest {

    private val prefs = FakeSharedPreferences()
    private val store = SensorThresholdStore(prefs)

    @Test
    fun `defaults are available for every sensor`() {
        val thresholds = store.thresholds.value
        assertEquals(SensorType.entries.toSet(), thresholds.keys)
        assertTrue(thresholds.getValue(SensorType.LIGHT).enabled)
    }

    @Test
    fun `update persists values between store instances`() {
        store.update(
            SensorThreshold(SensorType.ACCELEROMETER, enabled = true, min = 1f, max = 20f),
        )
        val restarted = SensorThresholdStore(prefs)
        val loaded = restarted.thresholds.value.getValue(SensorType.ACCELEROMETER)
        assertEquals(1f, loaded.min, 0.001f)
        assertEquals(20f, loaded.max, 0.001f)
        assertTrue(loaded.enabled)
    }

    @Test
    fun `reset returns defaults`() {
        store.update(
            SensorThreshold(SensorType.LIGHT, enabled = false, min = 1f, max = 50f),
        )
        store.reset(SensorType.LIGHT)
        val loaded = store.thresholds.value.getValue(SensorType.LIGHT)
        assertEquals(SensorThreshold.defaults(SensorType.LIGHT), loaded)
        assertFalse(prefs.contains("threshold_light_min"))
    }

    @Test
    fun `bounds and steps are positive`() {
        SensorType.entries.forEach { type ->
            val bounds = SensorThreshold.bounds(type)
            assertTrue(bounds.endInclusive > bounds.start)
            assertTrue(SensorThreshold.step(type) > 0f)
        }
    }
}
