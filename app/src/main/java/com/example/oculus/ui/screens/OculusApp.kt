package com.example.oculus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.oculus.MainViewModel
import com.example.oculus.Screen
import com.example.oculus.ui.components.GuideDialog
import com.example.oculus.ui.components.NavActions
import com.example.oculus.ui.components.OculusDialog
import com.example.oculus.ui.components.SettingsDialog
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Lighter

private val HELP_ROWS = listOf(
    "Scan" to "Photo of a staff or numbered sheet · 3 a day",
    "Swipe ←" to "Type your own notes",
    "Swipe →" to "Open History",
    "♪ 123 ABC" to "Tap the pill to switch views",
    "Pinch" to "Zoom the sheet",
    "⬇" to "Save PNG, PDF, MusicXML or MIDI",
    "Title" to "Key, tempo, terms and Edit notes",
    "Hold" to "Edit ✎ or delete ✕ in History"
)

@Composable
fun OculusApp(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val remaining by vm.remaining.collectAsState()
    val history by vm.history.items.collectAsState()
    val settings by vm.settings.collectAsState()
    var showHelp by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    val nav = NavActions(
        onCamera = { vm.homePage = PAGE_SCAN; vm.go(Screen.Home) },
        onHistory = { vm.homePage = PAGE_HISTORY; vm.go(Screen.Home) },
        onHelp = { showHelp = true },
        onSettings = { showSettings = true }
    )

    BackHandler(enabled = vm.screen != Screen.Home && vm.screen != Screen.Splash) { vm.back() }

    Box(Modifier.fillMaxSize()) {
        when (val s = vm.screen) {
            Screen.Splash -> SplashScreen()
            Screen.Home -> HomeScreen(
                initialPage = vm.homePage,
                onPageChange = { vm.homePage = it },
                remaining = remaining,
                nav = nav,
                history = history,
                onOpen = vm::open,
                onEdit = vm::edit,
                onDelete = vm::delete,
                onImage = { vm.onImage(it) },
                onError = { vm.messages.tryEmit(it) },
                onTyped = vm::submitTyped
            )
            is Screen.Scanning -> ScanningScreen(s.image, onCancel = { vm.back() })
            is Screen.Result -> key(s.saved.id) {
                ResultScreen(
                    saved = s.saved,
                    nav = nav,
                    settings = settings,
                    onExport = vm::export,
                    onEdit = { vm.edit(s.saved) },
                    onMessage = { vm.messages.tryEmit(it) },
                    onPillSeen = vm::markPillSeen
                )
            }
            is Screen.Edit -> key(s.saved.id) {
                TypeNotesScreen(
                    editing = s.saved,
                    onSave = { vm.saveEdit(s.saved, it) },
                    onExit = { vm.homePage = PAGE_HISTORY; vm.go(Screen.Home) }
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp))
    }

    vm.blurryImage?.let { img ->
        OculusDialog("Photo looks blurry", onDismiss = vm::dismissBlur, confirmText = null) {
            Text(
                "A blurry photo may waste one of your scans.",
                style = MaterialTheme.typography.bodyMedium, color = Lighter, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = vm::dismissBlur) { Text("Retake", color = Lighter) }
                TextButton(onClick = { vm.onImage(img, skipBlurCheck = true) }) { Text("Use anyway", color = Base) }
            }
        }
    }

    if (showHelp) GuideDialog("How Oculus works", HELP_ROWS, dark = true) { showHelp = false }

    if (showSettings) {
        SettingsDialog(
            settings = settings,
            onChange = vm::updateSettings,
            onClearHistory = vm::clearHistory,
            onDismiss = { showSettings = false }
        )
    }
}
