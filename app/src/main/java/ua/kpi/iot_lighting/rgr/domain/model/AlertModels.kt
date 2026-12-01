package ua.kpi.iot_lighting.rgr.domain.model

/** Рівень важливості події: визначає канал і пріоритет сповіщення (ПЗ18). */
enum class AlertLevel {
    INFO,
    WARNING,
    CRITICAL,
}

/** Стан події в журналі застосунку. */
enum class AlertStatus {
    NEW,
    ACKNOWLEDGED,
    SNOOZED,
}

/** Джерело події. */
enum class AlertSource {
    THRESHOLD,
    SCHEDULED,
    TEST,
}

/**
 * Подія журналу сповіщень.
 *
 * @property sensorType сенсор-джерело; null для нагадувань і тестових подій
 * @property value виміряне значення на момент події
 */
data class AlertEvent(
    val id: Long = 0L,
    val sensorType: SensorType?,
    val title: String,
    val message: String,
    val value: Float?,
    val level: AlertLevel,
    val status: AlertStatus,
    val source: AlertSource,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Категорії каналів сповіщень, які користувач може вимикати окремо. */
enum class AlertCategory(
    val channelId: String,
    val title: String,
    val description: String,
    val importance: Int,
) {
    THRESHOLD(
        channelId = "alerts_threshold",
        title = "Порогові події",
        description = "Перевищення порогів сенсорів у реальному часі",
        importance = 4,
    ),
    REMINDER(
        channelId = "alerts_reminder",
        title = "Нагадування",
        description = "Заплановані користувачем нагадування про технічне обслуговування",
        importance = 3,
    ),
    SERVICE(
        channelId = "alerts_service",
        title = "Службові повідомлення",
        description = "Синхронізація, стан сервера та службові події",
        importance = 2,
    ),
    ;

    companion object {
        fun fromName(value: String?): AlertCategory? =
            entries.firstOrNull { it.name == value }
    }
}

/** Налаштування категорій, які зберігаються між запусками. */
data class AlertSettings(
    val enabled: Map<AlertCategory, Boolean> = AlertCategory.entries.associateWith { true },
) {
    fun isEnabled(category: AlertCategory): Boolean = enabled[category] ?: true

    fun with(category: AlertCategory, value: Boolean): AlertSettings =
        copy(enabled = enabled + (category to value))
}
