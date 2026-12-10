package com.jcmr5720.mel.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jcmr5720.mel.camera.engine.CaptureProfile
import com.jcmr5720.mel.theme.TextPrimary
import com.jcmr5720.mel.theme.TextSecondary

@Composable
internal fun OwnerCaptureProfilePicker(
    selected: CaptureProfile,
    enabled: Boolean,
    onSelect: (CaptureProfile) -> Unit
) {
    Text("Calidad de captura", color = TextPrimary,
        style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Column(Modifier.selectableGroup()) {
        CaptureProfile.entries.forEach { profile ->
            val detail = when (profile) {
                CaptureProfile.MAXIMUM -> "Hasta 4K; prioriza la calidad de las fotos."
                CaptureProfile.BALANCED -> "Hasta 1080p; equilibrio entre calidad y tamaño."
                CaptureProfile.LIGHT -> "Hasta 720p; prioriza la rapidez de las fotos."
            }
            Row(
                Modifier.fillMaxWidth().selectable(
                    selected = selected == profile,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = { onSelect(profile) }
                ).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected == profile, onClick = null, enabled = enabled)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.label, color = TextPrimary)
                    Text(detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    Text("Se aplica al iniciar la cámara. La resolución final depende del dispositivo.",
        color = TextSecondary, style = MaterialTheme.typography.bodySmall)
}
