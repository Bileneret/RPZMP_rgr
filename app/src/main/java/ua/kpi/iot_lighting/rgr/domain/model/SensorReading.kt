package ua.kpi.iot_lighting.rgr.domain.model

import kotlin.math.sqrt

/**
 * Одне вимірювання сенсора.
 *
 * Для векторних сенсорів заповнюються x/y/z, для одновісних — лише x.
 * [magnitude] дає зведене значення для порогів, таблиці й графіків.
 */
data class SensorReading(
    val type: SensorType,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val timestamp: Long = System.currentTimeMillis(),
) {
    /** Модуль вектора для тривісних сенсорів, значення x — для одновісних. */
    val magnitude: Float
        get() = when (type.axisCount) {
            1 -> x
            else -> sqrt(x * x + y * y + z * z)
        }
}
