package ua.kpi.iot_lighting.rgr.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

class ThresholdEngineTest {

    private val lightThreshold = SensorThreshold(
        type = SensorType.LIGHT,
        enabled = true,
        min = 5f,
        max = 1200f,
    )

    private fun lightReading(lux: Float, at: Long = 1_000L) =
        SensorReading(SensorType.LIGHT, x = lux, timestamp = at)

    @Test
    fun `disabled threshold never produces an alert`() {
        val engine = ThresholdEngine()
        val threshold = lightThreshold.copy(enabled = false)
        assertNull(engine.evaluate(lightReading(5000f), threshold))
    }

    @Test
    fun `value inside range produces no alert`() {
        val engine = ThresholdEngine()
        assertNull(engine.evaluate(lightReading(300f), lightThreshold))
    }

    @Test
    fun `slight overflow is a warning and strong overflow is critical`() {
        val engine = ThresholdEngine(cooldownMs = 0L)
        val warning = engine.evaluate(lightReading(1250f), lightThreshold)
        val critical = engine.evaluate(lightReading(5000f), lightThreshold)
        assertEquals(AlertLevel.WARNING, warning)
        assertEquals(AlertLevel.CRITICAL, critical)
    }
    @Test
    fun `value below minimum triggers a critical alert`() {
        val engine = ThresholdEngine()
        val level = engine.evaluate(lightReading(0.5f), lightThreshold)
        assertEquals(AlertLevel.CRITICAL, level)
    }

    @Test
    fun `cooldown suppresses repeated alerts for the same sensor`() {
        val engine = ThresholdEngine(cooldownMs = 30_000L)
        val first = engine.evaluate(lightReading(4000f), lightThreshold, now = 1_000L)
        val second = engine.evaluate(lightReading(4000f), lightThreshold, now = 5_000L)
        val third = engine.evaluate(lightReading(4000f), lightThreshold, now = 40_000L)
        assertEquals(AlertLevel.CRITICAL, first)
        assertNull(second)
        assertEquals(AlertLevel.CRITICAL, third)
    }

    @Test
    fun `reset allows a new alert immediately`() {
        val engine = ThresholdEngine(cooldownMs = 60_000L)
        engine.evaluate(lightReading(4000f), lightThreshold, now = 1_000L)
        engine.reset(SensorType.LIGHT)
        val next = engine.evaluate(lightReading(4000f), lightThreshold, now = 2_000L)
        assertEquals(AlertLevel.CRITICAL, next)
    }

    @Test
    fun `describe mentions metric unit and limit`() {
        val engine = ThresholdEngine()
        val text = engine.describe(lightReading(1500f), lightThreshold, AlertLevel.WARNING)
        assertTrue(text.contains("Освітленість"))
        assertTrue(text.contains("лк"))
        assertTrue(text.contains("1200"))
    }
}
