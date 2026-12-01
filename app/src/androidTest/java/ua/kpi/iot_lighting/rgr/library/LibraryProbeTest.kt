package ua.kpi.iot_lighting.rgr.library

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.CombinedData
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Технічна проба бібліотеки з прикладу методички: MPAndroidChart (ПЗ19)
 * має складатися з JitPack і рендеритися на реальному пристрої.
 */
@RunWith(AndroidJUnit4::class)
class LibraryProbeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun mpAndroidChartRendersOnDevice() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // CombinedChart створює GestureDetector, якому потрібен Looper,
        // тому віджет будуємо й малюємо на головному потоці.
        instrumentation.runOnMainSync {
            val chart = CombinedChart(context)
            val columns = listOf(BarEntry(1f, 120f), BarEntry(2f, 180f), BarEntry(3f, 90f))
            val line = listOf(Entry(1f, 100f), Entry(2f, 160f), Entry(3f, 140f))
            chart.data = CombinedData().apply {
                setData(BarData(BarDataSet(columns, "Зони")))
                setData(LineData(LineDataSet(line, "Тренд")))
            }
            chart.measure(
                View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            )
            chart.layout(0, 0, 900, 600)
            val bitmap = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
            chart.draw(Canvas(bitmap))
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
        }
    }

}
