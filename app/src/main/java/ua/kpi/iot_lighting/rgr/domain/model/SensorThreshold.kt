package ua.kpi.iot_lighting.rgr.domain.model

/**
 * Порогові значення для одного сенсора (ПЗ17, просунутий рівень).
 *
 * [min] і [max] задаються в одиницях сенсора; порівнюється [SensorReading.magnitude].
 */
data class SensorThreshold(
    val type: SensorType,
    val enabled: Boolean,
    val min: Float,
    val max: Float,
) {
    val range: Float
        get() = (max - min).takeIf { it > 0f } ?: 1f

    /** Чи значення поза діапазоном; окремо повертає, з якого боку. */
    fun violation(value: Float): ThresholdViolation? = when {
        value > max -> ThresholdViolation.ABOVE
        value < min -> ThresholdViolation.BELOW
        else -> null
    }

    companion object {
        /** Типові діапазони для телефонних сенсорів. */
        fun defaults(type: SensorType): SensorThreshold = when (type) {
            SensorType.LIGHT -> SensorThreshold(type, enabled = true, min = 5f, max = 1200f)
            SensorType.ACCELEROMETER -> SensorThreshold(type, enabled = true, min = 0f, max = 12f)
            SensorType.GYROSCOPE -> SensorThreshold(type, enabled = false, min = 0f, max = 4f)
            SensorType.MAGNETOMETER -> SensorThreshold(type, enabled = false, min = 20f, max = 80f)
            SensorType.PROXIMITY -> SensorThreshold(type, enabled = false, min = 0f, max = 5f)
        }

        fun defaultsForAll(): Map<SensorType, SensorThreshold> =
            SensorType.entries.associateWith { defaults(it) }

        /** Межі повзунків у налаштуваннях порогів. */
        fun bounds(type: SensorType): ClosedFloatingPointRange<Float> = when (type) {
            SensorType.LIGHT -> 0f..2000f
            SensorType.ACCELEROMETER -> 0f..30f
            SensorType.GYROSCOPE -> 0f..15f
            SensorType.MAGNETOMETER -> 0f..200f
            SensorType.PROXIMITY -> 0f..10f
        }

        /** Крок повзунка для кожного сенсора. */
        fun step(type: SensorType): Float = when (type) {
            SensorType.LIGHT -> 5f
            SensorType.ACCELEROMETER -> 0.5f
            SensorType.GYROSCOPE -> 0.1f
            SensorType.MAGNETOMETER -> 1f
            SensorType.PROXIMITY -> 1f
        }
    }
}

enum class ThresholdViolation {
    ABOVE,
    BELOW,
}
