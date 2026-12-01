package ua.kpi.iot_lighting.rgr.ui.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.MainDispatcherRule
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.Role
import ua.kpi.iot_lighting.rgr.domain.model.TokenPayload
import ua.kpi.iot_lighting.rgr.domain.model.UiError
import ua.kpi.iot_lighting.rgr.domain.repository.AuthRepository

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private class FakeAuthRepo(
        private val onLogin: suspend (String, String) -> Result<TokenPayload> = { email, _ ->
            Result.success(TokenPayload(email, Role.USER, 100L, 9999L))
        },
    ) : AuthRepository {
        private val session = MutableStateFlow<TokenPayload?>(null)
        var loginCalls = 0
        var lastEmail: String? = null
        override val currentSession: StateFlow<TokenPayload?> = session
        override suspend fun restoreSession() = Unit
        override suspend fun login(email: String, password: String): Result<TokenPayload> {
            loginCalls += 1
            lastEmail = email
            val res = onLogin(email, password)
            session.value = res.getOrNull()
            return res
        }
        override suspend fun logout() { session.value = null }
        override fun tokenHeader(): String? = null
    }

    @Test
    fun `invalid form sets validation errors without hitting repository`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeAuthRepo()
        val vm = LoginViewModel(repo)

        vm.submit()
        assertNotNull(vm.state.value.emailError)
        assertNotNull(vm.state.value.passwordError)
        assertEquals(0, repo.loginCalls)
        assertFalse(vm.state.value.isSubmitting)
    }

    @Test
    fun `demo admin login succeeds and unauthorized surfaces error`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeAuthRepo { email, password ->
            if (password == "wrong") {
                Result.failure(DomainErrorException(UiError.Unauthorized("Bad credentials")))
            } else {
                Result.success(TokenPayload(email, Role.ADMIN, 100L, 9999L))
            }
        }
        val vm = LoginViewModel(repo)
        vm.fillDemoAdmin()
        vm.onPasswordChange("wrong")
        vm.submit()
        advanceUntilIdle()
        assertTrue(vm.state.value.error is UiError.Unauthorized)

        vm.fillDemoAdmin()
        vm.submit()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals("", vm.state.value.email)
        assertEquals("", vm.state.value.password)
        assertEquals(Role.ADMIN, repo.currentSession.value?.role)
    }

    @Test
    fun `demo operator fills credentials and clears previous errors`() = runTest(mainDispatcherRule.dispatcher) {
        val vm = LoginViewModel(FakeAuthRepo())
        vm.submit()
        assertNotNull(vm.state.value.emailError)

        vm.fillDemoOperator()

        assertEquals("user@light.io", vm.state.value.email)
        assertEquals("user123", vm.state.value.password)
        assertNull(vm.state.value.emailError)
        assertNull(vm.state.value.passwordError)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `typing clears validation errors for the edited field`() = runTest(mainDispatcherRule.dispatcher) {
        val vm = LoginViewModel(FakeAuthRepo())
        vm.submit()
        assertNotNull(vm.state.value.emailError)
        assertNotNull(vm.state.value.passwordError)

        vm.onEmailChange("user@light.io")
        assertNull(vm.state.value.emailError)
        assertNotNull(vm.state.value.passwordError)

        vm.onPasswordChange("user123")
        assertNull(vm.state.value.passwordError)
    }

    @Test
    fun `email is trimmed before repository login`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeAuthRepo()
        val vm = LoginViewModel(repo)
        vm.onEmailChange("  user@light.io  ")
        vm.onPasswordChange("user123")

        vm.submit()
        advanceUntilIdle()

        assertEquals("user@light.io", repo.lastEmail)
        assertEquals(1, repo.loginCalls)
    }

    @Test
    fun `submitting flag is true in flight and false after failure`() = runTest(mainDispatcherRule.dispatcher) {
        val pending = CompletableDeferred<Result<TokenPayload>>()
        val repo = FakeAuthRepo { _, _ -> pending.await() }
        val vm = LoginViewModel(repo)
        vm.onEmailChange("operator@light.io")
        vm.onPasswordChange("user123")

        vm.submit()
        runCurrent()

        assertTrue(vm.state.value.isSubmitting)
        assertNull(vm.state.value.error)

        pending.complete(Result.failure(DomainErrorException(UiError.Network("offline"))))
        advanceUntilIdle()

        assertFalse(vm.state.value.isSubmitting)
        assertTrue(vm.state.value.error is UiError.Network)
    }

    @Test
    fun `logout clears typed credentials through session observer`() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeAuthRepo()
        val vm = LoginViewModel(repo)
        vm.fillDemoOperator()
        vm.submit()
        advanceUntilIdle()
        assertEquals("", vm.state.value.email)

        vm.onEmailChange("typed@light.io")
        vm.onPasswordChange("typed123")
        runCurrent()

        repo.logout()
        advanceUntilIdle()

        assertEquals("", vm.state.value.email)
        assertEquals("", vm.state.value.password)
        assertNull(vm.state.value.emailError)
        assertNull(vm.state.value.passwordError)
    }
}
