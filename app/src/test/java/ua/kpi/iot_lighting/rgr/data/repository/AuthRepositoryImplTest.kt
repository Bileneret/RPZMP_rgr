package ua.kpi.iot_lighting.rgr.data.repository

import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ua.kpi.iot_lighting.rgr.data.auth.MockTokenFactory
import ua.kpi.iot_lighting.rgr.data.auth.TokenStorage
import ua.kpi.iot_lighting.rgr.data.error.ErrorLogger
import ua.kpi.iot_lighting.rgr.data.error.NetworkChecker
import ua.kpi.iot_lighting.rgr.data.remote.LightingApiService
import ua.kpi.iot_lighting.rgr.data.remote.dto.CreateLightRequestDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.FaultModeDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LightDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LoginRequestDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LoginResponseDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.PowerUpdateRequestDto
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.Role
import ua.kpi.iot_lighting.rgr.domain.model.UiError

class AuthRepositoryImplTest {

    private class MemoryTokenStorage(var stored: String? = null) : TokenStorage {
        override fun read(): String? = stored
        override fun write(token: String?) { stored = token }
        override fun clear() { stored = null }
    }

    private fun buildRepo(
        online: Boolean = true,
        storage: MemoryTokenStorage = MemoryTokenStorage(),
        clockEpoch: () -> Long = { 1_000_000L },
        onLogin: suspend (LoginRequestDto) -> LoginResponseDto = { req ->
            val role = if (req.email.startsWith("admin")) "admin" else "user"
            val token = MockTokenFactory.createToken(req.email, Role.fromWire(role), nowEpochSec = 1_000_000L)
            LoginResponseDto(token = token, email = req.email, role = role)
        },
    ): AuthRepositoryImpl {
        val fakeApi = object : LightingApiService {
            override suspend fun login(request: LoginRequestDto) = onLogin(request)
            override suspend fun getLights(): List<LightDto> = emptyList()
            override suspend fun createLight(request: CreateLightRequestDto) = error("unused")
            override suspend fun setPower(id: Long, request: PowerUpdateRequestDto) = error("unused")
            override suspend fun deleteLight(id: Long) = Unit
            override suspend fun getFaultMode() = FaultModeDto("none")
            override suspend fun setFaultMode(request: FaultModeDto) = request
        }
        return AuthRepositoryImpl(
            api = fakeApi,
            tokenStorage = storage,
            networkChecker = object : NetworkChecker { override fun isOnline() = online },
            errorLogger = object : ErrorLogger { override fun logError(tag: String, error: Throwable, context: String?) = Unit },
            clockEpochSec = clockEpoch,
        )
    }

    @Test
    fun `login stores token and populates currentSession on success`() = runTest {
        val storage = MemoryTokenStorage()
        val repo = buildRepo(storage = storage)

        val result = repo.login("admin@kpi.ua", "admin123")
        assertTrue(result.isSuccess)
        assertEquals(Role.ADMIN, repo.currentSession.value?.role)
        assertTrue(repo.tokenHeader()?.startsWith("Bearer ") == true)
        assertEquals(storage.stored, repo.tokenHeader()?.removePrefix("Bearer "))
    }

    @Test
    fun `login offline returns Network error without throwing`() = runTest {
        val repo = buildRepo(online = false)
        val result = repo.login("operator@kpi.ua", "1234")
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(err is UiError.Network)
    }

