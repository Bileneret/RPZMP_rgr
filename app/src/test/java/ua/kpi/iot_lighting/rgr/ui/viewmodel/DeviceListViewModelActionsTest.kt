package ua.kpi.iot_lighting.rgr.ui.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.MainDispatcherRule
import ua.kpi.iot_lighting.rgr.data.location.LocationDataSource
import ua.kpi.iot_lighting.rgr.domain.logic.PowerSimulator
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.GeoPoint
import ua.kpi.iot_lighting.rgr.domain.model.LightDevice
import ua.kpi.iot_lighting.rgr.domain.model.LightingTotals
import ua.kpi.iot_lighting.rgr.domain.model.LocationState
import ua.kpi.iot_lighting.rgr.domain.model.Role
import ua.kpi.iot_lighting.rgr.domain.model.TokenPayload
import ua.kpi.iot_lighting.rgr.domain.model.UiError
import ua.kpi.iot_lighting.rgr.domain.model.WeatherInsight
import ua.kpi.iot_lighting.rgr.domain.model.WeatherSyncResult
import ua.kpi.iot_lighting.rgr.domain.repository.AuthRepository
import ua.kpi.iot_lighting.rgr.domain.repository.LightingRepository
import ua.kpi.iot_lighting.rgr.domain.repository.WeatherRepository

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceListViewModelActionsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val seed = listOf(
        LightDevice(1L, "Ліхтар Центр", "Вулиця", 120, true, 47.9108, 33.3924, 100L),
        LightDevice(2L, "Склад Секція Б", "Склад", 200, false, 47.9154, 33.3976, 300L),
    )

    @Test
    fun `init loads cached timestamp and auto syncs`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeLightingRepo(seed).apply { lastSynced = 777L }
        val vm = newVm(repo = repo, autoSync = true)
        collectState(vm)

        advanceUntilIdle()

        assertEquals(1, repo.syncCalls)
        assertEquals(777L, vm.state.value.lastSyncedAtMillis)
        assertFalse(vm.state.value.isSyncing)
    }

    @Test
    fun `sync failure with populated cache surfaces server error without retry`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed).apply {
                syncHandler = { Result.failure(DomainErrorException(UiError.Server(500, "boom"))) }
            }
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.syncNow()
            advanceUntilIdle()

            assertEquals(1, repo.syncCalls)
            val error = vm.state.value.error as UiError.Server
            assertEquals(500, error.code)
            assertTrue(error.isRetryable)
            assertFalse(vm.state.value.isSyncing)
        }

    @Test
    fun `sync retries once when cache is empty and keeps final error`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(emptyList()).apply {
                syncHandler = {
                    Result.failure(
                        DomainErrorException(UiError.Network("offline #$syncCalls")),
                    )
                }
            }
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.syncNow()
            advanceUntilIdle()

            assertEquals(2, repo.syncCalls)
            assertEquals("offline #2", (vm.state.value.error as UiError.Network).message)
            assertFalse(vm.state.value.isSyncing)
        }

    @Test
    fun `sync retry after empty cache can recover`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeLightingRepo(emptyList()).apply {
            syncHandler = {
                if (syncCalls == 1) {
                    Result.failure(DomainErrorException(UiError.Network("temporary")))
                } else {
                    Result.success(Unit)
                }
            }
        }
        val vm = newVm(repo = repo)
        collectState(vm)
        advanceUntilIdle()

        vm.syncNow()
        advanceUntilIdle()

        assertEquals(2, repo.syncCalls)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isSyncing)
    }

    @Test
    fun `sync keeps previous fault mode when fault query fails`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed).apply {
                faultHandler = { Result.success("500") }
            }
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.syncNow()
            advanceUntilIdle()
            assertEquals("500", vm.state.value.faultMode)

            repo.faultHandler = { Result.failure(DomainErrorException(UiError.Network("down"))) }
            vm.syncNow()
            advanceUntilIdle()

            assertEquals("500", vm.state.value.faultMode)
            assertNull(vm.state.value.error)
        }

    @Test
    fun `duplicate toggle is ignored while request is pending`() =
        runTest(mainDispatcherRule.dispatcher) {
            val pending = CompletableDeferred<Result<Unit>>()
            val repo = FakeLightingRepo(seed).apply {
                powerHandler = { _, _ -> pending.await() }
            }
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.togglePower(seed[0])
            runCurrent()
            assertTrue(1L in vm.state.value.pendingDeviceIds)

            vm.togglePower(seed[0])
            runCurrent()

            assertEquals(listOf(1L to false), repo.powerCalls)
            assertEquals(1, repo.powerCalls.size)

            pending.complete(Result.success(Unit))
            advanceUntilIdle()

            assertFalse(1L in vm.state.value.pendingDeviceIds)
        }

    @Test
    fun `toggle failure clears pending and exposes error`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed).apply {
                powerHandler = { _, _ ->
                    Result.failure(DomainErrorException(UiError.Unauthorized("expired")))
                }
            }
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.togglePower(seed[1])
            advanceUntilIdle()

            assertTrue(vm.state.value.error is UiError.Unauthorized)
            assertTrue(vm.state.value.pendingDeviceIds.isEmpty())
            assertEquals(listOf(2L to true), repo.powerCalls)
        }

    @Test
    fun `add success selects created device and failure records validation error`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed)
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.addDevice("Нова опора", "Парк", 90, 47.9, 33.4)
            advanceUntilIdle()

            assertEquals(99L, vm.state.value.selectedDeviceId)
            assertFalse(vm.state.value.isSyncing)
            assertNull(vm.state.value.error)
            assertTrue(vm.state.value.allDevices.any { it.id == 99L })

            repo.addHandler = { _, _, _, _, _ ->
                Result.failure(DomainErrorException(UiError.Validation("bad")))
            }
            vm.addDevice("", "", 0, 0.0, 0.0)
            advanceUntilIdle()

            assertTrue(vm.state.value.error is UiError.Validation)
            assertEquals(99L, vm.state.value.selectedDeviceId)
            assertFalse(vm.state.value.isSyncing)
        }

    @Test
    fun `delete success clears selection and failure keeps device`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed)
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            vm.selectDevice(1L)
            runCurrent()
            vm.deleteDevice(1L)
            advanceUntilIdle()

            assertNull(vm.state.value.selectedDeviceId)
            assertTrue(vm.state.value.allDevices.none { it.id == 1L })
            assertTrue(vm.state.value.pendingDeviceIds.isEmpty())

            repo.deleteHandler = {
                Result.failure(DomainErrorException(UiError.Server(500, "cannot delete")))
            }
            vm.selectDevice(2L)
            runCurrent()
            vm.deleteDevice(2L)
            advanceUntilIdle()

            assertTrue(vm.state.value.allDevices.any { it.id == 2L })
            // Вибір скидається, щойно видалення цільового вузла було ініційовано
            assertNull(vm.state.value.selectedDeviceId)
            assertTrue(vm.state.value.error is UiError.Server)
            assertTrue(vm.state.value.pendingDeviceIds.isEmpty())
        }

    @Test
    fun `zone selection toggles and min power clamps to zero`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = newVm()
            collectState(vm)
            advanceUntilIdle()

            vm.onZoneSelected("Парк")
            runCurrent()
            assertEquals("Парк", vm.state.value.filterSort.selectedZone)

            vm.onZoneSelected("Парк")
            runCurrent()
            assertNull(vm.state.value.filterSort.selectedZone)

            vm.onZoneSelected("Парк")
            vm.onZoneSelected("Вулиця")
            runCurrent()
            assertEquals("Вулиця", vm.state.value.filterSort.selectedZone)

            vm.onMinPowerChange(-50)
            runCurrent()
            assertEquals(0, vm.state.value.filterSort.minPowerW)

            vm.onMinPowerChange(120)
            runCurrent()
            assertEquals(120, vm.state.value.filterSort.minPowerW)
        }

    @Test
    fun `setFaultMode updates only on success and clearError resets banner`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakeLightingRepo(seed)
            val vm = newVm(repo = repo)
            collectState(vm)
            advanceUntilIdle()

            repo.setFaultHandler = {
                Result.failure(DomainErrorException(UiError.Network("down")))
            }
            vm.setFaultMode("500")
            advanceUntilIdle()

            assertEquals("none", vm.state.value.faultMode)
            assertTrue(vm.state.value.error is UiError.Network)

            vm.clearError()
            runCurrent()
            assertNull(vm.state.value.error)

            repo.setFaultHandler = { Result.success(Unit) }
            vm.setFaultMode("slow")
            advanceUntilIdle()

            assertEquals("slow", vm.state.value.faultMode)
            assertNull(vm.state.value.error)
        }

    @Test
    fun `logout clears local cache and auth session`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeLightingRepo(seed)
        val auth = FakeAuthRepo()
        val vm = newVm(repo = repo, auth = auth)
        collectState(vm)
        advanceUntilIdle()

        vm.logout()
        advanceUntilIdle()

        assertTrue(repo.cleared)
        assertEquals(1, auth.logoutCalls)
        assertNull(auth.currentSession.value)
        assertTrue(vm.state.value.allDevices.isEmpty())
    }

    @Test
    fun `refresh location without permission reports required and does not fetch`() =
        runTest(mainDispatcherRule.dispatcher) {
            val location = FakeLocationDs(granted = false)
            val vm = newVm(location = location)
            collectState(vm)
            advanceUntilIdle()

            vm.refreshLocation()
            runCurrent()

            assertEquals(LocationState.PermissionRequired, vm.state.value.locationState)
            assertEquals(0, location.fetchCalls)
        }

    @Test
    fun `refresh location with permission publishes point and nearby badges`() =
        runTest(mainDispatcherRule.dispatcher) {
            val available = LocationState.Available(
                point = GeoPoint(47.9108, 33.3924),
                accuracyMeters = 5f,
                updatedAtMillis = 1_000L,
            )
            val location = FakeLocationDs(
                granted = true,
                streamState = LocationState.Loading,
                fetchResult = available,
            )
            val vm = newVm(location = location)
            collectState(vm)
            advanceUntilIdle()

            vm.refreshLocation()
            advanceUntilIdle()

            assertEquals(available, vm.state.value.locationState)
            assertEquals(1, location.fetchCalls)
            assertEquals(0, vm.state.value.nearbyDistancesMeters[1L])
            assertTrue(2L in vm.state.value.nearbyDistancesMeters)
        }

    @Test
    fun `revoked permission returns screen to permission required`() =
        runTest(mainDispatcherRule.dispatcher) {
            val location = FakeLocationDs(granted = true, streamState = LocationState.Loading)
            val vm = newVm(location = location)
            collectState(vm)
            advanceUntilIdle()
            assertEquals(LocationState.Loading, vm.state.value.locationState)

            location.granted = false
            vm.onLocationPermissionResult(false)
            runCurrent()

            assertEquals(LocationState.PermissionRequired, vm.state.value.locationState)
        }

    @Test
    fun `cached weather fallback is exposed with note and insight`() =
        runTest(mainDispatcherRule.dispatcher) {
            val cached = WeatherInsight(
                temperatureC = 9.0,
                cloudCoverPercent = 90,
                isDay = true,
                windSpeedKmh = 4.0,
                fetchedAtMillis = 50L,
                summary = "Щільна хмарність",
            )
            val weather = FakeWeatherRepo(
                WeatherSyncResult.CachedFallback(insight = cached, message = "offline cache"),
            )
            val vm = newVm(weather = weather)
            collectState(vm)
            advanceUntilIdle()

            assertTrue(vm.state.value.isWeatherCachedFallback)
            assertEquals(cached, vm.state.value.weather)
            assertEquals("offline cache", vm.state.value.weatherStatusNote)
        }

    @Test
    fun `available zones are sorted and max power has a floor of one hundred watts`() =
        runTest(mainDispatcherRule.dispatcher) {
            val devices = listOf(
                LightDevice(1L, "A", "Парк", 60, true),
                LightDevice(2L, "B", "Вулиця", 80, false),
                LightDevice(3L, "C", "Парк", 50, true),
            )
            val lowPowerVm = newVm(repo = FakeLightingRepo(devices))
            collectState(lowPowerVm)
            advanceUntilIdle()

            assertEquals(listOf("Вулиця", "Парк"), lowPowerVm.state.value.availableZones)
            assertEquals(100, lowPowerVm.state.value.maxDevicePowerW)

            val highPowerVm = newVm(
                repo = FakeLightingRepo(listOf(LightDevice(4L, "D", "Фасад", 250, true))),
            )
            collectState(highPowerVm)
            advanceUntilIdle()

            assertEquals(250, highPowerVm.state.value.maxDevicePowerW)
        }

    @Test
    fun `onAppResume syncs only when catalog is empty`() =
        runTest(mainDispatcherRule.dispatcher) {
            val populatedRepo = FakeLightingRepo(seed)
            val populatedVm = newVm(repo = populatedRepo)
            collectState(populatedVm)
            advanceUntilIdle()

            populatedVm.onAppResume()
            advanceUntilIdle()
            assertEquals(0, populatedRepo.syncCalls)

            val emptyRepo = FakeLightingRepo(emptyList())
            val emptyVm = newVm(repo = emptyRepo)
            collectState(emptyVm)
            advanceUntilIdle()

            emptyVm.onAppResume()
            advanceUntilIdle()
            assertEquals(1, emptyRepo.syncCalls)
        }

    private fun TestScope.newVm(
        repo: FakeLightingRepo = FakeLightingRepo(seed),
        weather: WeatherRepository = FakeWeatherRepo(),
        auth: FakeAuthRepo = FakeAuthRepo(),
        location: LocationDataSource = FakeLocationDs(),
        autoSync: Boolean = false,
    ): DeviceListViewModel {
        val powerSimulator = PowerSimulator(
            baseTotalsFlow = MutableStateFlow(LightingTotals.EMPTY),
            scope = backgroundScope,
            intervalMs = 3_000L,
            jitterFactor = { 1.0 },
        )
        return DeviceListViewModel(
            lightingRepository = repo,
            weatherRepository = weather,
            authRepository = auth,
            locationDataSource = location,
            powerSimulator = powerSimulator,
            weatherIntervalMs = 60_000L,
            searchDebounceMs = 0L,
            autoSyncOnStart = autoSync,
        )
    }

    private fun TestScope.collectState(vm: DeviceListViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.state.collect { }
        }
    }

    private class FakeLightingRepo(initial: List<LightDevice>) : LightingRepository {
        val devices = MutableStateFlow(initial)
        var cleared = false
        var syncCalls = 0
        var syncHandler: suspend () -> Result<Unit> = { Result.success(Unit) }
        val powerCalls = mutableListOf<Pair<Long, Boolean>>()
        var powerHandler: suspend (Long, Boolean) -> Result<Unit> = { _, _ -> Result.success(Unit) }
        var addHandler: suspend (String, String, Int, Double, Double) -> Result<LightDevice> =
            { name, zone, powerW, latitude, longitude ->
                val device = LightDevice(99L, name, zone, powerW, true, latitude, longitude, 999L)
                devices.value = devices.value + device
                Result.success(device)
            }
        var deleteHandler: suspend (Long) -> Result<Unit> = { id ->
            devices.value = devices.value.filterNot { it.id == id }
            Result.success(Unit)
        }
        var faultHandler: suspend () -> Result<String> = { Result.success("none") }
        var setFaultHandler: suspend (String) -> Result<Unit> = { Result.success(Unit) }
        var lastSynced: Long? = 5_000L

        override fun observeDevices(): Flow<List<LightDevice>> = devices

        override suspend fun syncDevices(): Result<Unit> {
            syncCalls += 1
            return syncHandler()
        }

        override suspend fun setPower(id: Long, poweredOn: Boolean): Result<Unit> {
            powerCalls += id to poweredOn
            return powerHandler(id, poweredOn)
        }

        override suspend fun addDevice(
            name: String,
            zone: String,
            powerW: Int,
            latitude: Double,
            longitude: Double,
        ): Result<LightDevice> = addHandler(name, zone, powerW, latitude, longitude)

        override suspend fun deleteDevice(id: Long): Result<Unit> = deleteHandler(id)

        override suspend fun lastSyncedAtMillis(): Long? = lastSynced

        override suspend fun clearLocalCache() {
            cleared = true
            devices.value = emptyList()
        }

        override suspend fun faultMode(): Result<String> = faultHandler()

        override suspend fun setFaultMode(mode: String): Result<Unit> = setFaultHandler(mode)
    }

    private class FakeWeatherRepo(
        private val result: WeatherSyncResult = WeatherSyncResult.Fresh(
            WeatherInsight(16.0, 20, true, 5.0, 100L, "Ясно"),
        ),
    ) : WeatherRepository {
        override suspend fun insight(): Result<WeatherInsight> {
            val weather = when (result) {
                is WeatherSyncResult.Fresh -> result.insight
                is WeatherSyncResult.CachedFallback -> result.insight
                    ?: WeatherInsight(0.0, 0, true, 0.0, 0L, "—")
            }
            return Result.success(weather)
        }

        override fun observeWeatherPeriodic(intervalMs: Long): Flow<WeatherSyncResult> = flowOf(result)
    }

    private class FakeAuthRepo : AuthRepository {
        private val session = MutableStateFlow<TokenPayload?>(null)
        var logoutCalls = 0
        override val currentSession: StateFlow<TokenPayload?> = session

        override suspend fun restoreSession() = Unit

        override suspend fun login(email: String, password: String): Result<TokenPayload> {
            val payload = TokenPayload(email, Role.USER, 1L, 999_999L)
            session.value = payload
            return Result.success(payload)
        }

        override suspend fun logout() {
            logoutCalls += 1
            session.value = null
        }

        override fun tokenHeader(): String? = null
    }

    private class FakeLocationDs(
        var granted: Boolean = false,
        var streamState: LocationState = LocationState.Loading,
        var fetchResult: LocationState = LocationState.PermissionRequired,
    ) : LocationDataSource {
        var fetchCalls = 0

        override fun hasLocationPermission(): Boolean = granted

        override fun observeLocation(hasPermission: Boolean, intervalMs: Long): Flow<LocationState> =
            MutableStateFlow(if (hasPermission) streamState else LocationState.PermissionRequired)

        override suspend fun fetchCurrentLocation(): LocationState {
            fetchCalls += 1
            return fetchResult
        }
    }
}
