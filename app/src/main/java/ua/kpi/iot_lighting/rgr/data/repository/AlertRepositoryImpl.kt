package ua.kpi.iot_lighting.rgr.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import ua.kpi.iot_lighting.rgr.data.local.AlertEventDao
import ua.kpi.iot_lighting.rgr.data.local.AlertSettingsStore
import ua.kpi.iot_lighting.rgr.data.local.toDomain
import ua.kpi.iot_lighting.rgr.data.local.toEntity
import ua.kpi.iot_lighting.rgr.data.notification.AlertNotifier
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSettings
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.repository.AlertRepository

/**
 * Журнал подій поверх Room + системні сповіщення.
 *
 * Порядок дій навмисний: спочатку подія пишеться в базу, потім показується
 * сповіщення. Так навіть якщо користувач вимкнув канал, історія не губиться,
 * а екран сповіщень лишається єдиним джерелом правди.
 */
class AlertRepositoryImpl(
    private val dao: AlertEventDao,
    private val settingsStore: AlertSettingsStore,
    private val notifier: AlertNotifier,
) : AlertRepository {

    override val settings: StateFlow<AlertSettings> = settingsStore.settings

    override fun observeEvents(): Flow<List<AlertEvent>> =
        dao.observeAll().map { events -> events.map { it.toDomain() } }

    override suspend fun raise(event: AlertEvent, category: AlertCategory): Long {
        val id = dao.insert(event.copy(id = 0L).toEntity())
        val stored = event.copy(id = id)
        if (settings.value.isEnabled(category)) {
            notifier.post(stored, category)
        }
        return id
    }

    override suspend fun acknowledge(id: Long) {
        dao.updateStatus(id, AlertStatus.ACKNOWLEDGED.name)
        notifier.cancel(id)
    }

    override suspend fun snooze(id: Long, minutes: Int) {
        dao.updateStatus(id, AlertStatus.SNOOZED.name)
        notifier.cancel(id)
        notifier.scheduleReminder(
            delayMs = minutes * 60_000L,
            message = "Подію відкладено на $minutes хв. Перевірте стан вузлів освітлення.",
        )
    }

    override suspend fun clear() {
        dao.deleteAll()
    }

    override fun setCategoryEnabled(category: AlertCategory, enabled: Boolean) {
        settingsStore.setEnabled(category, enabled)
    }

    override suspend fun scheduleReminder(minutes: Int, message: String) {
        notifier.scheduleReminder(minutes * 60_000L, message)
    }

    override suspend fun postTest(category: AlertCategory) {
        val event = AlertEvent(
            sensorType = null,
            title = "Тестове сповіщення",
            message = "Канал «${category.title}» працює. Це перевірка доставки.",
            value = null,
            level = when (category) {
                AlertCategory.THRESHOLD -> AlertLevel.WARNING
                AlertCategory.REMINDER, AlertCategory.SERVICE -> AlertLevel.INFO
            },
            status = AlertStatus.NEW,
            source = AlertSource.TEST,
        )
        raise(event, category)
    }
}
