package ua.kpi.iot_lighting.rgr.data.repository

import java.io.IOException
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.data.error.ErrorLogger
import ua.kpi.iot_lighting.rgr.data.error.NetworkChecker
import ua.kpi.iot_lighting.rgr.data.local.CacheMetadata
import ua.kpi.iot_lighting.rgr.data.remote.dto.CurrentWeatherDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.WeatherResponseDto
import ua.kpi.iot_lighting.rgr.data.source.WeatherRemoteDataSource
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.UiError
import ua.kpi.iot_lighting.rgr.domain.model.WeatherInsight
import ua.kpi.iot_lighting.rgr.domain.model.WeatherSyncResult

class WeatherRepositoryImplTest {

    private class MemoryWeatherCache : CacheMetadata {
        var cachedWeather: WeatherInsight? = null
        override fun lastSyncedAtMillis(): Long? = null
        override fun markSyncedNow(timestampMillis: Long) = Unit
        override fun clearSyncTimestamp() = Unit
        override fun readWeatherCache() = cachedWeather
        override fun saveWeatherCache(insight: WeatherInsight) { cachedWeather = insight }
        override fun clearAll() { cachedWeather = null }
    }

    @Test
    fun `observeWeatherPeriodic emits fresh then retries transient failure and falls back to cache without terminating`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cache = MemoryWeatherCache()
        var callCount = 0

