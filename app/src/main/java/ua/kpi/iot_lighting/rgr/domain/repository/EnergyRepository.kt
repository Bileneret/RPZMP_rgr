package ua.kpi.iot_lighting.rgr.domain.repository

import kotlinx.coroutines.flow.Flow
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary

/**
 * Дані для екрана аналітики (ПЗ19): добове споживання мережі освітлення.
 */
interface EnergyRepository {
    fun observeSummary(days: Int): Flow<EnergySummary>
}
