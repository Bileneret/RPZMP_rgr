package ua.kpi.iot_lighting.rgr.domain.logic

import ua.kpi.iot_lighting.rgr.domain.model.EnergyPoint
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import ua.kpi.iot_lighting.rgr.domain.model.ZoneEnergy
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Розрахунок енергоспоживання мережі освітлення для графіків ПЗ19.
 *
 * Дані детерміновані: для кожного дня береться фактична потужність вузла
 * і модельна тривалість роботи, яка залежить від сезону та дня тижня.
 * Модель не вигадує «потенційну економію»: вона показує, скільки вузол
 * спожив би за заданого графіка, тому цифри відтворюються на будь-якому
 * запуску й придатні для порівняння зон.
 */
object EnergyAnalytics {

    /** Днів у періоді за замовчуванням. */
    const val DEFAULT_DAYS = 14
    val SUPPORTED_PERIODS = listOf(7, 14, 30)

    /**
     * Будує зведення за останні [days] днів, включно з [today].
     */
    fun summary(
        devices: List<LightDevice>,
        days: Int,
        today: LocalDate = LocalDate.now(),
    ): EnergySummary {
        val period = days.coerceIn(1, 90)
        val points = (period - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            EnergyPoint(date, roundToTenth(devices.sumOf { dailyKwh(it, date) }))
        }
        val zones = devices
            .groupBy { it.zone }
            .map { (zone, items) ->
                ZoneEnergy(
                    zone = zone,
                    kwh = roundToTenth(
                        points.sumOf { point -> items.sumOf { dailyKwh(it, point.date) } },
                    ),
                )
            }
            .sortedByDescending { it.kwh }

        val values = points.map { it.kwh }
        val peak = values.maxOrNull() ?: 0.0
        val peakDate = points.firstOrNull { it.kwh == peak }?.date
        return EnergySummary(
            days = period,
            points = points,
            zones = zones,
            totalKwh = roundToTenth(values.sum()),
            averageKwh = if (values.isEmpty()) 0.0 else roundToTenth(values.average()),
            peakKwh = peak,
            peakDate = peakDate,
        )
    }

    /**
     * Добове споживання одного вузла.
     *
     * Години роботи: базова нічна зміна 10,5 год, у вихідні +0,8 год,
     * сезонний множник 0,90…1,19 залежно від дня року. Невелика варіація
     * за id вузла робить графік живим, але залишається відтворюваною.
     */
    fun dailyKwh(device: LightDevice, date: LocalDate): Double {
        val seasonal = 0.90 + (date.dayOfYear % 30) / 100.0
        val weekendBonus = if (date.dayOfWeek.value >= 6) 0.8 else 0.0
        val deviceFactor = 0.94 + ((device.id * 31 + date.toEpochDay()) % 11) / 100.0
        val hours = (10.5 + weekendBonus) * seasonal * deviceFactor
        return device.powerW * hours / 1000.0
    }

    private fun roundToTenth(value: Double): Double =
        (value * 10).roundToInt() / 10.0
}
