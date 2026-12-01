package ua.kpi.iot_lighting.rgr.data.notification

import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent

/**
 * Показ системних сповіщень. Виділено в інтерфейс, щоб журнал подій
 * тестувався без Android і без NotificationManager.
 */
interface AlertNotifier {
    fun ensureChannels()

    fun post(event: AlertEvent, category: AlertCategory)

    fun cancel(eventId: Long)

    /** Планує відкладене нагадування через WorkManager. */
    fun scheduleReminder(delayMs: Long, message: String)
}

/** Дії зі сповіщення (ПЗ18, просунутий рівень). */
object AlertActions {
    const val ACTION_ACKNOWLEDGE = "ua.kpi.iot_lighting.rgr.action.ACKNOWLEDGE"
    const val ACTION_SNOOZE = "ua.kpi.iot_lighting.rgr.action.SNOOZE"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val SNOOZE_MINUTES = 10
}
