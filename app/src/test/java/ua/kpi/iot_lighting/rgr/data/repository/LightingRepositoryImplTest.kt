package ua.kpi.iot_lighting.rgr.data.repository

import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ua.kpi.iot_lighting.rgr.data.error.ErrorLogger
import ua.kpi.iot_lighting.rgr.data.error.NetworkChecker
import ua.kpi.iot_lighting.rgr.data.local.CacheMetadata
import ua.kpi.iot_lighting.rgr.data.local.LightDeviceEntity
import ua.kpi.iot_lighting.rgr.data.remote.dto.LightDto
import ua.kpi.iot_lighting.rgr.data.source.LightingLocalDataSource
import ua.kpi.iot_lighting.rgr.data.source.LightingRemoteDataSource
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.UiError
import ua.kpi.iot_lighting.rgr.domain.model.WeatherInsight

class LightingRepositoryImplTest {

    private class FakeLocal : LightingLocalDataSource {
        val items = MutableStateFlow<List<LightDeviceEntity>>(emptyList())
        override fun observeDevices(): Flow<List<LightDeviceEntity>> = items
        override suspend fun getDevices() = items.value
        override suspend fun replaceAll(devices: List<LightDeviceEntity>) { items.value = devices }
        override suspend fun upsert(device: LightDeviceEntity) {
            items.value = items.value.filterNot { it.id == device.id } + device
        }
        override suspend fun setPower(id: Long, poweredOn: Boolean, lastUpdatedAt: Long) {
            items.value = items.value.map {
                if (it.id == id) it.copy(isPoweredOn = poweredOn, lastUpdatedAt = lastUpdatedAt) else it
            }
        }
        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun clearAll() { items.value = emptyList() }
    }

    private class MemoryCache : CacheMetadata {
        var syncTs: Long? = null
        var weather: WeatherInsight? = null
        override fun lastSyncedAtMillis() = syncTs
        override fun markSyncedNow(timestampMillis: Long) { syncTs = timestampMillis }
        override fun clearSyncTimestamp() { syncTs = null }
        override fun readWeatherCache() = weather
        override fun saveWeatherCache(insight: WeatherInsight) { weather = insight }
        override fun clearAll() { syncTs = null; weather = null }
    }

    @Test
    fun `syncDevices writes remote data to local store and records timestamp`() = runTest {
        val local = FakeLocal()
        val cache = MemoryCache()
        val remote = object : LightingRemoteDataSource {
            override suspend fun getLights() = listOf(
                LightDto(1L, "Lamp 1", "Вулиця", 120, true, 47.91, 33.39, 500L),
            )
            override suspend fun createLight(name: String, zone: String, powerW: Int, latitude: Double, longitude: Double) =
                LightDto(2L, name, zone, powerW, true, latitude, longitude, 600L)
            override suspend fun setPower(id: Long, poweredOn: Boolean) =
                LightDto(id, "Lamp 1", "Вулиця", 120, poweredOn, 47.91, 33.39, 700L)
            override suspend fun deleteLight(id: Long) = Unit
            override suspend fun getFaultMode() = "none"
            override suspend fun setFaultMode(mode: String) = Unit
        }
        val repo = LightingRepositoryImpl(
            local = local,
            remote = remote,
            cacheMetadata = cache,
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger { override fun logError(tag: String, error: Throwable, context: String?) = Unit },
            clockMillis = { 10_000L },
        )

        assertTrue(repo.syncDevices().isSuccess)
        val devices = repo.observeDevices().first()
        assertEquals(1, devices.size)
        assertEquals(10_000L, repo.lastSyncedAtMillis())

        assertTrue(repo.setPower(1L, false).isSuccess)
        val updated = repo.observeDevices().first().single()
        assertFalse(updated.isPoweredOn)
        assertEquals(700L, updated.lastUpdatedAt)
    }

