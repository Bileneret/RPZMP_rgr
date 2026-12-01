package ua.kpi.iot_lighting.rgr.domain.model

import java.time.LocalDate

/** Добове споживання електроенергії (кВт·год) для одного дня. */
data class EnergyPoint(
    val date: LocalDate,
    val kwh: Double,
)

/** Сумарне споживання окремої зони за вибраний період. */
data class ZoneEnergy(
    val zone: String,
    val kwh: Double,
)

/**
 * Готовий набір даних для екрана аналітики (ПЗ19).
 *
 * @property days кількість днів у періоді
 */
data class EnergySummary(
    val days: Int,
    val points: List<EnergyPoint>,
    val zones: List<ZoneEnergy>,
    val totalKwh: Double,
    val averageKwh: Double,
    val peakKwh: Double,
    val peakDate: LocalDate?,
) {
    val isEmpty: Boolean get() = points.isEmpty()

    /** Ковзне середнє для лінії тренду поверх стовпчиків. */
    fun movingAverage(window: Int = 7): List<Double> {
        if (points.isEmpty()) return emptyList()
        val size = window.coerceAtLeast(1)
        return points.indices.map { index ->
            val from = (index - size + 1).coerceAtLeast(0)
            points.subList(from, index + 1).map { it.kwh }.average()
        }
    }
}
