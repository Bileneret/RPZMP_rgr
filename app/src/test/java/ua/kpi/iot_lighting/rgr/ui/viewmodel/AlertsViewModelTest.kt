package ua.kpi.iot_lighting.rgr.ui.viewmodel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.MainDispatcherRule
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.testing.FakeAlertRepository

@OptIn(ExperimentalCoroutinesApi::class)
class AlertsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAlertRepository()

    private fun viewModel() = AlertsViewModel(repository)

    private fun sampleEvent() = AlertEvent(
        sensorType = null,
        title = "Тест",
        message = "Подія",
        value = null,
        level = AlertLevel.INFO,
        status = AlertStatus.NEW,
        source = AlertSource.TEST,
    )

    @Test
    fun `events appear in state and new counter updates`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        repository.raise(sampleEvent(), AlertCategory.SERVICE)
        assertEquals(1, vm.state.value.events.size)
        assertEquals(1, vm.state.value.newCount)
    }

    @Test
    fun `acknowledge delegates to repository`() = runTest {
        val vm = viewModel()
        vm.acknowledge(5L)
        assertEquals(listOf(5L), repository.acknowledged)
    }

    @Test
    fun `snooze passes minutes to repository`() = runTest {
        val vm = viewModel()
        vm.snooze(7L, minutes = 15)
        assertEquals(7L to 15, repository.snoozed.first())
    }

    @Test
    fun `category toggle changes settings`() = runTest {
        val vm = viewModel()
        vm.setCategoryEnabled(AlertCategory.REMINDER, false)
        assertFalse(repository.settings.value.isEnabled(AlertCategory.REMINDER))
    }

    @Test
    fun `schedule reminder stores pending minutes`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.scheduleReminder(10)
        assertEquals(10, vm.state.value.lastScheduledMinutes)
        assertEquals(10, repository.scheduled?.first)
        assertTrue(repository.scheduled!!.second.isNotBlank())
    }

    @Test
    fun `test notification is posted to selected category`() = runTest {
        val vm = viewModel()
        vm.postTest(AlertCategory.THRESHOLD)
        assertEquals(listOf(AlertCategory.THRESHOLD), repository.tests)
    }

    @Test
    fun `clear all empties the journal`() = runTest {
        val vm = viewModel()
        vm.clearAll()
        assertTrue(repository.cleared)
    }
}
