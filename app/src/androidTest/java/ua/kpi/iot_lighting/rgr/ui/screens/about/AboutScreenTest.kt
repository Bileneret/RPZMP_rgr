package ua.kpi.iot_lighting.rgr.ui.screens.about

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.ui.theme.IoTLightingTheme

/**
 * Compose UI-тест екрана «Про застосунок»: перевіряє, що екран
 * показує назву роботи, варіант і посилання на репозиторій РГР.
 */
class AboutScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aboutScreenShowsRgrIdentityAndRepository() {
        composeRule.setContent {
            IoTLightingTheme {
                AboutScreen(onBack = {})
            }
        }

        composeRule.onNodeWithText("Розрахунково-графічна робота · Варіант 13").assertIsDisplayed()
        composeRule.onNodeWithText("GitHub-репозиторій").assertExists()
        composeRule.onNodeWithText("github.com/Bileneret/RPZMP_rgr").assertExists()
    }
}
