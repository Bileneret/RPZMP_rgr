package ua.kpi.iot_lighting.rgr.ui.components

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.MarkerView
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.components.YAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.CombinedData
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.utils.MPPointF
import ua.kpi.iot_lighting.rgr.R
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.domain.model.ZoneEnergy
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.AzureAccent
import ua.kpi.iot_lighting.rgr.ui.theme.EmeraldSuccess
import ua.kpi.iot_lighting.rgr.ui.theme.OutlineSubtle
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Режим відображення графіка (базовий → просунутий рівень ПЗ19). */
enum class EnergyChartMode(val label: String) {
    COMBO("Комбінований"),
    LINE("Лінія"),
    BAR("Стовпчики"),
}

/**
 * Добове споживання: стовпчики + лінія ковзного середнього.
 *
 * Використовує MPAndroidChart, як у прикладі методички: CombinedChart,
 * масштабування двома пальцями, перетягування та підказка при натисканні.
 */
@Composable
fun EnergyCombinedChart(
    summary: EnergySummary,
    mode: EnergyChartMode,
    modifier: Modifier = Modifier,
) {
    if (summary.points.isEmpty()) {
        return
    }
    val dates = remember(summary) {
        summary.points.map { DATE_FORMATTER.format(it.date) }
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(290.dp),
        factory = { context ->
            CombinedChart(context).apply {
                configureBase()
                marker = EnergyMarkerView(context, dates)
            }
        },
        update = { chart ->
            chart.marker = EnergyMarkerView(chart.context, dates)
            chart.legend.isEnabled = mode == EnergyChartMode.COMBO
            chart.data = buildCombinedData(summary, mode)
            chart.xAxis.valueFormatter = IndexAxisValueFormatter(dates)
            chart.xAxis.labelCount = minOf(dates.size, 6)
            chart.xAxis.axisMinimum = -0.5f
            chart.xAxis.axisMaximum = dates.size - 0.5f
            chart.notifyDataSetChanged()
            chart.invalidate()
        },
    )
}

/** Порівняння зон за вибраний період. */
@Composable
fun ZoneBarChart(
    zones: List<ZoneEnergy>,
    modifier: Modifier = Modifier,
) {
    if (zones.isEmpty()) return
    val labels = remember(zones) { zones.map { it.zone } }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp),
        factory = { context ->
            BarChart(context).apply {
                configureBase()
                legend.isEnabled = false
            }
        },
        update = { chart ->
            val entries = zones.mapIndexed { index, zone ->
                BarEntry(index.toFloat(), zone.kwh.toFloat())
            }
            val dataSet = BarDataSet(entries, "кВт·год").apply {
                color = EmeraldSuccess.toArgb()
                valueTextColor = TextSecondary.toArgb()
                valueTextSize = 10f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String =
                        String.format(UK, "%.1f", value)
                }
            }
            chart.data = BarData(dataSet).apply { barWidth = 0.55f }
            chart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
            chart.xAxis.labelCount = labels.size
            chart.xAxis.axisMinimum = -0.5f
            chart.xAxis.axisMaximum = labels.size - 0.5f
            chart.notifyDataSetChanged()
            chart.invalidate()
        },
    )
}

private fun buildCombinedData(summary: EnergySummary, mode: EnergyChartMode): CombinedData {
    val data = CombinedData()
    val barEntries = summary.points.mapIndexed { index, point ->
        BarEntry(index.toFloat(), point.kwh.toFloat())
    }
    val trend = summary.movingAverage(7)
    val lineEntries = trend.mapIndexed { index, value ->
        Entry(index.toFloat(), value.toFloat())
    }

    // CombinedChart завжди ініціалізує BarChartRenderer, тому barData
    // не може бути null навіть у режимі «лише лінія». Порожній набір
    // барів лишається в моделі, але нічого не малює.
    val bars = BarDataSet(
        if (mode == EnergyChartMode.LINE) emptyList() else barEntries,
        if (mode == EnergyChartMode.LINE) "" else "Добове споживання",
    ).apply {
        color = AmberPrimary.toArgb()
        highLightAlpha = 70
        setDrawValues(false)
    }
    data.setData(BarData(bars).apply { barWidth = 0.55f })

    val values = if (mode == EnergyChartMode.LINE) barEntries else lineEntries
    val label = if (mode == EnergyChartMode.LINE) "Добове споживання" else "Тренд (7 днів)"
    val lines = LineDataSet(
        if (mode == EnergyChartMode.BAR) emptyList() else values,
        if (mode == EnergyChartMode.BAR) "" else label,
    ).apply {
        color = AzureAccent.toArgb()
        lineWidth = 2f
        setDrawCircles(mode == EnergyChartMode.LINE)
        setCircleColor(AzureAccent.toArgb())
        circleRadius = 2.5f
        setDrawValues(false)
        this.mode = LineDataSet.Mode.CUBIC_BEZIER
    }
    data.setData(LineData(lines))
    return data
}

