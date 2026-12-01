package ua.kpi.iot_lighting.rgr.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import ua.kpi.iot_lighting.rgr.domain.model.WeatherInsight

class LightingAdvisorTest {
    private val sampleDevices = listOf(
        LightDevice(1L, "Lamp 1", "Вулиця", 120, isPoweredOn = true),
        LightDevice(2L, "Lamp 2", "Парк", 80, isPoweredOn = false),
        LightDevice(3L, "Lamp 3", "Фасад", 150, isPoweredOn = true),
    )

    @Test
    fun `computeTotals aggregates active power and daily energy forecast accurately`() {
        val totals = LightingAdvisor.computeTotals(sampleDevices)
        assertEquals(3, totals.totalCount)
        assertEquals(2, totals.activeCount)
        assertEquals(270, totals.activePowerW)
        assertEquals(350, totals.totalPowerW)
        // 270 Вт * 12 год / 1000 = 3.24 кВт·год; * 4.5 грн = 14.58 грн
        assertEquals(3.24, totals.energyKwhPerDay, 0.001)
        assertEquals(14.58, totals.costPerDay, 0.001)
    }

    @Test
    fun `recommendation warns during bright daylight with active lamps`() {
        val totals = LightingAdvisor.computeTotals(sampleDevices)
        val clearDay = WeatherInsight(
            temperatureC = 18.0,
            cloudCoverPercent = 15,
            isDay = true,
            windSpeedKmh = 6.0,
            fetchedAtMillis = 1000L,
            summary = "Ясно",
        )
        assertTrue(clearDay.daylightPercent > 80)
        val message = LightingAdvisor.recommendation(totals, clearDay)
        assertTrue(message.contains("пригасити"))
    }

    @Test
    fun `recommendation handles empty device list`() {
        val totals = LightingAdvisor.computeTotals(emptyList())
        val message = LightingAdvisor.recommendation(totals, null)
        assertTrue(message.contains("порожній"))
    }

    @Test
    fun `computeTotals on empty list yields zero totals`() {
        val totals = LightingAdvisor.computeTotals(emptyList())

        assertEquals(0, totals.totalCount)
        assertEquals(0, totals.activeCount)
        assertEquals(0, totals.activePowerW)
        assertEquals(0, totals.totalPowerW)
        assertEquals(0.0, totals.energyKwhPerDay, 0.0)
        assertEquals(0.0, totals.costPerDay, 0.0)
    }

    @Test
    fun `recommendation without weather summarizes current load`() {
        val partiallyOn = LightingAdvisor.computeTotals(sampleDevices)
        val partiallyOnMessage = LightingAdvisor.recommendation(partiallyOn, null)
        assertTrue(partiallyOnMessage.contains("Працює 2 із 3"))
        assertTrue(partiallyOnMessage.contains("270 Вт"))

        val allOff = LightingAdvisor.computeTotals(sampleDevices.map { it.copy(isPoweredOn = false) })
        val allOffMessage = LightingAdvisor.recommendation(allOff, null)
        assertTrue(allOffMessage.contains("Усі світильники вимкнено"))
    }

    @Test
    fun `night recommendations cover dark streets and high night load`() {
        val night = weather(isDay = false, clouds = 90)
        val allOff = LightingAdvisor.computeTotals(sampleDevices.map { it.copy(isPoweredOn = false) })

        assertTrue(LightingAdvisor.recommendation(allOff, night).contains("Темний час доби"))

        val heavyNight = LightingAdvisor.computeTotals(
            listOf(
                LightDevice(1L, "Lamp 1", "Вулиця", 400, isPoweredOn = true),
                LightDevice(2L, "Lamp 2", "Парк", 300, isPoweredOn = true),
            ),
        )
        val heavyMessage = LightingAdvisor.recommendation(heavyNight, night)
        assertTrue(heavyMessage.contains("Нічний режим"))
        assertTrue(heavyMessage.contains("700 Вт"))
    }

    @Test
    fun `overcast day with lamps off asks to check service zones`() {
        val overcast = weather(isDay = true, clouds = 80)
        val allOff = LightingAdvisor.computeTotals(sampleDevices.map { it.copy(isPoweredOn = false) })

        val message = LightingAdvisor.recommendation(allOff, overcast)

        assertTrue(message.contains("Щільна хмарність"))
        assertTrue(message.contains("перевірте"))
    }

    @Test
    fun `moderately cloudy day falls back to balanced message`() {
        val totals = LightingAdvisor.computeTotals(sampleDevices)
        val message = LightingAdvisor.recommendation(totals, weather(isDay = true, clouds = 55))

        assertTrue(message.contains("Оптимальний баланс"))
        assertTrue(message.contains("2/3"))
    }

    @Test
    fun `empty catalog message takes precedence over weather`() {
        val totals = LightingAdvisor.computeTotals(emptyList())
        val message = LightingAdvisor.recommendation(totals, weather(isDay = false, clouds = 100))

        assertTrue(message.contains("порожній"))
    }

    private fun weather(
        isDay: Boolean,
        clouds: Int,
    ): WeatherInsight = WeatherInsight(
        temperatureC = 10.0,
        cloudCoverPercent = clouds,
        isDay = isDay,
        windSpeedKmh = 5.0,
        fetchedAtMillis = 1_000L,
        summary = "test",
    )
}
