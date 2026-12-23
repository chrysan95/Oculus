package com.example.oculus.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.oculus.R
import com.example.oculus.ui.theme.Background
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Darker

data class NavActions(
    val onCamera: () -> Unit,
    val onHistory: () -> Unit,
    val onHelp: () -> Unit,
    val onSettings: () -> Unit
)

@Composable
fun OculusTopBar(nav: NavActions, tint: Color, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val logoText = MaterialTheme.typography.titleMedium.copy(brush = Brush.linearGradient(listOf(Base, Darker, Base)))
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Menu, "Menu", tint = tint) }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = Background,
                shape = RoundedCornerShape(16.dp)
            ) {
                DropdownMenuItem(
                    text = { Text("How to use", style = logoText) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null, tint = Darker) },
                    onClick = { menu = false; nav.onHelp() }
                )
                DropdownMenuItem(
                    text = { Text("Settings", style = logoText) },
                    leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = Darker) },
                    onClick = { menu = false; nav.onSettings() }
                )
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.oculus_wordmark), "Oculus",
                Modifier.height(30.dp).clickable { nav.onCamera() }
            )
        }
        IconButton(onClick = nav.onHistory) { Icon(Icons.Rounded.History, "History", tint = tint) }
    }
}
