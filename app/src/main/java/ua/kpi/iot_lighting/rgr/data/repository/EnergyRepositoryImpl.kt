package ua.kpi.iot_lighting.rgr.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.iot_lighting.rgr.domain.logic.EnergyAnalytics
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.domain.repository.EnergyRepository
import ua.kpi.iot_lighting.rgr.domain.repository.LightingRepository

/**
 * Енергетика рахується з поточного списку вузлів: щойно Room віддає
 * оновлений перелік, графіки перераховуються без окремого запиту.
 */
class EnergyRepositoryImpl(
    private val lightingRepository: LightingRepository,
) : EnergyRepository {

    override fun observeSummary(days: Int): Flow<EnergySummary> =
        lightingRepository.observeDevices().map { devices ->
            EnergyAnalytics.summary(devices, days)
        }
}
