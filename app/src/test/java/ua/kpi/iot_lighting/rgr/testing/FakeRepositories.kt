package ua.kpi.iot_lighting.rgr.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ua.kpi.iot_lighting.rgr.data.local.AlertEventDao
import ua.kpi.iot_lighting.rgr.data.local.AlertEventEntity
import ua.kpi.iot_lighting.rgr.data.notification.AlertNotifier
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertSettings
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.domain.repository.AlertRepository
import ua.kpi.iot_lighting.rgr.domain.repository.LightingRepository
import ua.kpi.iot_lighting.rgr.domain.repository.SensorRepository

/** Кероване джерело сенсорів для тестів ViewModel. */
class FakeSensorRepository(
    override val available: Set<SensorType> = setOf(
        SensorType.LIGHT,
        SensorType.ACCELEROMETER,
    ),
) : SensorRepository {
    val readingsFlow = MutableStateFlow<Map<SensorType, SensorReading>>(emptyMap())
    override val readings: StateFlow<Map<SensorType, SensorReading>> = readingsFlow

    val historyFlow = MutableStateFlow<Map<SensorType, List<SensorReading>>>(emptyMap())
    override val history: StateFlow<Map<SensorType, List<SensorReading>>> = historyFlow

    val temperatureFlow = MutableStateFlow<Float?>(null)
    override val deviceTemperatureC: StateFlow<Float?> = temperatureFlow

    val batteryFlow = MutableStateFlow<Int?>(null)
    override val batteryLevel: StateFlow<Int?> = batteryFlow

    var started = false
    var stopped = false

    override fun start() {
        started = true
    }

    override fun stop() {
        stopped = true
    }

    fun emit(reading: SensorReading) {
        readingsFlow.value = readingsFlow.value + (reading.type to reading)
        val history = historyFlow.value[reading.type].orEmpty() + reading
        historyFlow.value = historyFlow.value + (reading.type to history)
    }
}

/** Журнал подій у пам'яті для тестів ViewModel. */
class FakeAlertRepository : AlertRepository {
    private val settingsFlow = MutableStateFlow(AlertSettings())
    override val settings: StateFlow<AlertSettings> = settingsFlow

    val eventsFlow = MutableStateFlow<List<AlertEvent>>(emptyList())
    val raised = mutableListOf<Pair<AlertEvent, AlertCategory>>()
    val acknowledged = mutableListOf<Long>()
    val snoozed = mutableListOf<Pair<Long, Int>>()
    var cleared = false
    var scheduled: Pair<Int, String>? = null
    val tests = mutableListOf<AlertCategory>()

    override fun observeEvents(): Flow<List<AlertEvent>> = eventsFlow

    override suspend fun raise(event: AlertEvent, category: AlertCategory): Long {
        val id = (eventsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1
        val stored = event.copy(id = id)
        eventsFlow.value = eventsFlow.value + stored
        raised += stored to category
        return id
    }

    override suspend fun acknowledge(id: Long) {
        acknowledged += id
        eventsFlow.value = eventsFlow.value.map {
            if (it.id == id) it.copy(status = ua.kpi.iot_lighting.rgr.domain.model.AlertStatus.ACKNOWLEDGED) else it
        }
    }

    override suspend fun snooze(id: Long, minutes: Int) {
        snoozed += id to minutes
        eventsFlow.value = eventsFlow.value.map {
            if (it.id == id) it.copy(status = ua.kpi.iot_lighting.rgr.domain.model.AlertStatus.SNOOZED) else it
        }
    }

    override suspend fun clear() {
        cleared = true
        eventsFlow.value = emptyList()
    }

    override fun setCategoryEnabled(category: AlertCategory, enabled: Boolean) {
        settingsFlow.value = settingsFlow.value.with(category, enabled)
    }

    override suspend fun scheduleReminder(minutes: Int, message: String) {
        scheduled = minutes to message
    }

    override suspend fun postTest(category: AlertCategory) {
        tests += category
        raise(
            AlertEvent(
                sensorType = null,
                title = "Тест",
                message = "Тестове сповіщення",
                value = null,
                level = ua.kpi.iot_lighting.rgr.domain.model.AlertLevel.INFO,
                status = ua.kpi.iot_lighting.rgr.domain.model.AlertStatus.NEW,
                source = ua.kpi.iot_lighting.rgr.domain.model.AlertSource.TEST,
            ),
            category,
        )
    }
}

/** DAO журналу в пам'яті. */
class FakeAlertEventDao : AlertEventDao {
    val items = MutableStateFlow<List<AlertEventEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<AlertEventEntity>> = items

    override suspend fun insert(event: AlertEventEntity): Long {
        val id = nextId++
        items.value = listOf(event.copy(id = id)) + items.value
        return id
    }

    override suspend fun updateStatus(id: Long, status: String) {
        items.value = items.value.map { if (it.id == id) it.copy(status = status) else it }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }
}

/** Нотифікатор-заглушка: фіксує виклики без Android. */
class FakeAlertNotifier : AlertNotifier {
    val posted = mutableListOf<Pair<AlertEvent, AlertCategory>>()
    val cancelled = mutableListOf<Long>()
    val reminders = mutableListOf<Pair<Long, String>>()
    var channelsEnsured = false

    override fun ensureChannels() {
        channelsEnsured = true
    }

    override fun post(event: AlertEvent, category: AlertCategory) {
        posted += event to category
    }

    override fun cancel(eventId: Long) {
        cancelled += eventId
    }

    override fun scheduleReminder(delayMs: Long, message: String) {
        reminders += delayMs to message
    }
}

/** Мінімальний репозиторій світильників для тестів аналітики. */
class FakeLightingRepository(
    private val devicesFlow: MutableStateFlow<List<LightDevice>> = MutableStateFlow(emptyList()),
) : LightingRepository {
    var syncCount = 0
    var failSync = false

    override fun observeDevices(): Flow<List<LightDevice>> = devicesFlow

    override suspend fun syncDevices(): Result<Unit> {
        syncCount += 1
        return if (failSync) Result.failure(IllegalStateException("sync failed")) else Result.success(Unit)
    }

    override suspend fun setPower(id: Long, poweredOn: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun addDevice(
        name: String,
        zone: String,
        powerW: Int,
        latitude: Double,
        longitude: Double,
    ): Result<LightDevice> = Result.failure(UnsupportedOperationException())

    override suspend fun deleteDevice(id: Long): Result<Unit> = Result.success(Unit)

    override suspend fun lastSyncedAtMillis(): Long? = null

    override suspend fun clearLocalCache() = Unit

    override suspend fun faultMode(): Result<String> = Result.success("none")

    override suspend fun setFaultMode(mode: String): Result<Unit> = Result.success(Unit)

    fun setDevices(devices: List<LightDevice>) {
        devicesFlow.value = devices
    }
}