        val remote = object : WeatherRemoteDataSource {
            override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                callCount += 1
                // Tick 1: call 1 -> Fresh (cached)
                // Tick 2: calls 2, 3, 4 fail transiently -> 1 initial + 2 retries = 3 attempts -> CachedFallback
                // Tick 3: call 5 -> Fresh again (loop survived!)
                return when (callCount) {
                    1 -> WeatherResponseDto(CurrentWeatherDto(temperatureC = 14.0, cloudCoverPercent = 20, isDay = 1, windSpeedKmh = 5.0))
                    2, 3, 4 -> throw IOException("temporary weather outage #$callCount")
                    else -> WeatherResponseDto(CurrentWeatherDto(temperatureC = 15.0, cloudCoverPercent = 10, isDay = 1, windSpeedKmh = 4.0))
                }
            }
        }

        val repo = WeatherRepositoryImpl(
            remote = remote,
            cacheMetadata = cache,
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger { override fun logError(tag: String, error: Throwable, context: String?) = Unit },
            ioDispatcher = dispatcher,
            clockMillis = { 123_000L },
        )

        val emissions = repo.observeWeatherPeriodic(intervalMs = 5_000L)
            .take(3)
            .toList()

        assertEquals(3, emissions.size)
        assertTrue(emissions[0] is WeatherSyncResult.Fresh)
        val fallback = emissions[1] as WeatherSyncResult.CachedFallback
        assertEquals(14.0, fallback.insight?.temperatureC ?: 0.0, 0.01)
        assertTrue(emissions[2] is WeatherSyncResult.Fresh)
        assertEquals(15.0, (emissions[2] as WeatherSyncResult.Fresh).insight.temperatureC, 0.01)
        assertEquals(5, callCount)
    }

    @Test
    fun `insight fetches caches and returns fresh weather`() = runTest {
        val cache = MemoryWeatherCache()
        var calls = 0
        val remote = object : WeatherRemoteDataSource {
            override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                calls += 1
                return WeatherResponseDto(
                    CurrentWeatherDto(
                        temperatureC = 18.5,
                        cloudCoverPercent = 25,
                        isDay = 1,
                        windSpeedKmh = 6.0,
                    ),
                )
            }
        }
        val repo = WeatherRepositoryImpl(
            remote = remote,
            cacheMetadata = cache,
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clockMillis = { 321_000L },
        )

        val result = repo.insight()

        assertTrue(result.isSuccess)
        assertEquals(18.5, result.getOrNull()?.temperatureC ?: 0.0, 0.001)
        assertEquals(321_000L, cache.cachedWeather?.fetchedAtMillis)
        assertEquals(1, calls)
    }

    @Test
    fun `insight retries transient failures before succeeding`() = runTest {
        var calls = 0
        val remote = object : WeatherRemoteDataSource {
            override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                calls += 1
                if (calls < 3) throw IOException("temporary outage $calls")
                return WeatherResponseDto(CurrentWeatherDto(temperatureC = 9.0, isDay = 1))
            }
        }
        val repo = WeatherRepositoryImpl(
            remote = remote,
            cacheMetadata = MemoryWeatherCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val result = repo.insight()

        assertTrue(result.isSuccess)
        assertEquals(3, calls)
    }

    @Test
    fun `insight offline fails with non-retryable network error and no remote call`() = runTest {
        var calls = 0
        val remote = object : WeatherRemoteDataSource {
            override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                calls += 1
                return WeatherResponseDto(CurrentWeatherDto())
            }
        }
        val repo = WeatherRepositoryImpl(
            remote = remote,
            cacheMetadata = MemoryWeatherCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = false },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val result = repo.insight()

        assertTrue(result.isFailure)
        val error = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(error is UiError.Network)
        assertFalse(error.isRetryable)
        assertEquals(0, calls)
    }

    @Test
    fun `insight does not retry non-transient failure`() = runTest {
        var calls = 0
        val remote = object : WeatherRemoteDataSource {
            override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                calls += 1
                throw IllegalArgumentException("bad payload")
            }
        }
        val repo = WeatherRepositoryImpl(
            remote = remote,
            cacheMetadata = MemoryWeatherCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val result = repo.insight()

        assertTrue(result.isFailure)
        assertTrue((result.exceptionOrNull() as DomainErrorException).uiError is UiError.Unknown)
        assertEquals(1, calls)
    }

    @Test
    fun `periodic offline emission uses cached snapshot`() = runTest {
        val cached = WeatherInsight(
            temperatureC = 7.0,
            cloudCoverPercent = 70,
            isDay = true,
            windSpeedKmh = 4.0,
            fetchedAtMillis = 1_000L,
            summary = "Мінлива хмарність",
        )
        val cache = MemoryWeatherCache().apply { cachedWeather = cached }
        val repo = WeatherRepositoryImpl(
            remote = object : WeatherRemoteDataSource {
                override suspend fun fetchCurrentWeather(): WeatherResponseDto =
                    error("remote must not be called offline")
            },
            cacheMetadata = cache,
            networkChecker = object : NetworkChecker { override fun isOnline() = false },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val emission = repo.observeWeatherPeriodic(intervalMs = 1_000L)
            .take(1)
            .toList()
            .single()

        val fallback = emission as WeatherSyncResult.CachedFallback
        assertEquals(cached, fallback.insight)
        assertTrue(fallback.message.contains("офлайн"))
    }

    @Test
    fun `periodic failure without cache emits empty fallback after retries`() = runTest {
        var calls = 0
        val repo = WeatherRepositoryImpl(
            remote = object : WeatherRemoteDataSource {
                override suspend fun fetchCurrentWeather(): WeatherResponseDto {
                    calls += 1
                    throw IOException("network down #$calls")
                }
            },
            cacheMetadata = MemoryWeatherCache(),
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val emission = repo.observeWeatherPeriodic(intervalMs = 1_000L)
            .take(1)
            .toList()
            .single()

        val fallback = emission as WeatherSyncResult.CachedFallback
        assertNull(fallback.insight)
        assertTrue(fallback.message.contains("Немає зʼєднання"))
        assertEquals(3, calls)
    }

    @Test
    fun `periodic fresh emission updates weather cache`() = runTest {
        val cache = MemoryWeatherCache()
        val repo = WeatherRepositoryImpl(
            remote = object : WeatherRemoteDataSource {
                override suspend fun fetchCurrentWeather(): WeatherResponseDto =
                    WeatherResponseDto(
                        CurrentWeatherDto(
                            temperatureC = 11.0,
                            cloudCoverPercent = 10,
                            isDay = 1,
                            windSpeedKmh = 2.0,
                        ),
                    )
            },
            cacheMetadata = cache,
            networkChecker = object : NetworkChecker { override fun isOnline() = true },
            errorLogger = object : ErrorLogger {
                override fun logError(tag: String, error: Throwable, context: String?) = Unit
            },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clockMillis = { 5_000L },
        )

        val emission = repo.observeWeatherPeriodic(intervalMs = 1_000L)
            .take(1)
            .toList()
            .single()

        assertTrue(emission is WeatherSyncResult.Fresh)
        assertEquals(11.0, cache.cachedWeather?.temperatureC ?: 0.0, 0.001)
        assertEquals(5_000L, cache.cachedWeather?.fetchedAtMillis)
    }
}
