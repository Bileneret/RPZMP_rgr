package ua.kpi.iot_lighting.rgr.domain.logic

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.LightingTotals

@OptIn(ExperimentalCoroutinesApi::class)
class PowerSimulatorTest {
    @Test
    fun `livePowerW emits 0 when activePowerW is 0 and updates immediately when base changes`() = runTest {
        val totals = MutableStateFlow(LightingTotals(totalCount = 2, activeCount = 0, activePowerW = 0, totalPowerW = 200))
        val sequence = listOf(0.95, 1.05, 1.00).iterator()
        val simulator = PowerSimulator(
            baseTotalsFlow = totals,
            scope = backgroundScope,
            intervalMs = 3_000L,
            jitterFactor = { if (sequence.hasNext()) sequence.next() else 1.02 },
        )

        runCurrent()
        assertEquals(0, simulator.livePowerW.value)

        totals.value = LightingTotals(totalCount = 2, activeCount = 2, activePowerW = 200, totalPowerW = 200)
        runCurrent()
        assertEquals(190, simulator.livePowerW.value)

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(210, simulator.livePowerW.value)

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(200, simulator.livePowerW.value)
    }

    @Test
    fun `default jitter stays within five percent bounds`() = runTest {
        val totals = MutableStateFlow(LightingTotals(totalCount = 1, activeCount = 1, activePowerW = 1000, totalPowerW = 1000))
        val simulator = PowerSimulator(
            baseTotalsFlow = totals,
            scope = backgroundScope,
            intervalMs = 3_000L,
        )
        runCurrent()
        repeat(10) {
            val reading = simulator.livePowerW.value
            assertTrue("Expected reading $reading in 950..1050", reading in 950..1050)
            advanceTimeBy(3_000L)
            runCurrent()
        }
    }

    @Test
    fun `non-positive active power collapses live flow to zero`() = runTest {
        val totals = MutableStateFlow(
            LightingTotals(totalCount = 2, activeCount = 0, activePowerW = 0, totalPowerW = 200),
        )
        val simulator = PowerSimulator(
            baseTotalsFlow = totals,
            scope = backgroundScope,
            intervalMs = 3_000L,
            jitterFactor = { 1.0 },
        )

        runCurrent()
        assertEquals(0, simulator.livePowerW.value)

        totals.value = totals.value.copy(activePowerW = -50)
        runCurrent()
        assertEquals(0, simulator.livePowerW.value)
    }

    @Test
    fun `jitter result is coerced to at least one watt`() = runTest {
        val totals = MutableStateFlow(
            LightingTotals(totalCount = 1, activeCount = 1, activePowerW = 100, totalPowerW = 100),
        )
        val simulator = PowerSimulator(
            baseTotalsFlow = totals,
            scope = backgroundScope,
            intervalMs = 3_000L,
            jitterFactor = { 0.0 },
        )

        runCurrent()

        assertEquals(1, simulator.livePowerW.value)
    }

    @Test
    fun `unchanged active power does not restart telemetry tick`() = runTest {
        var jitterCalls = 0
        val totals = MutableStateFlow(
            LightingTotals(totalCount = 1, activeCount = 1, activePowerW = 100, totalPowerW = 100),
        )
        val simulator = PowerSimulator(
            baseTotalsFlow = totals,
            scope = backgroundScope,
            intervalMs = 3_000L,
            jitterFactor = {
                jitterCalls += 1
                1.0
            },
        )

        runCurrent()
        assertEquals(1, jitterCalls)

        // Зміна кількості вузлів без зміни активної потужності не перезапускає потік
        totals.value = totals.value.copy(totalCount = 5, totalPowerW = 999)
        runCurrent()
        assertEquals(1, jitterCalls)

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(2, jitterCalls)
        assertEquals(100, simulator.livePowerW.value)
    }
}
