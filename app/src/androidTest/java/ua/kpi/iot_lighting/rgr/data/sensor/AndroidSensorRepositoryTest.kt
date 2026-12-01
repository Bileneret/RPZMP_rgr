package ua.kpi.iot_lighting.rgr.data.sensor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

/**
 * Перевірка реального SensorManager на пристрої: сенсори існують,
 * підписка дає вимірювання, температура батареї читається.
 */
@RunWith(AndroidJUnit4::class)
class AndroidSensorRepositoryTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun requiredSensorsAreReportedAsAvailable() {
        val repository = AndroidSensorRepository(context)
        assertTrue(repository.available.contains(SensorType.ACCELEROMETER))
        assertTrue(repository.available.contains(SensorType.LIGHT))
    }

    @Test
    fun subscriptionProducesLiveReadingsAndBatteryTemperature() {
        val repository = AndroidSensorRepository(context)
        try {
            repository.start()
            val deadline = System.currentTimeMillis() + 5_000
            while (repository.readings.value.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(100)
            }
            assertTrue(repository.readings.value.isNotEmpty())
            assertTrue(repository.history.value.values.any { it.isNotEmpty() })
            assertNotNull(repository.deviceTemperatureC.value)
        } finally {
            repository.stop()
        }
    }
}
