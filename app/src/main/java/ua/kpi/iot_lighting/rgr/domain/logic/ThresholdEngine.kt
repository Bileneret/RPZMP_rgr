package ua.kpi.iot_lighting.rgr.domain.logic

import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.domain.model.ThresholdViolation
import java.util.Locale

/**
 * Перевірка порогів із захистом від «спаму» сповіщень (ПЗ17 → ПЗ18).
 *
 * Подія створюється лише при виході за межі, і не частіше ніж раз на
 * [cooldownMs] для кожного сенсора. Рівень залежить від того, наскільки
 * значення вийшло за діапазон: до 15%: попередження, далі критично.
 */
class ThresholdEngine(
    private val cooldownMs: Long = 30_000L,
) {
    private val lastAlertAt = mutableMapOf<SensorType, Long>()

    fun evaluate(
        reading: SensorReading,
        threshold: SensorThreshold,
        now: Long = System.currentTimeMillis(),
    ): AlertLevel? {
        if (!threshold.enabled) return null
        val value = reading.magnitude
        val violation = threshold.violation(value) ?: return null
        val last = lastAlertAt[reading.type]
        if (last != null && now - last < cooldownMs) return null
        lastAlertAt[reading.type] = now
        // Відхилення рахуємо відносно самої межі: 10% над максимумом і
        // 10% нижче мінімуму дає однакове попередження, а не різні шкали.
        val (excess, limit) = when (violation) {
            ThresholdViolation.ABOVE -> (value - threshold.max) to threshold.max
            ThresholdViolation.BELOW -> (threshold.min - value) to threshold.min
        }
        val base = if (limit > 0f) limit else threshold.range
        val ratio = excess / base
        return if (ratio >= CRITICAL_RATIO) AlertLevel.CRITICAL else AlertLevel.WARNING
    }

    fun reset(type: SensorType) {
        lastAlertAt.remove(type)
    }

    /**
     * Людиночитний опис події: що саме виміряно і яку межу перетнуто.
     */
    fun describe(
        reading: SensorReading,
        threshold: SensorThreshold,
        level: AlertLevel,
    ): String {
        val value = reading.magnitude
        val direction = if (value > threshold.max) "перевищує верхню межу" else "нижче нижньої межі"
        val limit = if (value > threshold.max) threshold.max else threshold.min
        val prefix = when (level) {
            AlertLevel.CRITICAL -> "Критично"
            AlertLevel.WARNING -> "Попередження"
            AlertLevel.INFO -> "Подія"
        }
        return "$prefix: ${reading.type.metric} ${format(value)} ${reading.type.unit} " +
            "$direction ${format(limit)} ${reading.type.unit}"
    }

    private fun format(value: Float): String = when {
        value >= 100f -> String.format(Locale.forLanguageTag("uk-UA"), "%.0f", value)
        value >= 10f -> String.format(Locale.forLanguageTag("uk-UA"), "%.1f", value)
        else -> String.format(Locale.forLanguageTag("uk-UA"), "%.2f", value)
    }

    companion object {
        /** Частка діапазону, після якої подія вважається критичною. */
        const val CRITICAL_RATIO = 0.15f
    }
}
