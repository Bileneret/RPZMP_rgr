package ua.kpi.iot_lighting.rgr.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.iot_lighting.rgr.data.local.SensorThresholdStore
import ua.kpi.iot_lighting.rgr.domain.logic.SensorTableLogic
import ua.kpi.iot_lighting.rgr.domain.logic.ThresholdEngine
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertSource
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorSort
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableFilter
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableRow
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.domain.repository.AlertRepository
import ua.kpi.iot_lighting.rgr.domain.repository.SensorRepository

/** Стан екрана моніторингу (ПЗ17). */
data class MonitoringUiState(
    val availableSensors: List<SensorType> = emptyList(),
    val selectedSensors: Set<SensorType> = emptySet(),
    val readings: Map<SensorType, SensorReading> = emptyMap(),
    val history: Map<SensorType, List<SensorReading>> = emptyMap(),
    val thresholds: Map<SensorType, SensorThreshold> = emptyMap(),
    val tableRows: List<SensorTableRow> = emptyList(),
    val filter: SensorTableFilter = SensorTableFilter(),
    val deviceTemperatureC: Float? = null,
    val batteryLevel: Int? = null,
    val lastAlertMessage: String? = null,
    val isRunning: Boolean = false,
) {
    val visibleSensors: List<SensorType>
        get() = availableSensors.filter { it in selectedSensors }
}

/**
 * ViewModel панелі моніторингу.
 *
 * Зводить живі виміри, історію, пороги й налаштування таблиці в один
 * UiState. Пороги перевіряються тут же: перетин межі створює подію
 * журналу й системне сповіщення (ПЗ18).
 */
class MonitoringViewModel(
    private val sensorRepository: SensorRepository,
    private val alertsRepository: AlertRepository,
    private val thresholdStore: SensorThresholdStore,
    private val thresholdEngine: ThresholdEngine = ThresholdEngine(),
) : ViewModel() {

    private val _selectedSensors = MutableStateFlow(sensorRepository.available)
    private val _filter = MutableStateFlow(SensorTableFilter())
    private val _isRunning = MutableStateFlow(false)
    private val _lastAlertMessage = MutableStateFlow<String?>(null)

    private data class SensorSnapshot(
        val readings: Map<SensorType, SensorReading>,
        val history: Map<SensorType, List<SensorReading>>,
        val temperature: Float?,
        val battery: Int?,
    )

    private data class Preferences(
        val thresholds: Map<SensorType, SensorThreshold>,
        val selected: Set<SensorType>,
        val filter: SensorTableFilter,
        val running: Boolean,
        val alert: String?,
    )

    val state: StateFlow<MonitoringUiState> = combine(
        combine(
            sensorRepository.readings,
            sensorRepository.history,
            sensorRepository.deviceTemperatureC,
            sensorRepository.batteryLevel,
        ) { readings, history, temperature, battery ->
            SensorSnapshot(readings, history, temperature, battery)
        },
        combine(
            thresholdStore.thresholds,
            _selectedSensors,
            _filter,
            _isRunning,
            _lastAlertMessage,
        ) { thresholds, selected, filter, running, alert ->
            Preferences(thresholds, selected, filter, running, alert)
        },
    ) { snapshot, preferences ->
        MonitoringUiState(
            availableSensors = sensorRepository.available.sortedBy { it.ordinal },
            selectedSensors = preferences.selected,
            readings = snapshot.readings,
            history = snapshot.history,
            thresholds = preferences.thresholds,
            tableRows = SensorTableLogic.rows(snapshot.history, preferences.filter),
            filter = preferences.filter,
            deviceTemperatureC = snapshot.temperature,
            batteryLevel = snapshot.battery,
            lastAlertMessage = preferences.alert,
            isRunning = preferences.running,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MonitoringUiState(
            availableSensors = sensorRepository.available.sortedBy { it.ordinal },
            selectedSensors = sensorRepository.available,
            thresholds = thresholdStore.thresholds.value,
        ),
    )

    init {
        viewModelScope.launch {
            combine(sensorRepository.readings, thresholdStore.thresholds) { readings, thresholds ->
                readings to thresholds
            }.collect { (readings, thresholds) ->
                readings.forEach { (type, reading) ->
                    val threshold = thresholds[type] ?: return@forEach
                    val level = thresholdEngine.evaluate(reading, threshold) ?: return@forEach
                    val message = thresholdEngine.describe(reading, threshold, level)
                    _lastAlertMessage.value = message
                    alertsRepository.raise(
                        event = AlertEvent(
                            sensorType = type,
                            title = "Перевищення порогу · ${type.title}",
                            message = message,
                            value = reading.magnitude,
                            level = level,
                            status = AlertStatus.NEW,
                            source = AlertSource.THRESHOLD,
                        ),
                        category = AlertCategory.THRESHOLD,
                    )
                }
            }
        }
    }

    fun start() {
        if (_isRunning.value) return
        _isRunning.value = true
        sensorRepository.start()
    }

    fun stop() {
        if (!_isRunning.value) return
        _isRunning.value = false
        sensorRepository.stop()
    }

    fun toggleSensor(type: SensorType) {
        val current = _selectedSensors.value
        _selectedSensors.value = if (type in current) current - type else current + type
    }

    fun showAllSensors() {
        _selectedSensors.value = sensorRepository.available
    }

    fun setThreshold(threshold: SensorThreshold) {
        thresholdStore.update(threshold)
        if (!threshold.enabled) thresholdEngine.reset(threshold.type)
    }

    fun resetThreshold(type: SensorType) {
        thresholdStore.reset(type)
        thresholdEngine.reset(type)
    }

    fun setTableTypes(types: Set<SensorType>) {
        _filter.value = _filter.value.copy(types = types)
    }

    fun setMinMagnitude(value: Float) {
        _filter.value = _filter.value.copy(minMagnitude = value)
    }

    fun setSort(sort: SensorSort) {
        _filter.value = _filter.value.copy(sort = sort)
    }

    fun dismissAlertMessage() {
        _lastAlertMessage.value = null
    }

    override fun onCleared() {
        sensorRepository.stop()
        super.onCleared()
    }
}
