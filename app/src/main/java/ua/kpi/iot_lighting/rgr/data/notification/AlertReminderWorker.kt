package ua.kpi.iot_lighting.rgr.data.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ua.kpi.iot_lighting.rgr.RgrApplication
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus

/**
 * Відкладене нагадування (ПЗ18): WorkManager спрацьовує навіть якщо
 * застосунок закритий, створює подію в журналі й показує сповіщення.
 */
class AlertReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val message = inputData.getString(KEY_MESSAGE) ?: DEFAULT_MESSAGE
        val container = (applicationContext as RgrApplication).container
        container.alertsRepository.raise(
            event = AlertEvent(
                sensorType = null,
                title = "Нагадування про обслуговування",
                message = message,
                value = null,
                level = AlertLevel.INFO,
                status = AlertStatus.NEW,
                source = AlertSource.SCHEDULED,
            ),
            category = AlertCategory.REMINDER,
        )
        return Result.success()
    }

    companion object {
        const val KEY_MESSAGE = "message"
        const val DEFAULT_MESSAGE = "Запланований огляд вузлів освітлення"
    }
}
