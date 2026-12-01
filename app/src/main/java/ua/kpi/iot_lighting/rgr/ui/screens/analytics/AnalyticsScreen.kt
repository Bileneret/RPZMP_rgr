package ua.kpi.iot_lighting.rgr.ui.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.iot_lighting.rgr.di.AppContainer
import ua.kpi.iot_lighting.rgr.domain.logic.EnergyAnalytics
import ua.kpi.iot_lighting.rgr.domain.model.EnergySummary
import ua.kpi.iot_lighting.rgr.ui.components.EnergyChartMode
import ua.kpi.iot_lighting.rgr.ui.components.EnergyCombinedChart
import ua.kpi.iot_lighting.rgr.ui.components.ZoneBarChart
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.AzureAccent
import ua.kpi.iot_lighting.rgr.ui.theme.CanvasBase
import ua.kpi.iot_lighting.rgr.ui.theme.EmeraldSuccess
import ua.kpi.iot_lighting.rgr.ui.theme.SlateMuted
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceCard
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceElevated
import ua.kpi.iot_lighting.rgr.ui.theme.TextPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import ua.kpi.iot_lighting.rgr.ui.util.Formatters
import ua.kpi.iot_lighting.rgr.ui.viewmodel.AnalyticsViewModel
import ua.kpi.iot_lighting.rgr.ui.viewmodel.viewModelWithFactory
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Аналітика енергоспоживання (ПЗ19): лінійний, стовпчиковий і комбінований
 * графіки MPAndroidChart з масштабуванням, підказками та вибором періоду.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(container: AppContainer) {
    val viewModel: AnalyticsViewModel = viewModelWithFactory {
        AnalyticsViewModel(
            energyRepository = container.energyRepository,
            lightingRepository = container.lightingRepository,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = CanvasBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CanvasBase),
                title = {
                    Column {
                        Text("Аналітика", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "ПЗ19 · енергоспоживання мережі",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::syncNow, enabled = !state.isSyncing) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(20.dp),
                                color = AmberPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Оновити", tint = AmberPrimary)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Період",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EnergyAnalytics.SUPPORTED_PERIODS) { period ->
                    FilterChip(
                        selected = state.days == period,
                        onClick = { viewModel.setPeriod(period) },
                        label = { Text("$period днів") },
                        colors = chipColors(),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Тип графіка",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EnergyChartMode.entries) { mode ->
                    FilterChip(
                        selected = state.mode == mode,
                        onClick = { viewModel.setMode(mode) },
                        label = { Text(mode.label) },
                        colors = chipColors(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            val summary = state.summary
            if (summary == null || summary.points.isEmpty()) {
                EmptyAnalyticsCard()
            } else {
                SummaryCards(summary)
                Spacer(Modifier.height(14.dp))
                ChartCard(
                    title = "Динаміка споживання",
                    subtitle = "Натисніть точку — підказка; два пальці — масштаб, свайп — прокрутка",
                ) {
                    EnergyCombinedChart(
                        summary = summary,
                        mode = state.mode,
                    )
                }
                Spacer(Modifier.height(14.dp))
                ChartCard(
                    title = "Порівняння зон",
                    subtitle = "Сукупне споживання кожної зони за ${summary.days} днів",
                ) {
                    ZoneBarChart(zones = summary.zones)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Модель: потужність вузла × нічний графік роботи з сезонним " +
                    "коефіцієнтом. Дані детерміновані, тому однакові для кожного " +
                    "відкриття й придатні для порівняння зон.",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SummaryCards(summary: EnergySummary) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard(
            label = "Всього",
            value = Formatters.formatKwh(summary.totalKwh),
            color = AmberPrimary,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            label = "Середнє/добу",
            value = Formatters.formatKwh(summary.averageKwh),
            color = AzureAccent,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            label = "Пік",
            value = Formatters.formatKwh(summary.peakKwh),
            color = EmeraldSuccess,
            modifier = Modifier.weight(1f),
        )
    }
    Text(
        text = "Піковий день: ${
            summary.peakDate?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", UK)) ?: "—"
        }",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun ChartCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun EmptyAnalyticsCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "Немає даних про вузли",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = "Увійдіть і синхронізуйте список світильників — графіки " +
                    "побудуються з реальних потужностей мережі.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = AmberPrimary,
    selectedLabelColor = CanvasBase,
    labelColor = TextSecondary,
    containerColor = SurfaceElevated,
)

private val UK: Locale = Locale.forLanguageTag("uk-UA")
