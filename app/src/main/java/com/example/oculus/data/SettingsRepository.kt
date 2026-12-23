package com.example.oculus.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(
    val metronome: Boolean = false,
    val autoScroll: Boolean = true,
    val autoHidePill: Boolean = true,
    val blurCheck: Boolean = true,
    val defaultView: String = "STAFF",
    val seenPillHint: Boolean = false
)

private val Context.settingsStore by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private val metro = booleanPreferencesKey("metronome")
    private val scroll = booleanPreferencesKey("auto_scroll")
    private val hide = booleanPreferencesKey("auto_hide_pill")
    private val blur = booleanPreferencesKey("blur_check")
    private val view = stringPreferencesKey("default_view")
    private val pillHint = booleanPreferencesKey("seen_pill_hint")

    val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            metronome = p[metro] ?: false,
            autoScroll = p[scroll] ?: true,
            autoHidePill = p[hide] ?: true,
            blurCheck = p[blur] ?: true,
            defaultView = p[view] ?: "STAFF",
            seenPillHint = p[pillHint] ?: false
        )
    }

    suspend fun save(s: AppSettings) {
        context.settingsStore.edit { p ->
            p[metro] = s.metronome
            p[scroll] = s.autoScroll
            p[hide] = s.autoHidePill
            p[blur] = s.blurCheck
            p[view] = s.defaultView
            p[pillHint] = s.seenPillHint
        }
    }
}
