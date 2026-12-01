package ua.kpi.iot_lighting.rgr.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.SensorReading
import ua.kpi.iot_lighting.rgr.domain.model.SensorSort
import ua.kpi.iot_lighting.rgr.domain.model.SensorTableFilter
import ua.kpi.iot_lighting.rgr.domain.model.SensorType

class SensorTableLogicTest {

    private val history = mapOf(
        SensorType.LIGHT to listOf(
            SensorReading(SensorType.LIGHT, x = 120f, timestamp = 100L),
            SensorReading(SensorType.LIGHT, x = 800f, timestamp = 300L),
        ),
        SensorType.ACCELEROMETER to listOf(
            SensorReading(SensorType.ACCELEROMETER, x = 3f, y = 4f, z = 0f, timestamp = 200L),
            SensorReading(SensorType.ACCELEROMETER, x = 0f, y = 0f, z = 9.8f, timestamp = 400L),
        ),
    )

    @Test
    fun `empty filter returns every reading newest first`() {
        val rows = SensorTableLogic.rows(history, SensorTableFilter())
        assertEquals(4, rows.size)
        assertEquals(400L, rows.first().timestamp)
        assertEquals(100L, rows.last().timestamp)
    }

    @Test
    fun `type filter keeps only selected sensors`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(types = setOf(SensorType.LIGHT)),
        )
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.type == SensorType.LIGHT })
    }

    @Test
    fun `minimum magnitude filters weak readings`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(minMagnitude = 6f),
        )
        assertEquals("rows=$rows", 3, rows.size)
        assertTrue(rows.all { it.value >= 6f })
    }

    @Test
    fun `value sort orders by magnitude descending`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(sort = SensorSort.VALUE_DESC),
        )
        assertEquals(800f, rows.first().value, 0.001f)
        assertEquals(5f, rows.last().value, 0.001f)
    }

    @Test
    fun `type sort groups sensors together`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(sort = SensorSort.TYPE),
        )
        val firstTypes = rows.map { it.type }
        assertEquals(SensorType.LIGHT, firstTypes.first())
        assertEquals(SensorType.ACCELEROMETER, firstTypes.last())
    }

    @Test
    fun `vector reading exposes magnitude and axes text`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(types = setOf(SensorType.ACCELEROMETER)),
        )
        val vector = rows.first { it.value == 5f }
        assertEquals(5f, vector.value, 0.001f)
        assertTrue(vector.axes.contains("x 3"))
        assertTrue(vector.axes.contains("y 4"))
    }

    @Test
    fun `oldest sort returns the earliest reading first`() {
        val rows = SensorTableLogic.rows(
            history,
            SensorTableFilter(sort = SensorSort.OLDEST),
        )
        assertEquals(100L, rows.first().timestamp)
    }
}
