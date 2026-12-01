package ua.kpi.iot_lighting.rgr.ui.viewmodel

import androidx.compose.ui.graphics.Color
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
import ua.kpi.iot_lighting.rgr.data.local.SensorThresholdStore
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorSort
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.testing.FakeAlertRepository
import ua.kpi.iot_lighting.rgr.testing.FakeSensorRepository
import ua.kpi.iot_lighting.rgr.testing.FakeSharedPreferences

@OptIn(ExperimentalCoroutinesApi::class)
class MonitoringViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val prefs = FakeSharedPreferences()
    private val thresholdStore = SensorThresholdStore(prefs)
    private val sensors = FakeSensorRepository()
    private val alerts = FakeAlertRepository()

    private fun viewModel() = MonitoringViewModel(
        sensorRepository = sensors,
        alertsRepository = alerts,
        thresholdStore = thresholdStore,
    )

    @Test
    fun `start and stop delegate to sensor repository`() {
        val vm = viewModel()
        vm.start()
        assertTrue(sensors.started)
        vm.stop()
        assertTrue(sensors.stopped)
    }

    @Test
    fun `readings reach ui state`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        sensors.emit(SensorReading(SensorType.LIGHT, x = 320f, timestamp = 10L))
        assertEquals(320f, vm.state.value.readings[SensorType.LIGHT]?.magnitude)
        assertEquals(1, vm.state.value.tableRows.size)
    }

    @Test
    fun `threshold crossing raises journal event`() = runTest {
        val vm = viewModel()
        sensors.emit(SensorReading(SensorType.LIGHT, x = 3000f, timestamp = 20L))
        assertEquals(1, alerts.raised.size)
        assertEquals(AlertCategory.THRESHOLD, alerts.raised.first().second)
        assertEquals(SensorType.LIGHT, alerts.raised.first().first.sensorType)
    }

    @Test
    fun `value inside threshold does not raise event`() = runTest {
        val vm = viewModel()
        sensors.emit(SensorReading(SensorType.LIGHT, x = 400f, timestamp = 30L))
        assertTrue(alerts.raised.isEmpty())
    }

    @Test
    fun `toggling sensor updates selected set`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.toggleSensor(SensorType.LIGHT)
        assertFalse(SensorType.LIGHT in vm.state.value.selectedSensors)
        vm.toggleSensor(SensorType.LIGHT)
        assertTrue(SensorType.LIGHT in vm.state.value.selectedSensors)
    }

    @Test
    fun `table filters and sorting update rows`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        sensors.emit(SensorReading(SensorType.LIGHT, x = 100f, timestamp = 1L))
        sensors.emit(SensorReading(SensorType.LIGHT, x = 900f, timestamp = 2L))
        sensors.emit(SensorReading(SensorType.ACCELEROMETER, x = 2f, y = 2f, z = 2f, timestamp = 3L))

        vm.setTableTypes(setOf(SensorType.LIGHT))
        vm.setMinMagnitude(200f)
        vm.setSort(SensorSort.VALUE_DESC)

        val rows = vm.state.value.tableRows
        assertEquals(1, rows.size)
        assertEquals(900f, rows.first().value, 0.001f)
    }

    @Test
    fun `threshold change is persisted in store`() = runTest {
        val vm = viewModel()
        val custom = SensorThreshold(SensorType.LIGHT, enabled = true, min = 50f, max = 400f)
        vm.setThreshold(custom)
        assertEquals(50f, thresholdStore.thresholds.value.getValue(SensorType.LIGHT).min)
        assertEquals(400f, thresholdStore.thresholds.value.getValue(SensorType.LIGHT).max)
    }
}
