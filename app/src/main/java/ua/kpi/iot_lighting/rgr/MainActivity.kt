package ua.kpi.iot_lighting.rgr

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ua.kpi.iot_lighting.rgr.di.AppContainer
import ua.kpi.iot_lighting.rgr.ui.navigation.MainTabs
import ua.kpi.iot_lighting.rgr.ui.screens.login.LoginScreen
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.CanvasBase
import ua.kpi.iot_lighting.rgr.ui.theme.IoTLightingTheme
import ua.kpi.iot_lighting.rgr.ui.viewmodel.LoginViewModel
import ua.kpi.iot_lighting.rgr.ui.viewmodel.viewModelWithFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RgrApplication).container
        setContent {
            IoTLightingTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CanvasBase,
                ) {
                    AppRoot(container = container)
                }
            }
        }
    }
}

@Composable
private fun AppRoot(container: AppContainer) {
    var sessionRestored by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        container.authRepository.restoreSession()
        sessionRestored = true
    }

    val session by container.authRepository.currentSession.collectAsStateWithLifecycle()

    if (!sessionRestored) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = AmberPrimary)
        }
        return
    }

    val activeSession = session
    if (activeSession == null) {
        val loginVm: LoginViewModel = viewModelWithFactory {
            LoginViewModel(container.authRepository)
        }
        val loginState by loginVm.state.collectAsStateWithLifecycle()
        LoginScreen(
            uiState = loginState,
            onEmailChange = loginVm::onEmailChange,
            onPasswordChange = loginVm::onPasswordChange,
            onFillOperator = loginVm::fillDemoOperator,
            onFillAdmin = loginVm::fillDemoAdmin,
            onSubmit = loginVm::submit,
        )
    } else {
        RequestNotificationPermissionOnce()
        MainTabs(
            container = container,
            session = activeSession,
            onLogout = {
                scope.launch {
                    container.lightingRepository.clearLocalCache()
                    container.authRepository.logout()
                }
            },
        )
    }
}

/**
 * Android 13+ показує сповіщення лише після явного дозволу.
 * Питаємо один раз після входу; відмова не блокує застосунок.
 */
@Composable
private fun RequestNotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
