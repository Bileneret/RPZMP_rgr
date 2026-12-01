package ua.kpi.iot_lighting.rgr.domain.repository

import kotlinx.coroutines.flow.StateFlow
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

/**
 * Джерело живих даних сенсорів телефону (ПЗ17).
 *
 * Реалізація тримає підписку на SensorManager, поки екран моніторингу
 * активний, і віддає останні значення та коротку історію для графіків.
 */
interface SensorRepository {
    /** Сенсори, фізично доступні на цьому пристрої. */
    val available: Set<SensorType>

    /** Останнє вимірювання кожного активного сенсора. */
    val readings: StateFlow<Map<SensorType, SensorReading>>

    /** Останні N вимірювань кожного сенсора (для спарклайнів і таблиці). */
    val history: StateFlow<Map<SensorType, List<SensorReading>>>

    /** Температура батареї в °C; на більшості телефонів це єдиний тепловий датчик. */
    val deviceTemperatureC: StateFlow<Float?>

    /** Рівень заряду у відсотках. */
    val batteryLevel: StateFlow<Int?>

    fun start()

    fun stop()
}
