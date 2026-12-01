package ua.kpi.iot_lighting.rgr.domain.logic

import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorSort
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableFilter
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableRow
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import java.util.Locale

/**
 * Фільтрація та сортування історії сенсорів для таблиці ПЗ17.
 *
 * Логіка чиста, без Android, тому покрита звичайними JVM-тестами.
 */
object SensorTableLogic {

    fun rows(
        history: Map<SensorType, List<SensorReading>>,
        filter: SensorTableFilter,
    ): List<SensorTableRow> {
        val rows = history.asSequence()
            .flatMap { (_, readings) -> readings.asSequence() }
            .filter(filter::matches)
            .map { it.toRow() }
            .toList()

        return when (filter.sort) {
            SensorSort.NEWEST -> rows.sortedByDescending { it.timestamp }
            SensorSort.OLDEST -> rows.sortedBy { it.timestamp }
            SensorSort.VALUE_DESC -> rows.sortedWith(
                compareByDescending<SensorTableRow> { it.value }.thenByDescending { it.timestamp },
            )
            SensorSort.TYPE -> rows.sortedWith(
                compareBy<SensorTableRow> { it.type.ordinal }.thenByDescending { it.timestamp },
            )
        }
    }

    private fun SensorReading.toRow(): SensorTableRow = SensorTableRow(
        type = type,
        value = magnitude,
        axes = if (type.axisCount == 1) {
            format(x)
        } else {
            "x ${format(x)} · y ${format(y)} · z ${format(z)}"
        },
        timestamp = timestamp,
    )

    private fun format(value: Float): String {
        val decimals = when {
            value >= 100f -> 0
            value >= 10f -> 1
            else -> 2
        }
        return String.format(Locale.forLanguageTag("uk-UA"), "%.${decimals}f", value)
    }
}
