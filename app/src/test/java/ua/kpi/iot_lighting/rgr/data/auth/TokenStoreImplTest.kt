package ua.kpi.iot_lighting.rgr.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import ua.kpi.iot_lighting.rgr.testing.FakeSharedPreferences

class TokenStoreImplTest {

    @Test
    fun `write stores token and read returns it`() {
        val prefs = FakeSharedPreferences()
        val store = TokenStore(prefs)

        assertNull(store.read())
        store.write("header.payload.signature")

        assertEquals("header.payload.signature", store.read())
        assertEquals("header.payload.signature", prefs.values["jwt_token"])
    }

    @Test
    fun `blank token removes stored value`() {
        val prefs = FakeSharedPreferences(mapOf("jwt_token" to "old-token"))
        val store = TokenStore(prefs)

        store.write("   ")

        assertNull(store.read())
        assertFalse(prefs.values.containsKey("jwt_token"))

        store.write(null)
        assertNull(store.read())
        assertFalse(prefs.values.containsKey("jwt_token"))
    }

    @Test
    fun `clear removes only stored token`() {
        val prefs = FakeSharedPreferences(mapOf("jwt_token" to "token", "other" to "keep"))
        TokenStore(prefs).clear()

        assertNull(prefs.values["jwt_token"])
        assertEquals("keep", prefs.values["other"])
    }

    @Test
    fun `read ignores externally written blank token`() {
        val prefs = FakeSharedPreferences(mapOf("jwt_token" to "   "))
        assertNull(TokenStore(prefs).read())
    }
}
