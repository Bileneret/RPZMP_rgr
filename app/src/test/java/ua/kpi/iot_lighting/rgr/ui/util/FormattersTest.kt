package ua.kpi.iot_lighting.rgr.ui.util

import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FormattersTest {

    private lateinit var originalTimeZone: TimeZone

    @Before
    fun useUtc() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun `power keeps watts suffix`() {
        assertEquals("150 Вт", Formatters.formatPower(150))
        assertEquals("0 Вт", Formatters.formatPower(0))
    }

    @Test
    fun `timestamps render as day dot month and time`() {
        assertEquals("01.01 00:00", Formatters.formatTimestamp(JAN_1_2024_UTC))
        assertEquals("00:00:00", Formatters.formatTimeOnly(JAN_1_2024_UTC))
        assertEquals("00:00:01", Formatters.formatTimeOnly(1_000L))
    }

    @Test
    fun `missing or non-positive timestamps render as dash`() {
        assertEquals("—", Formatters.formatTimestamp(null))
        assertEquals("—", Formatters.formatTimestamp(0L))
        assertEquals("—", Formatters.formatTimestamp(-1L))
        assertEquals("—", Formatters.formatTimeOnly(null))
        assertEquals("—", Formatters.formatTimeOnly(0L))
        assertEquals("—", Formatters.formatTimeOnly(-1L))
    }

    @Test
    fun `distance uses meters below one kilometre and kilometres above`() {
        assertEquals("0 м", Formatters.formatDistance(0))
        assertEquals("999 м", Formatters.formatDistance(999))
        assertEquals("1,00 км", Formatters.formatDistance(1_000))
        assertEquals("1,50 км", Formatters.formatDistance(1_500))
    }

    @Test
    fun `coordinates always use dot separator with four digits`() {
        assertEquals("47.9635, 33.4325", Formatters.formatCoordinates(47.9635, 33.4325))
        assertEquals("-0.0001, 0.0000", Formatters.formatCoordinates(-0.0001, 0.0))
    }

    @Test
    fun `energy and money use ukrainian decimal comma`() {
        assertEquals("3,24 кВт·год", Formatters.formatKwh(3.24))
        assertEquals("0,00 кВт·год", Formatters.formatKwh(0.0))
        assertEquals("14,58 ₴", Formatters.formatMoney(14.58))
        assertEquals("0,00 ₴", Formatters.formatMoney(0.0))
    }

    private companion object {
        /** 2024-01-01T00:00:00Z */
        const val JAN_1_2024_UTC = 1_704_067_200_000L
    }
}
