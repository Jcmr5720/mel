package com.jcmr5720.mel.ui.camera

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.service.OwnerDeviceHealth
import com.jcmr5720.mel.theme.MelTheme
import org.junit.Rule
import org.junit.Test

class OwnerHealthPanelTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun warningsRemainVisibleWhenDetailsAreCollapsed() {
        compose.setContent {
            MelTheme {
                Column(Modifier.width(260.dp).verticalScroll(rememberScrollState())) {
                    OwnerHealthPanel(OwnerDeviceHealth(10, false, 42f, 100L, 3, true))
                }
            }
        }
        compose.onNodeWithText("Estado del teléfono").assertIsDisplayed()
        compose.onNodeWithText("El teléfono está bajo presión térmica.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Temperatura de batería").assertDoesNotExist()
        compose.onNodeWithText("Más detalles del teléfono").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Temperatura de batería").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ocultar detalles del teléfono").performScrollTo().performClick()
        compose.onNodeWithText("Temperatura de batería").assertDoesNotExist()
        compose.onNodeWithText("Revisa la batería y el espacio disponible", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun missingTelemetryIsNotReportedAsNormal() {
        compose.setContent {
            MelTheme { Column { OwnerHealthPanel(null) } }
        }
        compose.onNodeWithText("Normal", substring = false).assertDoesNotExist()
        compose.onNodeWithText("Severo", substring = false).assertDoesNotExist()
        compose.onAllNodesWithText("Sin datos", substring = false).assertCountEquals(3)
        compose.onNodeWithText("Más detalles del teléfono").assertExists()
    }
}
