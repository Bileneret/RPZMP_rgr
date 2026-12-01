package ua.kpi.iot_lighting.rgr.data.auth

import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthInterceptorTest {

    @Test
    fun `login request bypasses authorization header`() {
        var providerCalls = 0
        val interceptor = AuthInterceptor {
            providerCalls += 1
            "Bearer secret"
        }
        val chain = RecordingChain(
            Request.Builder().url("http://127.0.0.1:8082/auth/login").build(),
        )

        interceptor.intercept(chain)

        assertNull(chain.proceeded?.header("Authorization"))
        assertEquals(0, providerCalls)
    }

    @Test
    fun `protected request receives bearer header`() {
        val interceptor = AuthInterceptor { "Bearer abc.def.ghi" }
        val chain = RecordingChain(
            Request.Builder().url("http://127.0.0.1:8082/lights").build(),
        )

        interceptor.intercept(chain)

        assertEquals("Bearer abc.def.ghi", chain.proceeded?.header("Authorization"))
    }

    @Test
    fun `missing or blank provider value leaves request without header`() {
        var header: String? = null
        val interceptor = AuthInterceptor { header }

        val missing = RecordingChain(
            Request.Builder().url("http://127.0.0.1:8082/lights").build(),
        )
        interceptor.intercept(missing)
        assertNull(missing.proceeded?.header("Authorization"))

        header = "   "
        val blank = RecordingChain(
            Request.Builder().url("http://127.0.0.1:8082/lights").build(),
        )
        interceptor.intercept(blank)
        assertNull(blank.proceeded?.header("Authorization"))
    }

    @Test
    fun `login path with trailing slash or login text in query is not exempt`() {
        val interceptor = AuthInterceptor { "Bearer token" }

        val trailing = RecordingChain(
            Request.Builder().url("http://127.0.0.1:8082/auth/login/").build(),
        )
        interceptor.intercept(trailing)
        assertEquals("Bearer token", trailing.proceeded?.header("Authorization"))

        val query = RecordingChain(
            Request.Builder()
                .url("http://127.0.0.1:8082/lights?redirect=/auth/login")
                .build(),
        )
        interceptor.intercept(query)
        assertEquals("Bearer token", query.proceeded?.header("Authorization"))
    }

    @Test
    fun `provider value replaces stale authorization header`() {
        val interceptor = AuthInterceptor { "Bearer fresh" }
        val chain = RecordingChain(
            Request.Builder()
                .url("http://127.0.0.1:8082/lights")
                .header("Authorization", "Bearer stale")
                .build(),
        )

        interceptor.intercept(chain)

        assertEquals("Bearer fresh", chain.proceeded?.header("Authorization"))
    }

    private class RecordingChain(
        private val request: Request,
    ) : Interceptor.Chain {
        var proceeded: Request? = null

        override fun request(): Request = request

        override fun proceed(request: Request): Response {
            proceeded = request
            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("".toResponseBody(null))
                .build()
        }

        override fun connection(): Connection? = null

        override fun call(): Call = error("call is not used in this test")

        override fun connectTimeoutMillis(): Int = 1_000

        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this

        override fun readTimeoutMillis(): Int = 1_000

        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this

        override fun writeTimeoutMillis(): Int = 1_000

        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }
}
