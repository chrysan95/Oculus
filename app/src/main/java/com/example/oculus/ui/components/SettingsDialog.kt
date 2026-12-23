package com.example.oculus.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.oculus.data.AppSettings
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter
import com.example.oculus.ui.theme.TextMuted

@Composable
fun SettingsDialog(settings: AppSettings, onChange: (AppSettings) -> Unit, onClearHistory: () -> Unit, onDismiss: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    OculusDialog("Settings", onDismiss, confirmText = "Done") {
        SettingSwitch("Metronome click", "One count-in bar, then a click on every beat", settings.metronome) {
            onChange(settings.copy(metronome = it))
        }
        SettingSwitch("Auto-scroll", "Follow the music while it plays", settings.autoScroll) {
            onChange(settings.copy(autoScroll = it))
        }
        SettingSwitch("Auto-hide view pill", "Hide the pill when you're not touching the sheet", settings.autoHidePill) {
            onChange(settings.copy(autoHidePill = it))
        }
        SettingSwitch("Blurry photo warning", "Ask before using a blurry scan", settings.blurCheck) {
            onChange(settings.copy(blurCheck = it))
        }
        Text(
            "Open results in", style = MaterialTheme.typography.titleMedium, color = Color.White,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp)
        )
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("STAFF" to "Staff", "NUMBERS" to "123", "LETTERS" to "ABC").forEach { (v, label) ->
                FilterChip(
                    selected = settings.defaultView == v,
                    onClick = { onChange(settings.copy(defaultView = v)) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Base,
                        selectedLabelColor = Color.White,
                        labelColor = Lighter
                    )
                )
            }
        }
        TextButton(onClick = {
            if (confirmClear) { onClearHistory(); confirmClear = false } else confirmClear = true
        }) {
            Text(if (confirmClear) "Tap again to delete all history" else "Clear history", color = Color(0xFFFF8A8A))
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChecked(!checked) }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Base,
                uncheckedThumbColor = Lighter,
                uncheckedTrackColor = Emphasis,
                uncheckedBorderColor = TextMuted
            )
        )
    }
}
