package ua.kpi.iot_lighting.rgr.ui.screens.monitoring

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.iot_lighting.rgr.di.AppContainer
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorSort
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableFilter
import ua.kpi.iot_lighting.rgr.domain.model.SensorThreshold
import ua.kpi.iot_lighting.rgr.domain.model.SensorType
import ua.kpi.iot_lighting.rgr.ui.components.RadialGauge
import ua.kpi.iot_lighting.rgr.ui.components.SensorSparkline
import ua.kpi.iot_lighting.rgr.ui.components.TiltBubble
import ua.kpi.iot_lighting.rgr.ui.components.VectorCompass
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.AzureAccent
import ua.kpi.iot_lighting.rgr.ui.theme.CanvasBase
import ua.kpi.iot_lighting.rgr.ui.theme.CrimsonError
import ua.kpi.iot_lighting.rgr.ui.theme.EmeraldSuccess
import ua.kpi.iot_lighting.rgr.ui.theme.OutlineSubtle
import ua.kpi.iot_lighting.rgr.ui.theme.SlateMuted
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceCard
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceElevated
import ua.kpi.iot_lighting.rgr.ui.theme.TextPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import ua.kpi.iot_lighting.rgr.ui.util.Formatters
import ua.kpi.iot_lighting.rgr.ui.util.SensorFormat
import ua.kpi.iot_lighting.rgr.ui.viewmodel.MonitoringUiState
import ua.kpi.iot_lighting.rgr.ui.viewmodel.MonitoringViewModel
import ua.kpi.iot_lighting.rgr.ui.viewmodel.viewModelWithFactory
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Екран моніторингу: живі сенсори (ПЗ17) і користувацькі компоненти (ПЗ20).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonitoringScreen(container: AppContainer) {
    val viewModel: MonitoringViewModel = viewModelWithFactory {
        MonitoringViewModel(
            sensorRepository = container.sensorRepository,
            alertsRepository = container.alertsRepository,
            thresholdStore = container.sensorThresholdStore,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var section by rememberSaveable { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        viewModel.start()
        onDispose { viewModel.stop() }
    }

    LaunchedEffect(state.lastAlertMessage) {
        val message = state.lastAlertMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.dismissAlertMessage()
    }

    Scaffold(
        containerColor = CanvasBase,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CanvasBase),
                title = {
                    Column {
                        Text("Моніторинг сенсорів", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "ПЗ17 · ПЗ20 · живі дані телефону",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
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
            StatusCard(state)
            Spacer(Modifier.height(12.dp))
            TabRow(
                selectedTabIndex = section,
                containerColor = CanvasBase,
                contentColor = AmberPrimary,
            ) {
                Tab(
                    selected = section == 0,
                    onClick = { section = 0 },
                    text = { Text("Датчики") },
                )
                Tab(
                    selected = section == 1,
                    onClick = { section = 1 },
                    text = { Text("Компоненти") },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (section == 0) {
                SensorsSection(
                    state = state,
                    onToggleSensor = viewModel::toggleSensor,
                    onShowAll = viewModel::showAllSensors,
                    onThresholdChange = viewModel::setThreshold,
                    onThresholdReset = viewModel::resetThreshold,
                    onTableTypes = viewModel::setTableTypes,
                    onMinMagnitude = viewModel::setMinMagnitude,
                    onSort = viewModel::setSort,
                )
            } else {
                ComponentsSection(state)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusCard(state: MonitoringUiState) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(
                            if (state.isRunning) EmeraldSuccess else SlateMuted,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.isRunning) "Сенсори активні" else "Моніторинг зупинено",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${state.visibleSensors.size} з ${state.availableSensors.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberPrimary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Батарея: ${state.batteryLevel?.let { "$it%" } ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Темп. пристрою: ${
                        state.deviceTemperatureC?.let {
                            String.format(java.util.Locale.forLanguageTag("uk-UA"), "%.1f", it) + " °C"
                        } ?: "—"
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Text(
                text = "Температура береться з датчика батареї: окремого ambient-сенсора телефон не має.",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun SensorsSection(
    state: MonitoringUiState,
    onToggleSensor: (SensorType) -> Unit,
    onShowAll: () -> Unit,
    onThresholdChange: (SensorThreshold) -> Unit,
    onThresholdReset: (SensorType) -> Unit,
    onTableTypes: (Set<SensorType>) -> Unit,
    onMinMagnitude: (Float) -> Unit,
    onSort: (SensorSort) -> Unit,
) {
    if (state.availableSensors.isEmpty()) {
        EmptyCard("На цьому пристрої не знайдено сенсорів")
        return
    }

    Text(
        text = "Які сенсори показувати",
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
    )
    Spacer(Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = state.selectedSensors.size == state.availableSensors.size,
                onClick = onShowAll,
                label = { Text("Усі") },
                colors = chipColors(),
            )
        }
        items(state.availableSensors) { type ->
            FilterChip(
                selected = type in state.selectedSensors,
                onClick = { onToggleSensor(type) },
                label = { Text(type.shortLabel()) },
                colors = chipColors(),
            )
        }
    }
    Spacer(Modifier.height(12.dp))

    val visible = state.visibleSensors
    if (visible.isEmpty()) {
        EmptyCard("Виберіть хоча б один сенсор")
    } else {
        visible.forEach { type ->
            val reading = state.readings[type]
            val threshold = state.thresholds[type] ?: SensorThreshold.defaults(type)
            SensorCard(
                type = type,
                reading = reading,
                history = state.history[type].orEmpty(),
                threshold = threshold,
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    Spacer(Modifier.height(8.dp))
    ThresholdPanel(
        state = state,
        onChange = onThresholdChange,
        onReset = onThresholdReset,
    )
    Spacer(Modifier.height(16.dp))
    MeasurementsTable(
        state = state,
        onTypes = onTableTypes,
        onMinMagnitude = onMinMagnitude,
        onSort = onSort,
    )
}

@Composable
private fun SensorCard(
    type: SensorType,
    reading: SensorReading?,
    history: List<SensorReading>,
    threshold: SensorThreshold,
) {
    val status = when {
        reading == null -> "немає даних" to SlateMuted
        !threshold.enabled -> "пороги вимкнено" to TextSecondary
        reading.magnitude > threshold.max -> "вище межі" to CrimsonError
        reading.magnitude < threshold.min -> "нижче межі" to CrimsonError
        else -> "у нормі" to EmeraldSuccess
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    imageVector = type.icon(),
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = type.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = status.first,
                    style = MaterialTheme.typography.labelSmall,
                    color = status.second,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                Text(
                    text = reading?.let { SensorFormat.value(type, it.magnitude) } ?: "—",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = type.unit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                SensorSparkline(
                    values = history.map { it.magnitude },
                    color = if (status.second == CrimsonError) CrimsonError else AzureAccent,
                    modifier = Modifier
                        .width(120.dp)
                        .height(40.dp),
                )
            }
            if (reading != null) {
                Text(
                    text = SensorFormat.axes(reading),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (threshold.enabled) {
                Text(
                    text = "Межі: ${SensorFormat.value(type, threshold.min)}…" +
                        "${SensorFormat.value(type, threshold.max)} ${type.unit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ThresholdPanel(
    state: MonitoringUiState,
    onChange: (SensorThreshold) -> Unit,
    onReset: (SensorType) -> Unit,
) {
    var selectedType by rememberSaveable { mutableStateOf(state.availableSensors.firstOrNull()?.name) }
    val type = SensorType.fromName(selectedType) ?: state.availableSensors.firstOrNull() ?: return
    val threshold = state.thresholds[type] ?: SensorThreshold.defaults(type)
    val bounds = SensorThreshold.bounds(type)
    val step = SensorThreshold.step(type)

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Пороги сповіщень",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = "Перетин межі створює подію та системне сповіщення",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.availableSensors) { item ->
                    FilterChip(
                        selected = item == type,
                        onClick = { selectedType = item.name },
                        label = { Text(item.shortLabel()) },
                        colors = chipColors(),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = "Пороги для: ${type.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = threshold.enabled,
                    onCheckedChange = { onChange(threshold.copy(enabled = it)) },
                )
            }
            SteppedSlider(
                label = "Нижня межа",
                value = threshold.min,
                range = bounds,
                step = step,
                enabled = threshold.enabled,
            ) { newValue ->
                onChange(
                    threshold.copy(
                        min = newValue.coerceAtMost(threshold.max - step),
                    ),
                )
            }
            SteppedSlider(
                label = "Верхня межа",
                value = threshold.max,
                range = bounds,
                step = step,
                enabled = threshold.enabled,
            ) { newValue ->
                onChange(
                    threshold.copy(
                        max = newValue.coerceAtLeast(threshold.min + step),
                    ),
                )
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = "Діапазон: ${SensorFormat.value(type, threshold.min)} – " +
                        "${SensorFormat.value(type, threshold.max)} ${type.unit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onReset(type) }) {
                    Text("Скинути", color = AmberPrimary)
                }
            }
        }
    }
}

@Composable
private fun SteppedSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Text(
        text = "$label: ${SensorFormat.number(value)}",
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) TextPrimary else SlateMuted,
    )
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = { raw -> onChange(roundToStep(raw, step).coerceIn(range)) },
        valueRange = range,
        enabled = enabled,
    )
}

@Composable
private fun MeasurementsTable(
    state: MonitoringUiState,
    onTypes: (Set<SensorType>) -> Unit,
    onMinMagnitude: (Float) -> Unit,
    onSort: (SensorSort) -> Unit,
) {
    Text(
        text = "Журнал вимірювань",
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
    )
    Text(
        text = "Фільтр за типом і значенням, сортування за часом або величиною",
        style = MaterialTheme.typography.labelSmall,
        color = SlateMuted,
    )
    Spacer(Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = state.filter.types.isEmpty(),
                onClick = { onTypes(emptySet()) },
                label = { Text("Усі типи") },
                colors = chipColors(),
            )
        }
        items(state.availableSensors) { type ->
            FilterChip(
                selected = type in state.filter.types,
                onClick = {
                    val current = state.filter.types
                    onTypes(if (type in current) current - type else current + type)
                },
                label = { Text(type.shortLabel()) },
                colors = chipColors(),
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = "Мінімальне значення: ${
            SensorFormat.number(state.filter.minMagnitude)
        }",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
    )
    Slider(
        value = state.filter.minMagnitude,
        onValueChange = { onMinMagnitude(roundToStep(it, 5f)) },
        valueRange = 0f..2000f,
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SensorSort.entries) { sort ->
            FilterChip(
                selected = state.filter.sort == sort,
                onClick = { onSort(sort) },
                label = { Text(sort.label()) },
                colors = chipColors(),
            )
        }
    }
    Spacer(Modifier.height(8.dp))

    val rows = state.tableRows.take(MAX_TABLE_ROWS)
    if (rows.isEmpty()) {
        EmptyCard("За поточним фільтром немає вимірювань")
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard, RoundedCornerShape(16.dp))
                .padding(vertical = 6.dp),
        ) {
            rows.forEachIndexed { index, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (index % 2 == 0) Color.Transparent else SurfaceElevated.copy(alpha = 0.4f),
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.type.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = row.axes,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                        )
                    }
                    Text(
                        text = "${SensorFormat.value(row.type, row.value)} ${row.type.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = Formatters.formatTimeWithMillis(row.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
            Text(
                text = "Показано ${rows.size} з ${state.tableRows.size}",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ComponentsSection(state: MonitoringUiState) {
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var scale by rememberSaveable { mutableStateOf(1f) }
    val color = when (colorIndex) {
        0 -> AmberPrimary
        1 -> AzureAccent
        else -> EmeraldSuccess
    }
    val accelerometer = state.readings[SensorType.ACCELEROMETER]
    val light = state.readings[SensorType.LIGHT]
    val magnetometer = state.readings[SensorType.MAGNETOMETER]
    val gyroscope = state.readings[SensorType.GYROSCOPE]

    Text(
        text = "Налаштування компонентів",
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Бурштин", "Лазур", "Смарагд").forEachIndexed { index, label ->
            FilterChip(
                selected = colorIndex == index,
                onClick = { colorIndex = index },
                label = { Text(label) },
                colors = chipColors(),
            )
        }
    }
    Text(
        text = "Масштаб: ${String.format(java.util.Locale.forLanguageTag("uk-UA"), "%.2f", scale)}",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
    )
    Slider(
        value = scale,
        onValueChange = { scale = it },
        valueRange = 0.6f..1.4f,
    )

    WidgetCard(
        title = "Нахил опори · акселерометр",
        subtitle = "Бульбашка зміщується за прискоренням X/Y; колір і масштаб — параметри",
    ) {
        TiltBubble(
            x = accelerometer?.x ?: 0f,
            y = accelerometer?.y ?: 0f,
            color = color,
            scale = scale,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp),
        )
    }
    WidgetCard(
        title = "Рівень освітленості · датчик світла",
        subtitle = "Логарифмічна шкала 1…2000 лк із плавною анімацією",
    ) {
        RadialGauge(
            value = light?.magnitude ?: 0f,
            maxValue = 2000f,
            unit = "лк",
            label = "освітленість",
            color = color,
            logarithmic = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
        )
    }
    WidgetCard(
        title = "Орієнтація · магнітометр і гіроскоп",
        subtitle = "Стрілка показує азимут; гіроскоп підтверджує обертання",
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            VectorCompass(
                azimuthDeg = magnetometer?.let { azimuthDegrees(it) } ?: 0f,
                color = color,
                scale = scale,
                modifier = Modifier
                    .size(170.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = "Азимут: ${
                        magnetometer?.let {
                            SensorFormat.value(SensorType.LIGHT, azimuthDegrees(it)) + "°"
                        } ?: "—"
                    }",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Text(
                    text = "Гіроскоп: ${
                        gyroscope?.let { SensorFormat.reading(it) } ?: "—"
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
    WidgetCard(
        title = "Історія обраного сенсора",
        subtitle = "Останні 120 вимірювань у вигляді спарклайну",
    ) {
        var typeName by rememberSaveable { mutableStateOf(SensorType.entries.first().name) }
        val type = SensorType.fromName(typeName) ?: SensorType.LIGHT
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.availableSensors) { item ->
                FilterChip(
                    selected = item == type,
                    onClick = { typeName = item.name },
                    label = { Text(item.shortLabel()) },
                    colors = chipColors(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        SensorSparkline(
            values = state.history[type].orEmpty().map { it.magnitude },
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        )
    }
}

@Composable
private fun WidgetCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun EmptyCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = AmberPrimary,
    selectedLabelColor = CanvasBase,
    labelColor = TextSecondary,
    containerColor = SurfaceElevated,
)

private fun SensorType.shortLabel(): String = when (this) {
    SensorType.LIGHT -> "Світло"
    SensorType.ACCELEROMETER -> "Акселерометр"
    SensorType.GYROSCOPE -> "Гіроскоп"
    SensorType.MAGNETOMETER -> "Магнітометр"
    SensorType.PROXIMITY -> "Наближення"
}

private fun SensorType.icon() = when (this) {
    SensorType.LIGHT -> Icons.Filled.WbSunny
    SensorType.ACCELEROMETER -> Icons.Filled.Speed
    SensorType.GYROSCOPE -> Icons.Filled.Explore
    SensorType.MAGNETOMETER -> Icons.Filled.Explore
    SensorType.PROXIMITY -> Icons.Filled.NearMe
}

private fun SensorSort.label(): String = when (this) {
    SensorSort.NEWEST -> "Нові"
    SensorSort.OLDEST -> "Старі"
    SensorSort.VALUE_DESC -> "За значенням"
    SensorSort.TYPE -> "За типом"
}

private fun roundToStep(value: Float, step: Float): Float {
    if (step <= 0f) return value
    return (value / step).roundToInt() * step
}

/** Азимут за координатами магнітометра: 0° — північ, за годинниковою стрілкою. */
private fun azimuthDegrees(reading: SensorReading): Float {
    val degrees = Math.toDegrees(atan2(reading.y.toDouble(), reading.x.toDouble())).toFloat()
    return (degrees + 360f) % 360f
}

private const val MAX_TABLE_ROWS = 40
