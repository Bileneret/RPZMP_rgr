package ua.kpi.iot_lighting.rgr.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterSortLogicTest {
    private val devices = listOf(
        LightDevice(1L, "Альфа ліхтар", "Вулиця", 120, true, lastUpdatedAt = 100L),
        LightDevice(2L, "Бета Склад", "Склад", 200, false, lastUpdatedAt = 300L),
        LightDevice(3L, "Гамма Парк", "Парк", 60, true, lastUpdatedAt = 200L),
        LightDevice(4L, "Дельта Парковка", "Паркування", 90, false, lastUpdatedAt = 50L),
    )

    @Test
    fun `search query matches name or zone case-insensitively`() {
        val byName = DeviceFilterSortLogic.apply(devices, FilterSortState(searchQuery = "альфа"))
        assertEquals(listOf(1L), byName.map { it.id })

        val byZone = DeviceFilterSortLogic.apply(devices, FilterSortState(searchQuery = "парк"))
        assertEquals(listOf(3L, 4L), byZone.map { it.id })
    }

    @Test
    fun `multi-criteria filtering combines status zone and minPower`() {
        val filter = FilterSortState(
            statusFilter = StatusFilter.ON,
            selectedZone = "Вулиця",
            minPowerW = 100,
        )
        val result = DeviceFilterSortLogic.apply(devices, filter)
        assertEquals(listOf(1L), result.map { it.id })
        assertEquals(3, filter.activeFilterCount)
        assertFalse(filter.isDefault)
    }

    @Test
    fun `sort options order by name power desc and lastUpdated desc`() {
        val byPower = DeviceFilterSortLogic.apply(
            devices,
            FilterSortState(sortOption = DeviceSortOption.BY_POWER_DESC),
        )
        assertEquals(listOf(2L, 1L, 4L, 3L), byPower.map { it.id })

        val byUpdated = DeviceFilterSortLogic.apply(
            devices,
            FilterSortState(sortOption = DeviceSortOption.BY_LAST_UPDATED),
        )
        assertEquals(listOf(2L, 3L, 1L, 4L), byUpdated.map { it.id })
        assertEquals(0, FilterSortState(sortOption = DeviceSortOption.BY_POWER_DESC).activeFilterCount)
        assertFalse(FilterSortState(sortOption = DeviceSortOption.BY_POWER_DESC).isDefault)
        assertTrue(FilterSortState().isDefault)
    }

    @Test
    fun `status off filter keeps only powered off devices`() {
        val result = DeviceFilterSortLogic.apply(
            devices,
            FilterSortState(statusFilter = StatusFilter.OFF),
        )
        assertEquals(listOf(2L, 4L), result.map { it.id })
    }

    @Test
    fun `zone filter is case insensitive and min power is inclusive`() {
        val byZone = DeviceFilterSortLogic.apply(
            devices,
            FilterSortState(selectedZone = "вулиця"),
        )
        assertEquals(listOf(1L), byZone.map { it.id })

        val inclusive = DeviceFilterSortLogic.apply(devices, FilterSortState(minPowerW = 120))
        assertEquals(listOf(1L, 2L), inclusive.map { it.id })

        val stricter = DeviceFilterSortLogic.apply(devices, FilterSortState(minPowerW = 121))
        assertEquals(listOf(2L), stricter.map { it.id })
    }

    @Test
    fun `blank search query does not filter anything`() {
        val result = DeviceFilterSortLogic.apply(devices, FilterSortState(searchQuery = "   "))
        assertEquals(devices.map { it.id }.sorted(), result.map { it.id }.sorted())
    }

    @Test
    fun `name sorting is case insensitive and ties break by id`() {
        val items = listOf(
            LightDevice(30L, "лампа", "Вулиця", 10, true),
            LightDevice(10L, "Лампа", "Вулиця", 10, true),
            LightDevice(20L, "Алея", "Вулиця", 10, true),
        )

        val sorted = DeviceFilterSortLogic.apply(items, FilterSortState())

        assertEquals(listOf(20L, 10L, 30L), sorted.map { it.id })
    }

    @Test
    fun `last updated sorting breaks equal timestamps by descending id`() {
        val items = listOf(
            LightDevice(1L, "A", "Вулиця", 10, true, lastUpdatedAt = 100L),
            LightDevice(2L, "B", "Вулиця", 10, true, lastUpdatedAt = 100L),
            LightDevice(3L, "C", "Вулиця", 10, true, lastUpdatedAt = 200L),
        )

        val sorted = DeviceFilterSortLogic.apply(
            items,
            FilterSortState(sortOption = DeviceSortOption.BY_LAST_UPDATED),
        )

        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `active filter count ignores whitespace and counts every criterion`() {
        assertEquals(0, FilterSortState(searchQuery = "   ").activeFilterCount)
        assertTrue(FilterSortState(searchQuery = "   ").isDefault)

        val allCriteria = FilterSortState(
            searchQuery = "лампа",
            statusFilter = StatusFilter.ON,
            selectedZone = "Парк",
            minPowerW = 1,
        )
        assertEquals(4, allCriteria.activeFilterCount)
        assertFalse(allCriteria.isDefault)
    }
}
