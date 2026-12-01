package ua.kpi.iot_lighting.rgr.domain.model

/** Рядок таблиці вимірювань (ПЗ17, просунутий рівень). */
data class SensorTableRow(
    val type: SensorType,
    val value: Float,
    val axes: String,
    val timestamp: Long,
)

/** Ключі сортування таблиці. */
enum class SensorSort {
    NEWEST,
    OLDEST,
    VALUE_DESC,
    TYPE,
}

/**
 * Стан фільтрів таблиці: набір типів (порожній = усі),
 * мінімальне значення модуля та сортування.
 */
data class SensorTableFilter(
    val types: Set<SensorType> = emptySet(),
    val minMagnitude: Float = 0f,
    val sort: SensorSort = SensorSort.NEWEST,
) {
    fun matches(reading: SensorReading): Boolean {
        val typeOk = types.isEmpty() || reading.type in types
        return typeOk && reading.magnitude >= minMagnitude
    }
}
