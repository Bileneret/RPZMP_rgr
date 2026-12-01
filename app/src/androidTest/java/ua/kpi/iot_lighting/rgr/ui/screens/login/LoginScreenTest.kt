package ua.kpi.iot_lighting.rgr.ui.screens.login

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.domain.model.UiError
import ua.kpi.iot_lighting.rgr.ui.theme.IoTLightingTheme
import ua.kpi.iot_lighting.rgr.ui.viewmodel.LoginUiState

/**
 * Compose UI-тест екрана входу: перевіряє відображення помилок валідації
 * та реакцію на натискання кнопки демо-входу.
 */
class LoginScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun validationErrorsAndServerErrorAreDisplayed() {
        composeRule.setContent {
            IoTLightingTheme {
                LoginScreen(
                    uiState = LoginUiState(
                        email = "admin@light.io",
                        emailError = "Вкажіть коректний email",
                        passwordError = "Пароль закороткий",
                        error = UiError.Network("Немає з'єднання"),
                    ),
                    onEmailChange = {},
                    onPasswordChange = {},
                    onFillOperator = {},
                    onFillAdmin = {},
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Вкажіть коректний email").assertIsDisplayed()
        composeRule.onNodeWithText("Пароль закороткий").assertIsDisplayed()
        composeRule.onNodeWithText("Немає з'єднання").assertIsDisplayed()
    }

    @Test
    fun demoButtonInvokesCallback() {
        var adminClicks = 0

        composeRule.setContent {
            IoTLightingTheme {
                LoginScreen(
                    uiState = LoginUiState(),
                    onEmailChange = {},
                    onPasswordChange = {},
                    onFillOperator = {},
                    onFillAdmin = { adminClicks++ },
                    onSubmit = {},
                )
            }
        }

        composeRule.onNodeWithText("Адмін", substring = true).performClick()

        assertEquals(1, adminClicks)
    }
}
