package ua.kpi.iot_lighting.rgr.data.notification

import android.app.NotificationChannel
import android.os.Build
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import ua.kpi.iot_lighting.rgr.MainActivity
import ua.kpi.iot_lighting.rgr.R
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import java.util.concurrent.TimeUnit

/**
 * Створення каналів і показ сповіщень через NotificationManager.
 *
 * Кожна категорія має власний канал, тому користувач може вимкнути
 * звук або всю категорію в системних налаштуваннях, не втрачаючи інші.
 */
class AndroidAlertNotifier(
    context: Context,
) : AlertNotifier {

    private val appContext = context.applicationContext
    private val manager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannels()
    }

    override fun ensureChannels() {
        // Канали сповіщень з'явилися в Android 8.0 (API 26); на 24-25
        // NotificationCompat працює без каналу.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        AlertCategory.entries.forEach { category ->
            val channel = NotificationChannel(
                category.channelId,
                category.title,
                category.importance,
            ).apply {
                description = category.description
                enableVibration(category == AlertCategory.THRESHOLD)
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun post(event: AlertEvent, category: AlertCategory) {
        val openApp = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            requestCode(event.id, 0),
            openApp,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(appContext, category.channelId)
            .setSmallIcon(R.drawable.ic_stat_light)
            .setContentTitle(event.title)
            .setContentText(event.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(event.message))
            .setPriority(priority(category))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setGroup(GROUP_ALERTS)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(
                0,
                "Підтвердити",
                broadcast(event.id, AlertActions.ACTION_ACKNOWLEDGE, 1),
            )
            .addAction(
                0,
                "Відкласти",
                broadcast(event.id, AlertActions.ACTION_SNOOZE, 2),
            )
            .addAction(0, "Деталі", contentIntent)
            .build()

        manager.notify(notificationId(event.id), notification)
    }

    override fun cancel(eventId: Long) {
        manager.cancel(notificationId(eventId))
    }

    override fun scheduleReminder(delayMs: Long, message: String) {
        val request = OneTimeWorkRequestBuilder<AlertReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                Data.Builder()
                    .putString(AlertReminderWorker.KEY_MESSAGE, message)
                    .build(),
            )
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(
                "reminder_${System.currentTimeMillis()}",
                androidx.work.ExistingWorkPolicy.REPLACE,
                request,
            )
    }

    private fun broadcast(eventId: Long, action: String, actionIndex: Int): PendingIntent {
        val intent = Intent(appContext, AlertActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlertActions.EXTRA_EVENT_ID, eventId)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCode(eventId, actionIndex),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun priority(category: AlertCategory): Int = when (category) {
        AlertCategory.THRESHOLD -> NotificationCompat.PRIORITY_HIGH
        AlertCategory.REMINDER -> NotificationCompat.PRIORITY_DEFAULT
        AlertCategory.SERVICE -> NotificationCompat.PRIORITY_LOW
    }

    private fun notificationId(eventId: Long): Int =
        eventId.toInt().takeIf { it > 0 } ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()

    private fun requestCode(eventId: Long, index: Int): Int =
        ((eventId * 10 + index) % Int.MAX_VALUE).toInt()

    companion object {
        const val GROUP_ALERTS = "iot_lighting_alerts"
    }
}
