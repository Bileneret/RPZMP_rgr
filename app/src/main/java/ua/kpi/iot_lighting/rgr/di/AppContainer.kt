package ua.kpi.iot_lighting.rgr.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import ua.kpi.iot_lighting.rgr.data.auth.TokenStorage
import ua.kpi.iot_lighting.rgr.data.auth.TokenStore
import ua.kpi.iot_lighting.rgr.data.error.AndroidErrorLogger
import ua.kpi.iot_lighting.rgr.data.error.AndroidNetworkChecker
import ua.kpi.iot_lighting.rgr.data.error.ErrorLogger
import ua.kpi.iot_lighting.rgr.data.error.NetworkChecker
import ua.kpi.iot_lighting.rgr.data.local.AppDatabase
import ua.kpi.iot_lighting.rgr.data.local.CacheMetadata
import ua.kpi.iot_lighting.rgr.data.local.SharedPreferencesCacheMetadata
import ua.kpi.iot_lighting.rgr.data.location.FusedLocationDataSource
import ua.kpi.iot_lighting.rgr.data.location.LocationDataSource
import ua.kpi.iot_lighting.rgr.data.remote.RetrofitFactory
import ua.kpi.iot_lighting.rgr.data.repository.AuthRepositoryImpl
import ua.kpi.iot_lighting.rgr.data.repository.LightingRepositoryImpl
import ua.kpi.iot_lighting.rgr.data.repository.WeatherRepositoryImpl
import ua.kpi.iot_lighting.rgr.data.source.OpenMeteoWeatherDataSource
import ua.kpi.iot_lighting.rgr.data.source.RetrofitLightingRemoteDataSource
import ua.kpi.iot_lighting.rgr.data.source.RoomLightingLocalDataSource
import ua.kpi.iot_lighting.rgr.domain.logic.LightingAdvisor
import ua.kpi.iot_lighting.rgr.domain.logic.PowerSimulator
import ua.kpi.iot_lighting.rgr.data.local.AlertSettingsStore
import ua.kpi.iot_lighting.rgr.data.local.SensorThresholdStore
import ua.kpi.iot_lighting.rgr.data.notification.AndroidAlertNotifier
import ua.kpi.iot_lighting.rgr.data.repository.AlertRepositoryImpl
import ua.kpi.iot_lighting.rgr.data.repository.EnergyRepositoryImpl
import ua.kpi.iot_lighting.rgr.data.sensor.AndroidSensorRepository
import ua.kpi.iot_lighting.rgr.domain.repository.AlertRepository
import ua.kpi.iot_lighting.rgr.domain.repository.AuthRepository
import ua.kpi.iot_lighting.rgr.domain.repository.EnergyRepository
import ua.kpi.iot_lighting.rgr.domain.repository.SensorRepository
import ua.kpi.iot_lighting.rgr.domain.repository.LightingRepository
import ua.kpi.iot_lighting.rgr.domain.repository.WeatherRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val tokenStorage: TokenStorage by lazy { TokenStore(appContext) }
    val cacheMetadata: CacheMetadata by lazy { SharedPreferencesCacheMetadata(appContext) }
    val networkChecker: NetworkChecker by lazy { AndroidNetworkChecker(appContext) }
    val errorLogger: ErrorLogger by lazy { AndroidErrorLogger(appContext) }

    private val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    private val lightingApi by lazy {
        RetrofitFactory.createLightingApi(
            bearerHeaderProvider = { authRepository.tokenHeader() },
        )
    }

    private val weatherApi by lazy {
        RetrofitFactory.createWeatherApi()
    }

    val authRepository: AuthRepository by lazy {
        AuthRepositoryImpl(
            api = lightingApi,
            tokenStorage = tokenStorage,
            networkChecker = networkChecker,
            errorLogger = errorLogger,
        )
    }

    val lightingRepository: LightingRepository by lazy {
        LightingRepositoryImpl(
            local = RoomLightingLocalDataSource(database.lightDeviceDao()),
            remote = RetrofitLightingRemoteDataSource(lightingApi),
            cacheMetadata = cacheMetadata,
            networkChecker = networkChecker,
            errorLogger = errorLogger,
        )
    }

    val weatherRepository: WeatherRepository by lazy {
        WeatherRepositoryImpl(
            remote = OpenMeteoWeatherDataSource(weatherApi),
            cacheMetadata = cacheMetadata,
            networkChecker = networkChecker,
            errorLogger = errorLogger,
        )
    }

    val locationDataSource: LocationDataSource by lazy {
        FusedLocationDataSource(appContext)
    }

    val powerSimulator: PowerSimulator by lazy {
        PowerSimulator(
            baseTotalsFlow = lightingRepository.observeDevices().map {
                LightingAdvisor.computeTotals(it)
            },
            scope = appScope,
        )
    }

    /** Живі сенсори телефону (ПЗ17). */
    val sensorRepository: SensorRepository by lazy {
        AndroidSensorRepository(appContext)
    }

    /** Пороги сенсорів, які користувач змінює на панелі (ПЗ17). */
    val sensorThresholdStore: SensorThresholdStore by lazy {
        SensorThresholdStore(appContext)
    }

    /** Журнал подій і налаштування сповіщень (ПЗ18). */
    val alertsRepository: AlertRepository by lazy {
        AlertRepositoryImpl(
            dao = database.alertEventDao(),
            settingsStore = AlertSettingsStore(appContext),
            notifier = AndroidAlertNotifier(appContext),
        )
    }

    /** Дані для графіків енергоспоживання (ПЗ19). */
    val energyRepository: EnergyRepository by lazy {
        EnergyRepositoryImpl(lightingRepository)
    }
}
