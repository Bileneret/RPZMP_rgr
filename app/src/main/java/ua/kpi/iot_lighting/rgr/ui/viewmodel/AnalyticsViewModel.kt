package ua.kpi.iot_lighting.rgr.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.iot_lighting.rgr.domain.logic.EnergyAnalytics
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.domain.repository.EnergyRepository
import ua.kpi.iot_lighting.rgr.domain.repository.LightingRepository
import ua.kpi.iot_lighting.rgr.ui.components.EnergyChartMode

/** Стан екрана аналітики (ПЗ19). */
data class AnalyticsUiState(
    val days: Int = EnergyAnalytics.DEFAULT_DAYS,
    val mode: EnergyChartMode = EnergyChartMode.COMBO,
    val summary: EnergySummary? = null,
    val isSyncing: Boolean = false,
)

/**
 * Період змінює сам потік даних: flatMapLatest перемикає розрахунок
 * на 7, 14 або 30 днів без ручного перезапуску екрана.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    private val energyRepository: EnergyRepository,
    private val lightingRepository: LightingRepository,
) : ViewModel() {

    private val days = MutableStateFlow(EnergyAnalytics.DEFAULT_DAYS)
    private val mode = MutableStateFlow(EnergyChartMode.COMBO)
    private val isSyncing = MutableStateFlow(false)

    val state: StateFlow<AnalyticsUiState> = combine(
        days.flatMapLatest { period ->
            energyRepository.observeSummary(period).map { period to it }
        },
        mode,
        isSyncing,
    ) { (period, summary), chartMode, syncing ->
        AnalyticsUiState(
            days = period,
            mode = chartMode,
            summary = summary,
            isSyncing = syncing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(),
    )

    init {
        viewModelScope.launch {
            // Порожній кеш після першого входу: підтягуємо список вузлів,
            // щоб графіки не були порожніми.
            if (lightingRepository.observeDevices().first().isEmpty()) {
                lightingRepository.syncDevices()
            }
        }
    }

    fun setPeriod(period: Int) {
        if (period in EnergyAnalytics.SUPPORTED_PERIODS) {
            days.value = period
        }
    }

    fun setMode(chartMode: EnergyChartMode) {
        mode.value = chartMode
    }

    fun syncNow() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            try {
                lightingRepository.syncDevices()
            } finally {
                isSyncing.value = false
            }
        }
    }
}
