package ua.kpi.iot_lighting.rgr.ui.viewmodel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.MainDispatcherRule
import ua.kpi.iot_lighting.rgr.domain.logic.EnergyAnalytics
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import ua.kpi.iot_lighting.rgr.domain.repository.EnergyRepository
import ua.kpi.iot_lighting.rgr.testing.FakeLightingRepository
import ua.kpi.iot_lighting.rgr.ui.components.EnergyChartMode
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val devices = listOf(
        LightDevice(1L, "Магістраль", "Вулиця", 150, isPoweredOn = true),
        LightDevice(2L, "Парк", "Парк", 80, isPoweredOn = false),
    )
    private val today = LocalDate.of(2026, 12, 1)
    private val lighting = FakeLightingRepository()

    private val energy = object : EnergyRepository {
        val requested = mutableListOf<Int>()
        override fun observeSummary(days: Int): Flow<EnergySummary> {
            requested += days
            return flowOf(EnergyAnalytics.summary(devices, days, today))
        }
    }

    private fun viewModel() = AnalyticsViewModel(energy, lighting)

    @Test
    fun `initial state uses default period and combo mode`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(EnergyAnalytics.DEFAULT_DAYS, vm.state.value.days)
        assertEquals(EnergyChartMode.COMBO, vm.state.value.mode)
        assertTrue(vm.state.value.summary != null)
    }

    @Test
    fun `period change requests new range`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.setPeriod(30)
        assertEquals(30, vm.state.value.days)
        assertEquals(30, vm.state.value.summary?.days)
        assertTrue(30 in energy.requested)
    }

    @Test
    fun `unsupported period is ignored`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.setPeriod(5)
        assertEquals(EnergyAnalytics.DEFAULT_DAYS, vm.state.value.days)
    }

    @Test
    fun `mode change is reflected in state`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.setMode(EnergyChartMode.BAR)
        assertEquals(EnergyChartMode.BAR, vm.state.value.mode)
    }

    @Test
    fun `empty device cache triggers one sync on start`() = runTest {
        viewModel()
        assertEquals(1, lighting.syncCount)
    }

    @Test
    fun `sync now calls repository`() = runTest {
        val vm = viewModel()
        vm.syncNow()
        assertEquals(2, lighting.syncCount)
    }
}
