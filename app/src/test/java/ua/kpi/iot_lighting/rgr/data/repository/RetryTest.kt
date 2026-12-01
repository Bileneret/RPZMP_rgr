package ua.kpi.iot_lighting.rgr.data.repository

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryTest {
    @Test
    fun `retries transient errors and succeeds on third attempt`() = runTest {
        var calls = 0
        val delays = mutableListOf<Long>()
        val result = retryWithBackoff(
            maxAttempts = 3,
            initialDelayMs = 100L,
            backoffFactor = 2.0,
            delayFn = { delays.add(it) },
        ) {
            calls += 1
            if (calls < 3) throw IOException("transient $calls")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(3, calls)
        assertEquals(listOf(100L, 200L), delays)
    }

    @Test
    fun `does not retry non-transient error`() = runTest {
        var calls = 0
        val thrown = runCatching {
            retryWithBackoff(
                maxAttempts = 3,
                delayFn = {},
            ) {
                calls += 1
                throw IllegalArgumentException("bad")
            }
        }.exceptionOrNull()
        assertTrue(thrown is IllegalArgumentException)
        assertEquals(1, calls)
    }

    @Test
    fun `propagates CancellationException immediately`() = runTest {
        var calls = 0
        val thrown = runCatching {
            retryWithBackoff(maxAttempts = 3, delayFn = {}) {
                calls += 1
                throw CancellationException("cancelled")
            }
        }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertEquals(1, calls)
    }

    @Test
    fun `rethrows last error after exhausting all attempts`() = runTest {
        var calls = 0
        val delays = mutableListOf<Long>()
        val thrown = runCatching {
            retryWithBackoff(
                maxAttempts = 3,
                initialDelayMs = 10L,
                backoffFactor = 2.0,
                delayFn = { delays += it },
            ) {
                calls += 1
                throw IOException("fail $calls")
            }
        }.exceptionOrNull()

        assertTrue(thrown is IOException)
        assertEquals("fail 3", thrown?.message)
        assertEquals(3, calls)
        assertEquals(listOf(10L, 20L), delays)
    }

    @Test
    fun `custom shouldRetry false stops after first attempt`() = runTest {
        var calls = 0
        val thrown = runCatching {
            retryWithBackoff(
                maxAttempts = 3,
                shouldRetry = { false },
                delayFn = {},
            ) {
                calls += 1
                throw IOException("transient but forbidden")
            }
        }.exceptionOrNull()

        assertTrue(thrown is IOException)
        assertEquals(1, calls)
    }

    @Test
    fun `custom shouldRetry true retries otherwise non-transient errors`() = runTest {
        var calls = 0
        val result = retryWithBackoff(
            maxAttempts = 2,
            shouldRetry = { true },
            delayFn = {},
        ) {
            calls += 1
            if (calls == 1) throw IllegalArgumentException("bad") else "ok"
        }

        assertEquals("ok", result)
        assertEquals(2, calls)
    }

    @Test
    fun `onRetry receives attempt number and zero delay is allowed`() = runTest {
        var calls = 0
        val retries = mutableListOf<Int>()
        val delays = mutableListOf<Long>()
        val thrown = runCatching {
            retryWithBackoff(
                maxAttempts = 2,
                initialDelayMs = 0L,
                delayFn = { delays += it },
                onRetry = { attempt, _ -> retries += attempt },
            ) {
                calls += 1
                throw IOException("nope")
            }
        }.exceptionOrNull()

        assertTrue(thrown is IOException)
        assertEquals(listOf(1), retries)
        assertEquals(listOf(0L), delays)
        assertEquals(2, calls)
    }

    @Test
    fun `backoff smaller than one never grows and still terminates`() = runTest {
        val delays = mutableListOf<Long>()
        var calls = 0
        runCatching {
            retryWithBackoff(
                maxAttempts = 3,
                initialDelayMs = 100L,
                backoffFactor = 0.5,
                delayFn = { delays += it },
            ) {
                calls += 1
                throw IOException("retry")
            }
        }

        assertEquals(listOf(100L, 50L), delays)
        assertEquals(3, calls)
    }

    @Test
    fun `max attempts below one is rejected`() = runTest {
        val thrown = runCatching {
            retryWithBackoff<Unit>(maxAttempts = 0, delayFn = {}) {
                error("block must not run")
            }
        }.exceptionOrNull()

        assertTrue(thrown is IllegalArgumentException)
    }
}