    @Test
    fun `login 401 returns Unauthorized error`() = runTest {
        val repo = buildRepo {
            throw HttpException(Response.error<LoginResponseDto>(401, "".toResponseBody()))
        }
        val result = repo.login("operator@kpi.ua", "wrong")
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as DomainErrorException).uiError
        assertTrue(err is UiError.Unauthorized)
    }

    @Test
    fun `restoreSession clears expired tokens and logout wipes session`() = runTest {
        val validToken = MockTokenFactory.createToken("operator@kpi.ua", Role.USER, nowEpochSec = 100L, ttlSec = 500L)
        val expiredToken = MockTokenFactory.createToken("old@kpi.ua", Role.USER, nowEpochSec = 10L, ttlSec = 20L)

        val storage = MemoryTokenStorage(expiredToken)
        val repo = buildRepo(storage = storage, clockEpoch = { 300L })
        repo.restoreSession()
        assertNull(repo.currentSession.value)
        assertNull(storage.stored)

        storage.stored = validToken
        repo.restoreSession()
        assertEquals("operator@kpi.ua", repo.currentSession.value?.subject)

        repo.logout()
        assertNull(repo.currentSession.value)
        assertNull(storage.stored)
    }

    @Test
    fun `io exception during login maps to Network error`() = runTest {
        val repo = buildRepo { throw IOException("socket closed") }
        val result = repo.login("operator@kpi.ua", "1234")
        assertTrue((result.exceptionOrNull() as DomainErrorException).uiError is UiError.Network)
    }

    @Test
    fun `login trims email and accepts opaque server token`() = runTest {
        var captured: LoginRequestDto? = null
        val storage = MemoryTokenStorage()
        val repo = buildRepo(
            storage = storage,
            onLogin = { request ->
                captured = request
                LoginResponseDto(token = "opaque-token", email = "ops@kpi.ua", role = "admin")
            },
        )

        val result = repo.login("  ops@kpi.ua  ", "secret")

        assertTrue(result.isSuccess)
        assertEquals("ops@kpi.ua", captured?.email)
        val session = result.getOrNull()
        assertEquals("ops@kpi.ua", session?.subject)
        assertEquals(Role.ADMIN, session?.role)
        assertEquals(1_000_000L, session?.issuedAtEpochSec)
        assertEquals(
            1_000_000L + MockTokenFactory.DEFAULT_TTL_SEC,
            session?.expiresAtEpochSec,
        )
        assertEquals("opaque-token", storage.stored)
        assertEquals(session, repo.currentSession.value)
    }

    @Test
    fun `tokenHeader rejects token that expired while logged in`() = runTest {
        var now = 1_000_000L
        val storage = MemoryTokenStorage()
        val repo = buildRepo(storage = storage, clockEpoch = { now })

        assertTrue(repo.login("admin@kpi.ua", "admin123").isSuccess)
        assertTrue(repo.tokenHeader()?.startsWith("Bearer ") == true)

        now += MockTokenFactory.DEFAULT_TTL_SEC

        assertNull(repo.tokenHeader())
        assertNull(storage.stored)
        assertNull(repo.currentSession.value)
    }

    @Test
    fun `restoreSession clears malformed token`() = runTest {
        val storage = MemoryTokenStorage("not-a-jwt")
        val repo = buildRepo(storage = storage)

        repo.restoreSession()

        assertNull(repo.currentSession.value)
        assertNull(storage.stored)
    }

    @Test
    fun `offline login is a non-retryable network error`() = runTest {
        val repo = buildRepo(online = false)

        val error = (repo.login("operator@kpi.ua", "1234").exceptionOrNull() as DomainErrorException).uiError

        assertTrue(error is UiError.Network)
        assertFalse(error.isRetryable)
    }

    @Test
    fun `http 403 and 503 login failures map to domain ui errors`() = runTest {
        val forbidden = buildRepo {
            throw HttpException(Response.error<LoginResponseDto>(403, "".toResponseBody()))
        }
        val forbiddenError = (forbidden.login("operator@kpi.ua", "1234").exceptionOrNull() as DomainErrorException).uiError
        assertTrue(forbiddenError is UiError.Unauthorized)
        assertFalse(forbiddenError.isRetryable)

        val serverFailure = buildRepo {
            throw HttpException(Response.error<LoginResponseDto>(503, "".toResponseBody()))
        }
        val serverError = (serverFailure.login("operator@kpi.ua", "1234").exceptionOrNull() as DomainErrorException).uiError
        assertTrue(serverError is UiError.Server)
        assertTrue(serverError.isRetryable)
        assertEquals(503, (serverError as UiError.Server).code)
    }
}
