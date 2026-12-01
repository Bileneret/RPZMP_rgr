package ua.kpi.iot_lighting.rgr.data.sensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.domain.repository.SensorRepository

/**
 * Реалізація [SensorRepository] поверх SensorManager.
 *
 * Підписка тримається лише поки екран моніторингу видимий: старт/стоп
 * викликає ViewModel. Частота оновлення обмежена [MIN_EMIT_INTERVAL_MS],
 * щоб 100-герцові сенсори не перевантажували Compose.
 */
class AndroidSensorRepository(
    context: Context,
) : SensorRepository {

    private val appContext = context.applicationContext
    private val sensorManager =
        appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    override val available: Set<SensorType> = SensorType.entries
        .filter { sensorManager.getDefaultSensor(it.androidType) != null }
        .toSet()

    private val _readings = MutableStateFlow<Map<SensorType, SensorReading>>(emptyMap())
    override val readings: StateFlow<Map<SensorType, SensorReading>> = _readings.asStateFlow()

    private val _history =
        MutableStateFlow<Map<SensorType, List<SensorReading>>>(emptyMap())
    override val history: StateFlow<Map<SensorType, List<SensorReading>>> = _history.asStateFlow()

    private val _deviceTemperatureC = MutableStateFlow<Float?>(null)
    override val deviceTemperatureC: StateFlow<Float?> = _deviceTemperatureC.asStateFlow()

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    override val batteryLevel: StateFlow<Int?> = _batteryLevel.asStateFlow()

    private val buffers = mutableMapOf<SensorType, ArrayDeque<SensorReading>>()
    private val lastEmitAt = mutableMapOf<SensorType, Long>()
    private var listening = false
    private var batteryReceiverRegistered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val type = SensorType.entries.firstOrNull {
                it.androidType == event.sensor.type && it in available
            } ?: return
            val values = event.values
            if (values.isEmpty() || values.any { !it.isFinite() }) return

            val now = System.currentTimeMillis()
            val previous = lastEmitAt[type] ?: 0L
            if (now - previous < MIN_EMIT_INTERVAL_MS) return
            lastEmitAt[type] = now

            val reading = SensorReading(
                type = type,
                x = values.getOrElse(0) { 0f },
                y = values.getOrElse(1) { 0f },
                z = values.getOrElse(2) { 0f },
                timestamp = now,
            )
            val buffer = buffers.getOrPut(type) { ArrayDeque() }
            buffer.addLast(reading)
            while (buffer.size > HISTORY_LIMIT) buffer.removeFirst()

            _readings.value = _readings.value + (type to reading)
            _history.value = _history.value + (type to buffer.toList())
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            readBattery(intent)
        }
    }

    override fun start() {
        if (listening) return
        listening = true
        available.forEach { type ->
            sensorManager.getDefaultSensor(type.androidType)?.let { sensor ->
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = ContextCompat.registerReceiver(
            appContext,
            batteryReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        batteryReceiverRegistered = true
        readBattery(sticky)
    }

    override fun stop() {
        if (!listening) return
        listening = false
        sensorManager.unregisterListener(listener)
        if (batteryReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(batteryReceiver) }
            batteryReceiverRegistered = false
        }
    }

    private fun readBattery(intent: Intent?) {
        if (intent == null) return
        val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (temperature != Int.MIN_VALUE) {
            _deviceTemperatureC.value = temperature / 10f
        }
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            _batteryLevel.value = (level * 100f / scale).toInt()
        }
    }

    companion object {
        /** Не частіше ніж ~8 разів на секунду, достатньо для живого UI. */
        const val MIN_EMIT_INTERVAL_MS = 120L

        /** Скільком останнім вимірюванням кожного сенсора лишаємось у пам'яті. */
        const val HISTORY_LIMIT = 120
    }
}