private fun CombinedChart.configureBase() {
    description.isEnabled = false
    setNoDataText("Немає даних для побудови графіка")
    setDrawGridBackground(false)
    setBackgroundColor(AndroidColor.TRANSPARENT)
    setTouchEnabled(true)
    setPinchZoom(true)
    setScaleEnabled(true)
    setDragEnabled(true)
    setHighlightPerDragEnabled(true)
    legend.textColor = TextSecondary.toArgb()
    legend.verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
    legend.horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
    legend.orientation = Legend.LegendOrientation.HORIZONTAL
    legend.form = Legend.LegendForm.CIRCLE
    legend.isWordWrapEnabled = true

    xAxis.position = XAxis.XAxisPosition.BOTTOM
    xAxis.textColor = TextSecondary.toArgb()
    xAxis.setDrawGridLines(false)
    xAxis.granularity = 1f
    xAxis.isGranularityEnabled = true

    axisLeft.textColor = TextSecondary.toArgb()
    axisLeft.gridColor = OutlineSubtle.toArgb()
    axisLeft.gridLineWidth = 0.6f
    axisLeft.axisMinimum = 0f
    axisRight.isEnabled = false
}

private fun BarChart.configureBase() {
    description.isEnabled = false
    setNoDataText("Немає даних для побудови діаграми")
    setDrawGridBackground(false)
    setBackgroundColor(AndroidColor.TRANSPARENT)
    setTouchEnabled(true)
    setPinchZoom(true)
    setScaleEnabled(true)
    setDragEnabled(true)
    legend.textColor = TextSecondary.toArgb()

    xAxis.position = XAxis.XAxisPosition.BOTTOM
    xAxis.textColor = TextSecondary.toArgb()
    xAxis.setDrawGridLines(false)
    xAxis.granularity = 1f
    xAxis.isGranularityEnabled = true

    axisLeft.textColor = TextSecondary.toArgb()
    axisLeft.gridColor = OutlineSubtle.toArgb()
    axisLeft.gridLineWidth = 0.6f
    axisLeft.axisMinimum = 0f
    axisLeft.valueFormatter = object : ValueFormatter() {
        override fun getFormattedValue(value: Float): String =
            String.format(UK, "%.1f", value)
    }
    axisRight.isEnabled = false
}

/** Підказка з датою та значенням для конкретної точки. */
private class EnergyMarkerView(
    context: Context,
    private val dates: List<String>,
) : MarkerView(context, R.layout.chart_marker) {

    private val text: TextView = findViewById(R.id.marker_text)

    override fun refreshContent(e: Entry?, highlight: Highlight?) {
        if (e != null) {
            val index = e.x.toInt().coerceIn(dates.indices)
            text.text = String.format(UK, "%s · %.1f кВт·год", dates[index], e.y)
        }
        super.refreshContent(e, highlight)
    }

    override fun getOffset(): MPPointF = MPPointF(-(width / 2f), -height - 12f)
}

private fun androidx.compose.ui.graphics.Color.toArgb(): Int =
    android.graphics.Color.argb(
        (alpha * 255).toInt(),
        (red * 255).toInt(),
        (green * 255).toInt(),
        (blue * 255).toInt(),
    )

private val UK: Locale = Locale.forLanguageTag("uk-UA")
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM", UK)
