package com.jcmr5720.mel.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import com.jcmr5720.mel.CameraMode
import com.jcmr5720.mel.ControllerMode
import com.jcmr5720.mel.theme.MelTheme
import com.jcmr5720.mel.ui.components.InstructionsDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainScreenTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun testDashboardExists() {
        composeTestRule.setContent { MelTheme { MainScreen(onItemClick = {}) } }
        composeTestRule.onNodeWithText("Mel").assertExists()
        composeTestRule.onNodeWithText("Usar como cámara").assertHasClickAction()
        composeTestRule.onNodeWithText("Controlar cámara").assertHasClickAction()
    }

    @Test
    fun bothRolesNavigateToTheirOriginalDestinations() {
        var destination: NavKey? = null
        composeTestRule.setContent {
            MelTheme { DashboardScreen(onItemClick = { destination = it }) }
        }
        composeTestRule.onNodeWithText("Usar como cámara").performClick()
        composeTestRule.runOnIdle { assertEquals(CameraMode, destination) }
        composeTestRule.onNodeWithText("Controlar cámara").performClick()
        composeTestRule.runOnIdle { assertEquals(ControllerMode, destination) }
    }

    @Test
    fun helpIsDismissibleAndCanBeReadAgain() {
        val visible = mutableStateOf(true)
        composeTestRule.setContent {
            MelTheme {
                if (visible.value) InstructionsDialog("Ayuda", listOf("Conecta por Wi-Fi.")) { visible.value = false }
            }
        }
        composeTestRule.onNodeWithText("Conecta por Wi-Fi.").assertExists()
        composeTestRule.onNodeWithText("Entendido").performClick()
        composeTestRule.onNodeWithText("Ayuda").assertDoesNotExist()
        composeTestRule.runOnIdle { visible.value = true }
        composeTestRule.onNodeWithText("Ayuda").assertExists()
    }
}
