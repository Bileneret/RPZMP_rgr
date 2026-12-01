package ua.kpi.iot_lighting.rgr.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import java.time.LocalDate

class EnergyAnalyticsTest {

    private val devices = listOf(
        LightDevice(1L, "Магістраль", "Вулиця", 150, isPoweredOn = true),
        LightDevice(2L, "Парк", "Парк", 85, isPoweredOn = false),
        LightDevice(3L, "ТРЦ", "Паркування", 120, isPoweredOn = true),
    )
    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun `summary has one point per day of the period`() {
        val summary = EnergyAnalytics.summary(devices, days = 14, today = today)
        assertEquals(14, summary.points.size)
        assertEquals(today, summary.points.last().date)
        assertEquals(today.minusDays(13), summary.points.first().date)
    }

    @Test
    fun `total equals sum of daily points`() {
        val summary = EnergyAnalytics.summary(devices, days = 7, today = today)
        val sum = summary.points.sumOf { it.kwh }
        assertEquals(sum, summary.totalKwh, 0.2)
    }

    @Test
    fun `average and peak are consistent with points`() {
        val summary = EnergyAnalytics.summary(devices, days = 7, today = today)
        val values = summary.points.map { it.kwh }
        assertEquals(values.average(), summary.averageKwh, 0.1)
        assertEquals(values.maxOrNull()!!, summary.peakKwh, 0.001)
        assertEquals(values.maxOrNull(), summary.peakDate?.let { summary.points.first { p -> p.date == it }.kwh })
    }

    @Test
    fun `zone totals sum up to the overall total`() {
        val summary = EnergyAnalytics.summary(devices, days = 14, today = today)
        val zonesSum = summary.zones.sumOf { it.kwh }
        assertEquals(summary.totalKwh, zonesSum, 0.5)
    }

    @Test
    fun `calculation is deterministic for the same date`() {
        val first = EnergyAnalytics.summary(devices, days = 7, today = today)
        val second = EnergyAnalytics.summary(devices, days = 7, today = today)
        assertEquals(first.points, second.points)
    }

    @Test
    fun `daily energy is positive and scales with power`() {
        val weak = LightDevice(10L, "Слабкий", "Парк", 40, isPoweredOn = true)
        val strong = LightDevice(11L, "Потужний", "Парк", 160, isPoweredOn = true)
        val weakKwh = EnergyAnalytics.dailyKwh(weak, today)
        val strongKwh = EnergyAnalytics.dailyKwh(strong, today)
        assertTrue(weakKwh > 0.0)
        assertTrue(strongKwh > weakKwh)
    }

    @Test
    fun `empty device list produces zero summary`() {
        val summary = EnergyAnalytics.summary(emptyList(), days = 7, today = today)
        assertEquals(0.0, summary.totalKwh, 0.0)
        assertEquals(0, summary.zones.size)
        assertEquals(7, summary.points.size)
    }

    @Test
    fun `moving average has the same length as the series`() {
        val summary = EnergyAnalytics.summary(devices, days = 30, today = today)
        assertEquals(summary.points.size, summary.movingAverage(7).size)
    }
}
