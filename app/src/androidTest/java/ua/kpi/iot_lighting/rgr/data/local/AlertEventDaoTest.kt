package ua.kpi.iot_lighting.rgr.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

@RunWith(AndroidJUnit4::class)
class AlertEventDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: AlertEventDao

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.alertEventDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun event(title: String, createdAt: Long) = AlertEvent(
        sensorType = SensorType.LIGHT,
        title = title,
        message = "message",
        value = 1500f,
        level = AlertLevel.CRITICAL,
        status = AlertStatus.NEW,
        source = AlertSource.THRESHOLD,
        createdAt = createdAt,
    ).toEntity()

    @Test
    fun insertAndObserveEventsNewestFirst() = runTest {
        dao.insert(event("old", 100L))
        dao.insert(event("new", 200L))
        val events = dao.observeAll().first()
        assertEquals(2, events.size)
        assertEquals("new", events.first().title)
    }

    @Test
    fun statusUpdateIsPersisted() = runTest {
        val id = dao.insert(event("alert", 300L))
        dao.updateStatus(id, AlertStatus.ACKNOWLEDGED.name)
        assertEquals(
            AlertStatus.ACKNOWLEDGED.name,
            dao.observeAll().first().first().status,
        )
    }

    @Test
    fun deleteAllClearsTheJournal() = runTest {
        dao.insert(event("a", 1L))
        dao.insert(event("b", 2L))
        dao.deleteAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun entityMappingKeepsSensorAndLevel() = runTest {
        dao.insert(event("mapped", 400L))
        val domain = dao.observeAll().first().first().toDomain()
        assertEquals(SensorType.LIGHT, domain.sensorType)
        assertEquals(AlertLevel.CRITICAL, domain.level)
        assertEquals(AlertStatus.NEW, domain.status)
    }
}
