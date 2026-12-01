package ua.kpi.iot_lighting.rgr.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Перевірка маршрутів Navigation Compose: унікальність, склад вкладок
 * і те, що екран «Про застосунок» не входить до нижньої панелі.
 */
class AppTabTest {

    @Test
    fun `tab routes are unique`() {
        val routes = AppTab.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `bottom bar contains four tabs and starts with devices`() {
        assertEquals(4, AppTab.entries.size)
        assertEquals("devices", AppTab.entries.first().route)
    }

    @Test
    fun `about route is outside bottom tabs`() {
        assertFalse(AppTab.entries.any { it.route == ABOUT_ROUTE })
    }
}
