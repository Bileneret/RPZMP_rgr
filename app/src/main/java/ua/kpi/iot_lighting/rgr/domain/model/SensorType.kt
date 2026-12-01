package ua.kpi.iot_lighting.rgr.domain.model

import android.hardware.Sensor

/**
 * Типи сенсорів телефону, які використовує панель моніторингу (ПЗ17).
 *
 * Android-константи тримаємо прямо в enum: вони є compile-time int,
 * тому модель лишається придатною для звичайних JVM-тестів.
 *
 * @property androidType константа Sensor.TYPE_*
 * @property title повна назва для карток і таблиці
 * @property metric назва фізичної величини
 * @property unit одиниця вимірювання
 * @property axisCount кількість осей (1 для світла/наближення, 3 для векторних)
 */
enum class SensorType(
    val androidType: Int,
    val title: String,
    val metric: String,
    val unit: String,
    val axisCount: Int,
) {
    LIGHT(
        androidType = Sensor.TYPE_LIGHT,
        title = "Датчик світла",
        metric = "Освітленість",
        unit = "лк",
        axisCount = 1,
    ),
    ACCELEROMETER(
        androidType = Sensor.TYPE_ACCELEROMETER,
        title = "Акселерометр",
        metric = "Прискорення",
        unit = "м/с²",
        axisCount = 3,
    ),
    GYROSCOPE(
        androidType = Sensor.TYPE_GYROSCOPE,
        title = "Гіроскоп",
        metric = "Кутова швидкість",
        unit = "рад/с",
        axisCount = 3,
    ),
    MAGNETOMETER(
        androidType = Sensor.TYPE_MAGNETIC_FIELD,
        title = "Магнітометр",
        metric = "Магнітне поле",
        unit = "мкТл",
        axisCount = 3,
    ),
    PROXIMITY(
        androidType = Sensor.TYPE_PROXIMITY,
        title = "Датчик наближення",
        metric = "Відстань",
        unit = "см",
        axisCount = 1,
    ),
    ;

    companion object {
        fun fromName(value: String?): SensorType? =
            entries.firstOrNull { it.name == value }
    }
}
