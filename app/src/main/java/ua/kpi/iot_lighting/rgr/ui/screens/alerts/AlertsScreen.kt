package ua.kpi.iot_lighting.rgr.ui.screens.alerts

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.iot_lighting.rgr.di.AppContainer
import ua.kpi.iot_lighting.rgr.domain.model.AlertCategory
import ua.kpi.iot_lighting.rgr.domain.model.AlertEvent
import ua.kpi.iot_lighting.rgr.domain.model.AlertLevel
import ua.kpi.iot_lighting.rgr.domain.model.AlertStatus
import ua.kpi.iot_lighting.rgr.ui.theme.AmberContainer
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.AzureAccent
import ua.kpi.iot_lighting.rgr.ui.theme.CanvasBase
import ua.kpi.iot_lighting.rgr.ui.theme.CrimsonError
import ua.kpi.iot_lighting.rgr.ui.theme.EmeraldSuccess
import ua.kpi.iot_lighting.rgr.ui.theme.SlateMuted
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceCard
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceElevated
import ua.kpi.iot_lighting.rgr.ui.theme.TextPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import ua.kpi.iot_lighting.rgr.ui.util.Formatters
import ua.kpi.iot_lighting.rgr.ui.viewmodel.AlertsViewModel
import ua.kpi.iot_lighting.rgr.ui.viewmodel.viewModelWithFactory

