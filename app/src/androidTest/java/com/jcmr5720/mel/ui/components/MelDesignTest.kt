package com.jcmr5720.mel.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import com.jcmr5720.mel.theme.MelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MelDesignTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun pinIsNumericAndLimitedToSixDigits() {
        val pin = mutableStateOf("")
        compose.setContent { MelTheme { MelPinInput(pin.value) { pin.value = it } } }
        compose.onNodeWithTag("mel_pin").performTextInput("12a345678")
        compose.runOnIdle { assertEquals("123456", pin.value) }
    }
}
