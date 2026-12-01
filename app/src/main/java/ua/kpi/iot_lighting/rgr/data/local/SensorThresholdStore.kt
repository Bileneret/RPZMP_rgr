package ua.kpi.iot_lighting.rgr.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

/**
 * Збереження порогів сенсорів між запусками (ПЗ17, просунутий рівень).
 *
 * Користувач виставляє межі повзунками, і після перезапуску вони лишаються.
 */
class SensorThresholdStore(
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private val _thresholds = MutableStateFlow(load())
    val thresholds: StateFlow<Map<SensorType, SensorThreshold>> = _thresholds.asStateFlow()

    fun update(threshold: SensorThreshold) {
        prefs.edit()
            .putBoolean(key(threshold.type, "enabled"), threshold.enabled)
            .putFloat(key(threshold.type, "min"), threshold.min)
            .putFloat(key(threshold.type, "max"), threshold.max)
            .apply()
        _thresholds.value = load()
    }

    fun reset(type: SensorType) {
        prefs.edit()
            .remove(key(type, "enabled"))
            .remove(key(type, "min"))
            .remove(key(type, "max"))
            .apply()
        _thresholds.value = load()
    }

    private fun load(): Map<SensorType, SensorThreshold> =
        SensorType.entries.associateWith { type ->
            val defaults = SensorThreshold.defaults(type)
            SensorThreshold(
                type = type,
                enabled = prefs.getBoolean(key(type, "enabled"), defaults.enabled),
                min = prefs.getFloat(key(type, "min"), defaults.min),
                max = prefs.getFloat(key(type, "max"), defaults.max),
            )
        }

    private fun key(type: SensorType, field: String): String =
        "threshold_${type.name.lowercase()}_$field"

    companion object {
        private const val PREFS_NAME = "iot_lighting_rgr_thresholds"
    }
}
