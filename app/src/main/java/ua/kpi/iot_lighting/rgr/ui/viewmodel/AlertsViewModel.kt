package ua.kpi.iot_lighting.rgr.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertSettings
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.repository.AlertRepository

/** Стан екрана сповіщень (ПЗ18). */
data class AlertsUiState(
    val events: List<AlertEvent> = emptyList(),
    val settings: AlertSettings = AlertSettings(),
    val lastScheduledMinutes: Int? = null,
) {
    val newCount: Int get() = events.count { it.status == AlertStatus.NEW }
}

/**
 * Журнал сповіщень і керування категоріями.
 *
 * Дії зі сповіщення та з екрана проходять через один репозиторій,
 * тому статус у шторці й у списку не розходиться.
 */
class AlertsViewModel(
    private val alertsRepository: AlertRepository,
) : ViewModel() {

    private val scheduledMinutes = MutableStateFlow<Int?>(null)

    val state: StateFlow<AlertsUiState> = combine(
        alertsRepository.observeEvents(),
        alertsRepository.settings,
        scheduledMinutes,
    ) { events, settings, scheduled ->
        AlertsUiState(events, settings, scheduled)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AlertsUiState(),
    )

    fun acknowledge(id: Long) {
        viewModelScope.launch { alertsRepository.acknowledge(id) }
    }

    fun snooze(id: Long, minutes: Int = 10) {
        viewModelScope.launch { alertsRepository.snooze(id, minutes) }
    }

    fun clearAll() {
        viewModelScope.launch { alertsRepository.clear() }
    }

    fun setCategoryEnabled(category: AlertCategory, enabled: Boolean) {
        alertsRepository.setCategoryEnabled(category, enabled)
    }

    fun postTest(category: AlertCategory) {
        viewModelScope.launch { alertsRepository.postTest(category) }
    }

    fun scheduleReminder(minutes: Int) {
        scheduledMinutes.value = minutes
        viewModelScope.launch {
            alertsRepository.scheduleReminder(
                minutes = minutes,
                message = "Технічне обслуговування вузлів освітлення через $minutes хв.",
            )
        }
    }
}
