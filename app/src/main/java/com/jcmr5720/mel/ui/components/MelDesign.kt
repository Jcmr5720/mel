package com.jcmr5720.mel.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.res.vectorResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jcmr5720.mel.R
import com.jcmr5720.mel.theme.*

@Composable
internal fun OpticalArtwork(resource: Int, modifier: Modifier = Modifier, fraction: Float = .62f) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.mel_optical_rings), null, Modifier.fillMaxSize())
        Crossfade(resource, modifier = Modifier.fillMaxSize(fraction),
            animationSpec = tween(280), label = "optical state") { artwork ->
            Image(painterResource(artwork), null, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun MelPrimaryButton(
    label: String, icon: ImageVector, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, accent: Color = NeonCyan
) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = DarkBg)) {
        Icon(icon, null, Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
internal fun MelPinInput(pin: String, onChange: (String) -> Unit) {
    // One editable numeric field supports keyboards, paste, autofill and TalkBack;
    // the six cells reflect the actual input cursor, never independent stale values.
    BasicTextField(pin, { onChange(it.filter { ch -> ch in '0'..'9' }.take(6)) },
        modifier = Modifier.fillMaxWidth().testTag("mel_pin").semantics { contentDescription = "PIN de seis dígitos" },
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
        decorationBox = { inner ->
            Box {
                inner()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(6) { index ->
                        Surface(Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(10.dp),
                            color = GlassBg, border = BorderStroke(1.dp, if (index == pin.length) NeonCyan else GlassBorder)) {
                            Box(Modifier.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                Text(if (index < pin.length) "•" else "–", color = if (index < pin.length) NeonCyan else TextSecondary,
                                    fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        })
}

@Composable
internal fun melIcon(resourceId: Int): ImageVector = ImageVector.vectorResource(resourceId)
