package ua.kpi.iot_lighting.rgr.library

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.graphics.pdf.PdfRenderer
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Перевірка на реальному пристрої всього, що потрібно для КП5/КП6:
 * сенсори в русі, канали й показ сповіщень, PDF-прев'ю, CPU/пам'ять/батарея.
 *
 * Запуск (без Gradle-оркестрації, щоб не перевантажувати RAM):
 * `adb shell am instrument -w -e class …EnvironmentProbeTest <pkg>.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class EnvironmentProbeTest {

    private val context: Context =
        InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun requiredSensorsExistAndAccelerometerDeliversSamples() {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val required = listOf(
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_LIGHT,
            Sensor.TYPE_PROXIMITY,
        )
        required.forEach { type ->
            assertNotNull("Немає сенсора типу $type", manager.getDefaultSensor(type))
        }

        // Акселерометр має віддавати дані постійно, навіть коли телефон лежить.
        val samples = AtomicInteger()
        val latch = CountDownLatch(1)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (samples.incrementAndGet() == 3) latch.countDown()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!!
        manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        try {
            assertTrue(
                "Акселерометр не віддав 3 виміри за 5 с",
                latch.await(5, TimeUnit.SECONDS),
            )
        } finally {
            manager.unregisterListener(listener)
        }
        assertTrue(samples.get() >= 3)
    }

    @Test
    fun notificationChannelAndPostWork() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        assertTrue("Сповіщення вимкнено для застосунку", manager.areNotificationsEnabled())

        val channelId = "probe_alerts"
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                "Проба порогових подій",
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("КП5: проба сповіщення")
            .setContentText("Канал і показ сповіщень працюють")
            .build()
        manager.notify(5541, notification)

        Thread.sleep(700)
        val posted = manager.activeNotifications.any { it.id == 5541 }
        manager.cancel(5541)
        assertTrue("Сповіщення не з'явилося в шторці", posted)
    }

    @Test
    fun generatedPdfCanBeOpenedWithPdfRenderer() {
        val file = File(context.cacheDir, "probe-renderer.pdf")
        // PDF створюємо штатним android.graphics.pdf.PdfDocument:
        // саме цей шлях використовуватиметься для звітів у КП6.
        val pdf = AndroidPdfDocument()
        val pageInfo = AndroidPdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val paint = Paint().apply {
            textSize = 16f
            isAntiAlias = true
        }
        page.canvas.drawText("Звіт КП5: перевірка PdfRenderer", 40f, 80f, paint)
        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertTrue(bitmap.width > 0)
                }
            }
        }
    }

    @Test
    fun deviceResourcesAreReadable() {
        // Android 16 закриває /proc/stat і /proc/loadavg для звичайних застосунків,
        // тому системне навантаження читаємо з частоти ядер і власного /proc/self/stat.
        val cpuLine = File("/proc/self/stat").readText()
        assertTrue("Не читається /proc/self/stat", cpuLine.split(" ").size >= 15)
        val coreFrequency = File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
            .readText()
            .trim()
            .toLong()
        assertTrue("Не читається частота ядра", coreFrequency > 0)

        // Пам'ять
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        assertTrue(info.totalMem > 0 && info.availMem > 0)

        // Батарея
        val battery = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        assertNotNull("Немає sticky-наміру батареї", battery)
        val temperature = battery!!.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        assertTrue("Температура батареї не зчитується", temperature != 0)

        // Сховище
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        assertTrue(stat.availableBytes > 0)
    }
}
