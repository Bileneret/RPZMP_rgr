package ua.kpi.iot_lighting.rgr.ui.util

import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import java.util.Locale

/**
 * Єдине форматування значень сенсорів для карток, таблиці й підписів.
 *
 * Українська локаль дає кому як десятковий розділювач, як у решті
 * застосунку (кВт·год, км, ₴).
 */
object SensorFormat {
    private val uk: Locale = Locale.forLanguageTag("uk-UA")

    fun value(type: SensorType, value: Float): String = when {
        type == SensorType.LIGHT -> String.format(uk, "%.0f", value)
        type == SensorType.PROXIMITY -> String.format(uk, "%.0f", value)
        value >= 100f -> String.format(uk, "%.0f", value)
        value >= 10f -> String.format(uk, "%.1f", value)
        else -> String.format(uk, "%.2f", value)
    }

    fun withUnit(type: SensorType, value: Float): String = "${value(type, value)} ${type.unit}"

    /** Число без одиниці: ціле без дробової частини, інакше один знак. */
    fun number(value: Float): String =
        if (value == value.toInt().toFloat()) {
            String.format(uk, "%.0f", value)
        } else {
            String.format(uk, "%.1f", value)
        }

    fun reading(reading: SensorReading): String = withUnit(reading.type, reading.magnitude)

    fun axes(reading: SensorReading): String =
        if (reading.type.axisCount == 1) {
            value(reading.type, reading.x)
        } else {
            "x ${value(reading.type, reading.x)} · y ${value(reading.type, reading.y)} · " +
                "z ${value(reading.type, reading.z)}"
        }
}
