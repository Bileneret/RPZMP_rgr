package ua.kpi.iot_lighting.rgr.data.error

import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import java.io.IOException
import java.net.SocketTimeoutException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ua.kpi.iot_lighting.rgr.domain.model.DomainErrorException
import ua.kpi.iot_lighting.rgr.domain.model.UiError

class ErrorHandlerTest {
    @Test
    fun `maps network exceptions and marks transient retryable`() {
        val timeout = SocketTimeoutException("timeout")
        assertTrue(ErrorHandler.toUiError(timeout) is UiError.Network)
        assertTrue(ErrorHandler.isTransient(timeout))
        assertTrue(ErrorHandler.isTransient(IOException("reset")))
    }

    @Test
    fun `maps http codes properly`() {
        val err401 = HttpException(Response.error<Any>(401, "".toResponseBody()))
        val err500 = HttpException(Response.error<Any>(500, "".toResponseBody()))
        val err422 = HttpException(Response.error<Any>(422, "".toResponseBody()))

        assertTrue(ErrorHandler.toUiError(err401) is UiError.Unauthorized)
        assertFalse(ErrorHandler.isTransient(err401))

        assertTrue(ErrorHandler.toUiError(err500) is UiError.Server)
        assertTrue(ErrorHandler.isTransient(err500))

        assertTrue(ErrorHandler.toUiError(err422) is UiError.Validation)
        assertFalse(ErrorHandler.isTransient(err422))
    }

    @Test
    fun `json syntax exception maps to non-retryable server error`() {
        val ui = ErrorHandler.toUiError(JsonSyntaxException("bad json"))
        assertTrue(ui is UiError.Server)
        assertFalse(ui.isRetryable)
    }

    @Test
    fun `403 maps to unauthorized and 400 maps to validation`() {
        val forbidden = HttpException(Response.error<Any>(403, "".toResponseBody()))
        val badRequest = HttpException(Response.error<Any>(400, "".toResponseBody()))

        val forbiddenUi = ErrorHandler.toUiError(forbidden)
        assertTrue(forbiddenUi is UiError.Unauthorized)
        assertTrue(forbiddenUi.message.contains("403"))
        assertFalse(ErrorHandler.isTransient(forbidden))

        assertTrue(ErrorHandler.toUiError(badRequest) is UiError.Validation)
        assertFalse(ErrorHandler.isTransient(badRequest))
    }

    @Test
    fun `429 is retryable while 404 is a permanent server error`() {
        val tooManyRequests = HttpException(Response.error<Any>(429, "".toResponseBody()))
        val notFound = HttpException(Response.error<Any>(404, "".toResponseBody()))

        val throttled = ErrorHandler.toUiError(tooManyRequests) as UiError.Server
        assertEquals(429, throttled.code)
        assertTrue(throttled.isRetryable)
        assertTrue(ErrorHandler.isTransient(tooManyRequests))

        val missing = ErrorHandler.toUiError(notFound) as UiError.Server
        assertEquals(404, missing.code)
        assertFalse(missing.isRetryable)
        assertFalse(ErrorHandler.isTransient(notFound))
    }

    @Test
    fun `domain error passes through unchanged`() {
        val validation = DomainErrorException(UiError.Validation("bad"))
        assertSame(validation.uiError, ErrorHandler.toUiError(validation))
        assertFalse(ErrorHandler.isTransient(validation))

        val network = DomainErrorException(UiError.Network("offline"))
        assertSame(network.uiError, ErrorHandler.toUiError(network))
        assertTrue(ErrorHandler.isTransient(network))
    }

    @Test
    fun `unknown throwable uses message or generic fallback`() {
        val withMessage = ErrorHandler.toUiError(IllegalStateException("boom"))
        assertTrue(withMessage is UiError.Unknown)
        assertEquals("boom", withMessage.message)
        assertFalse(ErrorHandler.isTransient(IllegalStateException("boom")))

        val blank = ErrorHandler.toUiError(IllegalStateException("   "))
        assertEquals("Неочікувана помилка операції", blank.message)
    }

    @Test
    fun `generic json parse exception maps to non-retryable server error`() {
        val ui = ErrorHandler.toUiError(JsonParseException("bad"))

        assertTrue(ui is UiError.Server)
        assertEquals(502, (ui as UiError.Server).code)
        assertFalse(ui.isRetryable)
    }
}
