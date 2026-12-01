package ua.kpi.iot_lighting.rgr.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialsValidatorTest {
    @Test
    fun `valid email and password pass validation`() {
        val result = CredentialsValidator.validate("operator@kpi.ua", "1234")
        assertTrue(result.isValid)
        assertEquals(null, result.emailError)
        assertEquals(null, result.passwordError)
    }

    @Test
    fun `invalid email and short password fail validation`() {
        val result = CredentialsValidator.validate("not-an-email", "12")
        assertFalse(result.isValid)
        assertNotNull(result.emailError)
        assertNotNull(result.passwordError)
    }

    @Test
    fun `blank inputs return explicit messages`() {
        val result = CredentialsValidator.validate("   ", "")
        assertFalse(result.isValid)
        assertNotNull(result.emailError)
        assertNotNull(result.passwordError)
    }

    @Test
    fun `email is trimmed and uppercase is accepted`() {
        val result = CredentialsValidator.validate("  Operator@KPI.UA  ", "1234")

        assertTrue(result.isValid)
        assertEquals(null, result.emailError)
    }

    @Test
    fun `password minimum length boundary is four characters`() {
        val tooShort = CredentialsValidator.validate("operator@kpi.ua", "123")
        assertEquals("Пароль має містити щонайменше 4 символи", tooShort.passwordError)

        val boundary = CredentialsValidator.validate("operator@kpi.ua", "1234")
        assertEquals(null, boundary.passwordError)
    }

    @Test
    fun `malformed emails are rejected`() {
        listOf(
            "plainaddress",
            "user@domain",
            "user@.com",
            "user name@kpi.ua",
            "@kpi.ua",
        ).forEach { email ->
            val result = CredentialsValidator.validate(email, "1234")
            assertNotNull("Expected rejection for [$email]", result.emailError)
        }
    }

    @Test
    fun `validation messages are explicit for each failure kind`() {
        assertEquals(
            "Введіть електронну пошту",
            CredentialsValidator.validate("   ", "1234").emailError,
        )
        assertEquals(
            "Некоректний формат email",
            CredentialsValidator.validate("bad-email", "1234").emailError,
        )
        assertEquals(
            "Введіть пароль",
            CredentialsValidator.validate("operator@kpi.ua", "    ").passwordError,
        )
    }
}
