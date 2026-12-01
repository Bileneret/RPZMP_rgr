package ua.kpi.iot_lighting.rgr.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.data.local.AlertSettingsStore
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.testing.FakeAlertEventDao
import ua.kpi.iot_lighting.rgr.testing.FakeAlertNotifier
import ua.kpi.iot_lighting.rgr.testing.FakeSharedPreferences

class AlertRepositoryImplTest {

    private val dao = FakeAlertEventDao()
    private val notifier = FakeAlertNotifier()
    private val settingsStore = AlertSettingsStore(FakeSharedPreferences())
    private val repository = AlertRepositoryImpl(dao, settingsStore, notifier)

    private fun event(level: AlertLevel = AlertLevel.CRITICAL) = AlertEvent(
        sensorType = SensorType.LIGHT,
        title = "Перевищення порогу",
        message = "Освітленість вище межі",
        value = 1500f,
        level = level,
        status = AlertStatus.NEW,
        source = AlertSource.THRESHOLD,
    )

    @Test
    fun `raise stores event and posts notification`() = runTest {
        val id = repository.raise(event(), AlertCategory.THRESHOLD)
        assertEquals(1L, id)
        assertEquals(1, dao.items.value.size)
        assertEquals(1, notifier.posted.size)
        assertEquals(id, notifier.posted.first().first.id)
    }

    @Test
    fun `disabled category records event without notification`() = runTest {
        repository.setCategoryEnabled(AlertCategory.THRESHOLD, false)
        repository.raise(event(), AlertCategory.THRESHOLD)
        assertEquals(1, dao.items.value.size)
        assertTrue(notifier.posted.isEmpty())
    }

    @Test
    fun `acknowledge updates status and cancels notification`() = runTest {
        val id = repository.raise(event(), AlertCategory.THRESHOLD)
        repository.acknowledge(id)
        assertEquals(AlertStatus.ACKNOWLEDGED.name, dao.items.value.first().status)
        assertTrue(id in notifier.cancelled)
    }

    @Test
    fun `snooze updates status and schedules ten minute reminder`() = runTest {
        val id = repository.raise(event(), AlertCategory.THRESHOLD)
        repository.snooze(id, minutes = 10)
        assertEquals(AlertStatus.SNOOZED.name, dao.items.value.first().status)
        assertEquals(600_000L, notifier.reminders.first().first)
        assertTrue(notifier.reminders.first().second.contains("10"))
    }

    @Test
    fun `clear removes every event`() = runTest {
        repository.raise(event(), AlertCategory.SERVICE)
        repository.raise(event(), AlertCategory.SERVICE)
        repository.clear()
        assertTrue(dao.items.value.isEmpty())
    }

    @Test
    fun `postTest creates test event in requested category`() = runTest {
        repository.postTest(AlertCategory.REMINDER)
        val stored = dao.items.value.first()
        assertEquals(AlertSource.TEST.name, stored.source)
        assertEquals(AlertCategory.REMINDER, notifier.posted.first().second)
        assertFalse(stored.title.isBlank())
    }

    @Test
    fun `settings toggle is exposed reactively`() = runTest {
        repository.setCategoryEnabled(AlertCategory.SERVICE, false)
        assertFalse(repository.settings.value.isEnabled(AlertCategory.SERVICE))
        repository.setCategoryEnabled(AlertCategory.SERVICE, true)
        assertTrue(repository.settings.value.isEnabled(AlertCategory.SERVICE))
    }
}
