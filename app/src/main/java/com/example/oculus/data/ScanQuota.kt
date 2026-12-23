package com.example.oculus.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.quotaStore by preferencesDataStore("quota")

class ScanQuota(private val context: Context) {
    companion object {
        const val MAX = 3
        private val DAY = stringPreferencesKey("day")
        private val USED = intPreferencesKey("used")
    }

    private fun today() = LocalDate.now().toString()

    val remaining: Flow<Int> = context.quotaStore.data.map { p ->
        if (p[DAY] == today()) MAX - (p[USED] ?: 0) else MAX
    }

    suspend fun tryConsume(): Boolean {
        var ok = false
        context.quotaStore.edit { p ->
            val used = if (p[DAY] == today()) p[USED] ?: 0 else 0
            if (used < MAX) {
                p[DAY] = today()
                p[USED] = used + 1
                ok = true
            }
        }
        return ok
    }

    suspend fun refund() {
        context.quotaStore.edit { p ->
            if (p[DAY] == today()) p[USED] = maxOf(0, (p[USED] ?: 0) - 1)
        }
    }
}