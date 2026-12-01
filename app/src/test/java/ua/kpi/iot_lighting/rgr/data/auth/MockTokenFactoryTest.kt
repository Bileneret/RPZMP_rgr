package ua.kpi.iot_lighting.rgr.data.auth

import java.nio.charset.StandardCharsets
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.Role

class MockTokenFactoryTest {
    @Test
    fun `created token parses and verifies within ttl`() {
        val token = MockTokenFactory.createToken(
            subject = "admin@kpi.ua",
            role = Role.ADMIN,
            nowEpochSec = 1_000_000L,
            ttlSec = 3600L,
        )
        val payload = MockTokenFactory.parseAndVerify(
            token = token,
            nowEpochSec = 1_001_000L,
            verifySignature = true,
        )
        assertNotNull(payload)
        assertEquals("admin@kpi.ua", payload?.subject)
        assertEquals(Role.ADMIN, payload?.role)
    }

    @Test
    fun `expired or tampered token returns null`() {
        val token = MockTokenFactory.createToken(
            subject = "operator@kpi.ua",
            role = Role.USER,
            nowEpochSec = 1_000L,
            ttlSec = 60L,
        )
        assertNull(MockTokenFactory.parseAndVerify(token, nowEpochSec = 2_000L))
        val tampered = token.dropLast(3) + "xyz"
        assertNull(MockTokenFactory.parseAndVerify(tampered, nowEpochSec = 1_010L, verifySignature = true))
        assertNull(MockTokenFactory.parseAndVerify("bad.token", nowEpochSec = 1_010L))
    }

    @Test
    fun `blank and structurally malformed tokens are rejected`() {
        listOf(null, "", "   ", "a.b", "a.b.c.d", "..", "a..c", "a.b.").forEach { token ->
            assertNull("Expected null for [$token]", MockTokenFactory.parseAndVerify(token, nowEpochSec = 100L))
        }
    }

    @Test
    fun `unknown role wire name falls back to operator`() {
        val token = tokenWithPayload("""{"sub":"guest@kpi.ua","role":"guest","iat":1,"exp":999999}""")

        val payload = MockTokenFactory.parseAndVerify(token, nowEpochSec = 100L, verifySignature = false)

        assertNotNull(payload)
        assertEquals("guest@kpi.ua", payload?.subject)
        assertEquals(Role.USER, payload?.role)
    }

    @Test
    fun `blank subject and non-positive expiry are rejected`() {
        val blankSubject = tokenWithPayload("""{"sub":"   ","role":"user","iat":1,"exp":999999}""")
        val zeroExpiry = tokenWithPayload("""{"sub":"operator@kpi.ua","role":"user","iat":1,"exp":0}""")

        assertNull(MockTokenFactory.parseAndVerify(blankSubject, nowEpochSec = 100L))
        assertNull(MockTokenFactory.parseAndVerify(zeroExpiry, nowEpochSec = 100L))
    }

    @Test
    fun `invalid payload encoding is rejected`() {
        assertNull(MockTokenFactory.parseAndVerify("header.!!!.sig", nowEpochSec = 100L))
    }

    @Test
    fun `unverified parse accepts tampered signature but verified rejects`() {
        val token = MockTokenFactory.createToken(
            subject = "operator@kpi.ua",
            role = Role.USER,
            nowEpochSec = 1_000L,
            ttlSec = 100L,
        )
        val tampered = token.dropLast(3) + "abc"

        assertNotNull(
            MockTokenFactory.parseAndVerify(tampered, nowEpochSec = 1_050L, verifySignature = false),
        )
        assertNull(
            MockTokenFactory.parseAndVerify(tampered, nowEpochSec = 1_050L, verifySignature = true),
        )
    }

    @Test
    fun `default ttl defines the expiration boundary`() {
        val now = 2_000_000L
        val token = MockTokenFactory.createToken(subject = "admin@kpi.ua", role = Role.ADMIN, nowEpochSec = now)

        val payload = MockTokenFactory.parseAndVerify(token, nowEpochSec = now)

        assertEquals(now + MockTokenFactory.DEFAULT_TTL_SEC, payload?.expiresAtEpochSec)
        assertNotNull(
            MockTokenFactory.parseAndVerify(
                token,
                nowEpochSec = now + MockTokenFactory.DEFAULT_TTL_SEC - 1L,
            ),
        )
        assertNull(
            MockTokenFactory.parseAndVerify(
                token,
                nowEpochSec = now + MockTokenFactory.DEFAULT_TTL_SEC,
            ),
        )
    }

    @Test
    fun `zero ttl token is expired immediately`() {
        val token = MockTokenFactory.createToken(
            subject = "operator@kpi.ua",
            role = Role.USER,
            nowEpochSec = 500L,
            ttlSec = 0L,
        )

        assertNull(MockTokenFactory.parseAndVerify(token, nowEpochSec = 500L))
    }

    private fun tokenWithPayload(payloadJson: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString(
            """{"alg":"HS256","typ":"JWT"}""".toByteArray(StandardCharsets.UTF_8),
        )
        val payload = encoder.encodeToString(payloadJson.toByteArray(StandardCharsets.UTF_8))
        return "$header.$payload.signature"
    }
}
