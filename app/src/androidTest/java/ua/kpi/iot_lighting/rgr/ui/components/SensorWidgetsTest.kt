package ua.kpi.iot_lighting.rgr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import ua.kpi.iot_lighting.rgr.ui.theme.AmberPrimary
import ua.kpi.iot_lighting.rgr.ui.theme.IoTLightingTheme

/** Димовий UI-тест кастомних Canvas-компонентів (ПЗ20). */
class SensorWidgetsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allSensorWidgetsAreComposed() {
        composeRule.setContent {
            IoTLightingTheme {
                Column {
                    TiltBubble(
                        x = 1.2f,
                        y = -0.4f,
                        color = AmberPrimary,
                        modifier = Modifier.size(120.dp).testTag("tilt"),
                    )
                    RadialGauge(
                        value = 420f,
                        maxValue = 2000f,
                        unit = "лк",
                        label = "освітленість",
                        color = AmberPrimary,
                        modifier = Modifier.size(140.dp).testTag("gauge"),
                    )
                    VectorCompass(
                        azimuthDeg = 135f,
                        color = AmberPrimary,
                        modifier = Modifier.size(140.dp).testTag("compass"),
                    )
                    SensorSparkline(
                        values = listOf(1f, 4f, 2f, 8f),
                        color = AmberPrimary,
                        modifier = Modifier.size(120.dp).testTag("sparkline"),
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tilt").assertExists()
        composeRule.onNodeWithTag("gauge").assertExists()
        composeRule.onNodeWithTag("compass").assertExists()
        composeRule.onNodeWithTag("sparkline").assertExists()
    }
}
