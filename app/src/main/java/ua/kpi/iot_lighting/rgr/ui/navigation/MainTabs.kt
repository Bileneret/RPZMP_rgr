package ua.kpi.iot_lighting.rgr.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ua.kpi.iot_lighting.rgr.di.AppContainer
import ua.kpi.iot_lighting.rgr.domain.model.TokenPayload
import ua.kpi.iot_lighting.rgr.ui.screens.about.AboutScreen
import ua.kpi.iot_lighting.rgr.ui.screens.alerts.AlertsScreen
import ua.kpi.iot_lighting.rgr.ui.screens.analytics.AnalyticsScreen
import ua.kpi.iot_lighting.rgr.ui.screens.devices.DeviceListScreen
import ua.kpi.iot_lighting.rgr.ui.screens.monitoring.MonitoringScreen
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.CanvasBase
import ua.kpi.iot_lighting.rgr.ui.theme.SurfaceCard
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import ua.kpi.iot_lighting.rgr.ui.viewmodel.DeviceListViewModel
import ua.kpi.iot_lighting.rgr.ui.viewmodel.viewModelWithFactory

/**
 * Головна навігація застосунку.
 *
 * Чотири вкладки нижньої панелі описані маршрутами Navigation Compose,
 * екран «Про застосунок» винесено в окремий маршрут без нижньої панелі.
 * Стан вкладок зберігається між перемиканнями, системна кнопка «Назад»
 * обробляється NavHost, а не ручним прапорцем у Activity.
 */
enum class AppTab(
    val route: String,
    val title: String,
    val icon: ImageVector,
) {
    DEVICES("devices", "Світильники", Icons.Outlined.Lightbulb),
    MONITORING("monitoring", "Моніторинг", Icons.Outlined.Sensors),
    ANALYTICS("analytics", "Аналітика", Icons.Outlined.BarChart),
    ALERTS("alerts", "Сповіщення", Icons.Outlined.Notifications),
}

const val ABOUT_ROUTE = "about"

@Composable
fun MainTabs(
    container: AppContainer,
    session: TokenPayload,
    onLogout: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = AppTab.entries.any { it.route == currentRoute }

    Scaffold(
        containerColor = CanvasBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = SurfaceCard) {
                    AppTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    // Вкладки не накопичуються в стеку: повернення
                                    // завжди веде до стартового екрана гілки.
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.title) },
                            label = { Text(item.title) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CanvasBase,
                                selectedTextColor = AmberPrimary,
                                indicatorColor = AmberPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            NavHost(
                navController = navController,
                startDestination = AppTab.DEVICES.route,
            ) {
                composable(AppTab.DEVICES.route) {
                    DevicesTab(
                        container = container,
                        session = session,
                        onOpenAbout = { navController.navigate(ABOUT_ROUTE) },
                        onLogout = onLogout,
                    )
                }
                composable(AppTab.MONITORING.route) { MonitoringScreen(container) }
                composable(AppTab.ANALYTICS.route) { AnalyticsScreen(container) }
                composable(AppTab.ALERTS.route) { AlertsScreen(container) }
                composable(ABOUT_ROUTE) {
                    AboutScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

@Composable
private fun DevicesTab(
    container: AppContainer,
    session: TokenPayload,
    onOpenAbout: () -> Unit,
    onLogout: () -> Unit,
) {
    val deviceVm: DeviceListViewModel = viewModelWithFactory {
        DeviceListViewModel(
            lightingRepository = container.lightingRepository,
            weatherRepository = container.weatherRepository,
            authRepository = container.authRepository,
            locationDataSource = container.locationDataSource,
            powerSimulator = container.powerSimulator,
        )
    }
    val uiState by deviceVm.state.collectAsStateWithLifecycle()
    DeviceListScreen(
        uiState = uiState,
        userRole = session.role,
        userEmail = session.subject,
        onSync = deviceVm::syncNow,
        onTogglePower = deviceVm::togglePower,
        onAddDevice = deviceVm::addDevice,
        onDeleteDevice = deviceVm::deleteDevice,
        onSelectDevice = deviceVm::selectDevice,
        onSearchQueryChange = deviceVm::onSearchQueryChange,
        onStatusFilterChange = deviceVm::onStatusFilterChange,
        onZoneSelected = deviceVm::onZoneSelected,
        onMinPowerChange = deviceVm::onMinPowerChange,
        onSortOptionChange = deviceVm::onSortOptionChange,
        onResetFilters = deviceVm::resetFilters,
        onLocationPermissionResult = deviceVm::onLocationPermissionResult,
        onSyncPermissionFromSystem = deviceVm::onAppResume,
        onRefreshLocation = deviceVm::refreshLocation,
        onSetFaultMode = deviceVm::setFaultMode,
        onDismissError = deviceVm::clearError,
        onOpenAbout = onOpenAbout,
        onLogout = onLogout,
    )
}
