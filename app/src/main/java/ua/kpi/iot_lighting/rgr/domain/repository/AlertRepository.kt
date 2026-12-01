package ua.kpi.iot_lighting.rgr.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertSettings

/**
 * Журнал подій і налаштування сповіщень (ПЗ18).
 */
interface AlertRepository {
    val settings: StateFlow<AlertSettings>

    fun observeEvents(): Flow<List<AlertEvent>>

    /** Зберігає подію і, якщо категорія ввімкнена, показує сповіщення. */
    suspend fun raise(event: AlertEvent, category: AlertCategory): Long

    suspend fun acknowledge(id: Long)

    suspend fun snooze(id: Long, minutes: Int = 10)

    suspend fun clear()

    fun setCategoryEnabled(category: AlertCategory, enabled: Boolean)

    /** Планує нагадування через WorkManager на [minutes] хвилин. */
    suspend fun scheduleReminder(minutes: Int, message: String)

    /** Показує тестове сповіщення вибраної категорії. */
    suspend fun postTest(category: AlertCategory)
}