    @Test
    fun `addDevice validates invalid arguments before calling network`() = runTest {
        val repo = LightingRepositoryImpl(
            local = FakeLocal(),
            remote = object : LightingRemoteDataSource {
                override suspend fun getLights() = emptyList<LightDto>()
                override suspend fun createLight(name: String, zone: String, powerW: Int, latitude: Double, longitude: Double) =
                    error("should not be called")
                override suspend fun setPower(id: Long, poweredOn: Boolean) = error("unused")
                override suspend fun deleteLight(id: Long) = Unit
                override suspend fun getFaultMode() = "none"
                override suspend fun setFaultMode(mode: String) = Unit
            },
            cacheMetadata = MemoryCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger { override fun logError(tag: String, error: Throwable, context: String?) = Unit },
        )

        val result = repo.addDevice("", "Вулиця", 0, 47.91, 33.39)
        assertTrue(result.isFailure)
        val uiErr = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(uiErr is UiError.Validation)
    }

    @Test
    fun `offline sync leaves local cache intact and returns Network error`() = runTest {
        val local = FakeLocal().apply {
            items.value = listOf(LightDeviceEntity(1L, "Cached", "Парк", 50, true))
        }
        val repo = LightingRepositoryImpl(
            local = local,
            remote = object : LightingRemoteDataSource {
                override suspend fun getLights() = error("should not be called")
                override suspend fun createLight(name: String, zone: String, powerW: Int, latitude: Double, longitude: Double) = error("unused")
                override suspend fun setPower(id: Long, poweredOn: Boolean) = error("unused")
                override suspend fun deleteLight(id: Long) = Unit
                override suspend fun getFaultMode() = "none"
                override suspend fun setFaultMode(mode: String) = Unit
            },
            cacheMetadata = MemoryCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = false },
            errorLogger = object : ErrorLogger { override fun logError(tag: String, error: Throwable, context: String?) = Unit },
        )