/**
 * Екран сповіщень (ПЗ18): канали, тестові надсилання, відкладене
 * нагадування через WorkManager і журнал подій з інтерактивними діями.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(container: AppContainer) {
    val viewModel: AlertsViewModel = viewModelWithFactory {
        AlertsViewModel(container.alertsRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    var selectedEvent by remember { mutableStateOf<AlertEvent?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    Scaffold(
        containerColor = CanvasBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CanvasBase),
                title = {
                    Column {
                        Text("Сповіщення", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "ПЗ18 · канали, дії та синхронізація",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                },
                actions = {
                    if (state.events.isNotEmpty()) {
                        TextButton(onClick = { showClearDialog = true }) {
                            Text("Очистити", color = TextSecondary)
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
            if (!notificationsEnabled) {
                PermissionBanner(
                    onRequest = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openNotificationSettings(context.packageName, context)
                        }
                    },
                    onOpenSettings = { openNotificationSettings(context.packageName, context) },
                )
                Spacer(Modifier.height(10.dp))
            }

            ChannelsCard(
                enabled = { category -> state.settings.isEnabled(category) },
                onToggle = viewModel::setCategoryEnabled,
                onOpenSettings = { category ->
                    openChannelSettings(context.packageName, category.channelId, context)
                },
            )
            Spacer(Modifier.height(12.dp))

            TestCard(
                onTestThreshold = { viewModel.postTest(AlertCategory.THRESHOLD) },
                onTestReminder = { viewModel.postTest(AlertCategory.REMINDER) },
                onTestService = { viewModel.postTest(AlertCategory.SERVICE) },
                onSchedule = viewModel::scheduleReminder,
                scheduledMinutes = state.lastScheduledMinutes,
            )
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Журнал подій",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Нових: ${state.newCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.newCount > 0) AmberPrimary else TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
            if (state.events.isEmpty()) {
                EmptyAlertsCard()
            } else {
                state.events.take(MAX_EVENTS).forEach { event ->
                    AlertCard(
                        event = event,
                        onAcknowledge = { viewModel.acknowledge(event.id) },
                        onSnooze = { viewModel.snooze(event.id) },
                        onDetails = { selectedEvent = event },
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Text(
                    text = "Показано ${minOf(state.events.size, MAX_EVENTS)} з ${state.events.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    selectedEvent?.let { event ->
        AlertDetailsDialog(event = event, onDismiss = { selectedEvent = null })
    }
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Очистити журнал?") },
            text = { Text("Усі події зникнуть зі списку. Системні сповіщення в шторці лишаться.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAll()
                        showClearDialog = false
                    },
                ) { Text("Очистити", color = CrimsonError) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Скасувати") }
            },
        )
    }
}

@Composable
private fun PermissionBanner(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AmberContainer),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                text = "Сповіщення вимкнено",
                style = MaterialTheme.typography.titleSmall,
                color = AmberPrimary,
            )
            Text(
                text = "Android 13+ вимагає дозвіл POST_NOTIFICATIONS. Без нього " +
                    "події пишуться в журнал, але не з'являються в шторці.",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRequest,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = CanvasBase,
                    ),
                ) { Text("Дозволити") }
                TextButton(onClick = onOpenSettings) {
                    Text("Налаштування", color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ChannelsCard(
    enabled: (AlertCategory) -> Boolean,
    onToggle: (AlertCategory, Boolean) -> Unit,
    onOpenSettings: (AlertCategory) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Канали сповіщень",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = "Кожна категорія — окремий системний канал зі своїм пріоритетом",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
            )
            Spacer(Modifier.height(8.dp))
            AlertCategory.entries.forEach { category ->
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = enabled(category),
                            onCheckedChange = { onToggle(category, it) },
                        )
                        IconButton(onClick = { onOpenSettings(category) }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Системні налаштування каналу",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = category.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMuted,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun TestCard(
    onTestThreshold: () -> Unit,
    onTestReminder: () -> Unit,
    onTestService: () -> Unit,
    onSchedule: (Int) -> Unit,
    scheduledMinutes: Int?,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Перевірка доставки",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = "Кнопка показує сповіщення негайно, «через N хв» планує WorkManager",
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TestButton("Пороги", onTestThreshold, Modifier.weight(1f))
                TestButton("Нагадування", onTestReminder, Modifier.weight(1f))
                TestButton("Службове", onTestService, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TestButton("Через 1 хв", { onSchedule(1) })
                TestButton("Через 10 хв", { onSchedule(10) })
            }
            if (scheduledMinutes != null) {
                Text(
                    text = "Заплановано нагадування через $scheduledMinutes хв",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TestButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 8.dp,
            vertical = 6.dp,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = SurfaceElevated,
            contentColor = TextPrimary,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun AlertCard(
    event: AlertEvent,
    onAcknowledge: () -> Unit,
    onSnooze: () -> Unit,
    onDetails: () -> Unit,
) {
    val accent = levelColor(event.level)
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (event.level) {
                        AlertLevel.CRITICAL -> Icons.Default.Warning
                        AlertLevel.WARNING -> Icons.Default.NotificationsActive
                        AlertLevel.INFO -> Icons.Default.Info
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = event.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusLabel(event.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor(event.status),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = Formatters.formatTimestamp(event.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                )
                Spacer(Modifier.weight(1f))
                if (event.status != AlertStatus.ACKNOWLEDGED) {
                    TextButton(onClick = onAcknowledge) { Text("Підтвердити") }
                }
                TextButton(onClick = onSnooze) { Text("Відкласти") }
                TextButton(onClick = onDetails) { Text("Деталі") }
            }
        }
    }
}

@Composable
private fun AlertDetailsDialog(event: AlertEvent, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(event.title) },
        text = {
            Column {
                Text(event.message)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Сенсор: ${event.sensorType?.title ?: "нагадування"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Значення: ${event.value?.let { "%.1f".format(it) } ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Джерело: ${event.source.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Час: ${Formatters.formatTimestamp(event.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрити") }
        },
    )
}

@Composable
private fun EmptyAlertsCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "Журнал порожній",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = "Перевищення порогів на екрані «Моніторинг», тестові " +
                    "сповіщення та відкладені нагадування з'являться тут.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

private fun levelColor(level: AlertLevel): Color = when (level) {
    AlertLevel.CRITICAL -> CrimsonError
    AlertLevel.WARNING -> AmberPrimary
    AlertLevel.INFO -> AzureAccent
}

private fun statusLabel(status: AlertStatus): String = when (status) {
    AlertStatus.NEW -> "нова"
    AlertStatus.ACKNOWLEDGED -> "підтверджено"
    AlertStatus.SNOOZED -> "відкладено"
}

private fun statusColor(status: AlertStatus): Color = when (status) {
    AlertStatus.NEW -> AmberPrimary
    AlertStatus.ACKNOWLEDGED -> EmeraldSuccess
    AlertStatus.SNOOZED -> AzureAccent
}

private fun openChannelSettings(packageName: String, channelId: String, context: android.content.Context) {
    // Екран налаштувань каналу існує лише з Android 8.0.
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openNotificationSettings(packageName: String, context: android.content.Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private const val MAX_EVENTS = 50