        val res = repo.syncDevices()
        assertTrue(res.isFailure)
        assertEquals(1, repo.observeDevices().first().size)
    }

    private class FakeRemote : LightingRemoteDataSource {
        var lights: List<LightDto> = emptyList()
        var getLightsHandler: suspend () -> List<LightDto> = { lights }
        var createHandler: suspend (String, String, Int, Double, Double) -> LightDto =
            { name, zone, powerW, latitude, longitude ->
                LightDto(50L, name, zone, powerW, true, latitude, longitude, 900L)
            }
        var setPowerHandler: suspend (Long, Boolean) -> LightDto =
            { id, poweredOn -> LightDto(id, "Lamp", "Вулиця", 100, poweredOn, 47.9, 33.4, 800L) }
        var deleteHandler: suspend (Long) -> Unit = {}
        var faultModeHandler: suspend () -> String = { "none" }
        var setFaultModeHandler: suspend (String) -> Unit = {}

        override suspend fun getLights(): List<LightDto> = getLightsHandler()

        override suspend fun createLight(
            name: String,
            zone: String,
            powerW: Int,
            latitude: Double,
            longitude: Double,
        ): LightDto = createHandler(name, zone, powerW, latitude, longitude)

        override suspend fun setPower(id: Long, poweredOn: Boolean): LightDto =
            setPowerHandler(id, poweredOn)

        override suspend fun deleteLight(id: Long) = deleteHandler(id)

        override suspend fun getFaultMode(): String = faultModeHandler()

        override suspend fun setFaultMode(mode: String) = setFaultModeHandler(mode)
    }

    private fun buildRepo(
        local: FakeLocal = FakeLocal(),
        remote: FakeRemote = FakeRemote(),
        cache: MemoryCache = MemoryCache(),
        online: Boolean = true,
        clock: () -> Long = { 10_000L },
    ): LightingRepositoryImpl = LightingRepositoryImpl(
        local = local,
        remote = remote,
        cacheMetadata = cache,
        networkChecker = object : NetworkChecker { override fun isOnline() = online },
        errorLogger = object : ErrorLogger {
            override fun logError(tag: String, error: Throwable, context: String?) = Unit
        },
        clockMillis = clock,
    )

    @Test
    fun `sync retries transient failures before succeeding`() = runTest {
        var calls = 0
        val remote = FakeRemote().apply {
            getLightsHandler = {
                calls += 1
                if (calls < 3) throw IOException("temporary outage")
                listOf(LightDto(1L, "Lamp", "Вулиця", 120, true, 47.9, 33.4, 1L))
            }
        }
        val repo = buildRepo(remote = remote)

        assertTrue(repo.syncDevices().isSuccess)

        assertEquals(3, calls)
        assertEquals(1, repo.observeDevices().first().size)
    }

    @Test
    fun `sync does not retry permanent http errors`() = runTest {
        var calls = 0
        val remote = FakeRemote().apply {
            getLightsHandler = {
                calls += 1
                throw HttpException(Response.error<Any>(404, "".toResponseBody()))
            }
        }

        val result = buildRepo(remote = remote).syncDevices()

        assertTrue(result.isFailure)
        val error = (result.exceptionOrNull() as DomainErrorException).uiError as UiError.Server
        assertEquals(404, error.code)
        assertFalse(error.isRetryable)
        assertEquals(1, calls)
    }

    @Test
    fun `sync replaces stale local rows with remote snapshot`() = runTest {
        val local = FakeLocal().apply {
            items.value = listOf(
                LightDeviceEntity(1L, "Old 1", "Вулиця", 100, true),
                LightDeviceEntity(2L, "Old 2", "Парк", 50, false),
            )
        }
        val remote = FakeRemote().apply {
            lights = listOf(LightDto(9L, "Fresh", "Фасад", 130, true, 47.91, 33.39, 700L))
        }
        val repo = buildRepo(local = local, remote = remote)

        assertTrue(repo.syncDevices().isSuccess)

        assertEquals(listOf(9L), repo.observeDevices().first().map { it.id })
        assertEquals(10_000L, repo.lastSyncedAtMillis())
    }

    @Test
    fun `setPower offline fails without calling remote`() = runTest {
        var calls = 0
        val remote = FakeRemote().apply {
            setPowerHandler = { _, _ ->
                calls += 1
                error("remote must not be called")
            }
        }

        val result = buildRepo(remote = remote, online = false).setPower(1L, false)

        val error = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(error is UiError.Network)
        assertFalse(error.isRetryable)
        assertEquals(0, calls)
    }

    @Test
    fun `setPower maps unauthorized http error`() = runTest {
        val remote = FakeRemote().apply {
            setPowerHandler = { _, _ ->
                throw HttpException(Response.error<Any>(401, "".toResponseBody()))
            }
        }

        val result = buildRepo(remote = remote).setPower(5L, true)

        assertTrue((result.exceptionOrNull() as DomainErrorException).uiError is UiError.Unauthorized)
    }

    @Test
    fun `addDevice trims input persists created device and records timestamp`() = runTest {
        val captured = mutableListOf<Any>()
        val remote = FakeRemote().apply {
            createHandler = { name, zone, powerW, latitude, longitude ->
                captured += name
                captured += zone
                captured += powerW
                captured += latitude
                captured += longitude
                LightDto(77L, name, zone, powerW, true, latitude, longitude, 950L)
            }
        }
        val local = FakeLocal()
        val repo = buildRepo(local = local, remote = remote)

        val result = repo.addDevice("  Опора  ", "  Парк  ", 90, 47.91, 33.39)

        assertTrue(result.isSuccess)
        assertEquals("Опора", captured[0])
        assertEquals("Парк", captured[1])
        assertEquals(90, captured[2])
        assertEquals(77L, result.getOrNull()?.id)
        assertEquals("Опора", result.getOrNull()?.name)
        assertEquals(77L, local.items.value.single().id)
        assertEquals(10_000L, repo.lastSyncedAtMillis())
    }

    @Test
    fun `addDevice rejects blank fields and non-positive power before network`() = runTest {
        var calls = 0
        val remote = FakeRemote().apply {
            createHandler = { _, _, _, _, _ ->
                calls += 1
                error("remote must not be called")
            }
        }
        val repo = buildRepo(remote = remote)

        listOf(
            Triple("", "Парк", 10),
            Triple("Опора", "", 10),
            Triple("Опора", "Парк", 0),
            Triple("Опора", "Парк", -5),
        ).forEach { (name, zone, powerW) ->
            val result = repo.addDevice(name, zone, powerW, 47.9, 33.4)
            assertTrue(result.isFailure)
            assertTrue((result.exceptionOrNull() as DomainErrorException).uiError is UiError.Validation)
        }
        assertEquals(0, calls)
    }

    @Test
    fun `addDevice offline fails after validation`() = runTest {
        val result = buildRepo(online = false).addDevice("Опора", "Парк", 90, 47.9, 33.4)

        val error = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(error is UiError.Network)
        assertFalse(error.isRetryable)
    }

    @Test
    fun `deleteDevice removes local row and records timestamp`() = runTest {
        val local = FakeLocal().apply {
            items.value = listOf(
                LightDeviceEntity(1L, "A", "Вулиця", 100, true),
                LightDeviceEntity(2L, "B", "Парк", 50, false),
            )
        }
        var deletedId: Long? = null
        val remote = FakeRemote().apply {
            deleteHandler = { id -> deletedId = id }
        }
        val repo = buildRepo(local = local, remote = remote)

        assertTrue(repo.deleteDevice(1L).isSuccess)

        assertEquals(1L, deletedId)
        assertEquals(listOf(2L), local.items.value.map { it.id })
        assertEquals(10_000L, repo.lastSyncedAtMillis())
    }

    @Test
    fun `deleteDevice failure keeps local row`() = runTest {
        val local = FakeLocal().apply {
            items.value = listOf(LightDeviceEntity(1L, "A", "Вулиця", 100, true))
        }
        val remote = FakeRemote().apply {
            deleteHandler = { throw IOException("boom") }
        }

        val result = buildRepo(local = local, remote = remote).deleteDevice(1L)

        assertTrue(result.isFailure)
        assertEquals(1, local.items.value.size)
    }

    @Test
    fun `clearLocalCache wipes devices sync timestamp and weather snapshot`() = runTest {
        val local = FakeLocal().apply {
            items.value = listOf(LightDeviceEntity(1L, "A", "Вулиця", 100, true))
        }
        val cache = MemoryCache().apply {
            syncTs = 500L
            weather = WeatherInsight(10.0, 20, true, 3.0, 100L, "Ясно")
        }

        buildRepo(local = local, cache = cache).clearLocalCache()

        assertTrue(local.items.value.isEmpty())
        assertNull(cache.syncTs)
        assertNull(cache.weather)
    }

    @Test
    fun `fault mode is read and written while online`() = runTest {
        var requested: String? = null
        val remote = FakeRemote().apply {
            faultModeHandler = { "500" }
            setFaultModeHandler = { mode -> requested = mode }
        }
        val repo = buildRepo(remote = remote)

        assertEquals("500", repo.faultMode().getOrNull())

        assertTrue(repo.setFaultMode("slow").isSuccess)
        assertEquals("slow", requested)
    }

    @Test
    fun `fault mode calls fail offline with non-retryable network error`() = runTest {
        val repo = buildRepo(online = false)

        assertTrue(repo.faultMode().isFailure)
        assertTrue(repo.setFaultMode("500").isFailure)

        val error = (repo.faultMode().exceptionOrNull() as DomainErrorException).uiError
        assertTrue(error is UiError.Network)
        assertFalse(error.isRetryable)
    }

    @Test
    fun `setFaultMode maps server failure`() = runTest {
        val remote = FakeRemote().apply {
            setFaultModeHandler = {
                throw HttpException(Response.error<Any>(500, "".toResponseBody()))
            }
        }

        val result = buildRepo(remote = remote).setFaultMode("500")

        val error = (result.exceptionOrNull() as DomainErrorException).uiError as UiError.Server
        assertEquals(500, error.code)
        assertTrue(error.isRetryable)
    }

    @Test
    fun `faultMode maps server failure`() = runTest {
        val remote = FakeRemote().apply {
            faultModeHandler = {
                throw HttpException(Response.error<Any>(503, "".toResponseBody()))
            }
        }

        val result = buildRepo(remote = remote).faultMode()

        val error = (result.exceptionOrNull() as DomainErrorException).uiError as UiError.Server
        assertEquals(503, error.code)
        assertTrue(error.isRetryable)
    }

    @Test
    fun `addDevice server failure keeps cache empty and reports error`() = runTest {
        val local = FakeLocal()
        val cache = MemoryCache()
        val remote = FakeRemote().apply {
            createHandler = { _, _, _, _, _ ->
                throw HttpException(Response.error<Any>(500, "".toResponseBody()))
            }
        }

        val result = buildRepo(local = local, remote = remote, cache = cache)
            .addDevice("Опора", "Парк", 90, 47.9, 33.4)

        assertTrue(result.isFailure)
        assertTrue((result.exceptionOrNull() as DomainErrorException).uiError is UiError.Server)
        assertTrue(local.items.value.isEmpty())
        assertNull(cache.syncTs)
    }
}
