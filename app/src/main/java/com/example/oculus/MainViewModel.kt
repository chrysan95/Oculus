package com.example.oculus

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.oculus.data.AppSettings
import com.example.oculus.data.ExportFormat
import com.example.oculus.data.ExportUtils
import com.example.oculus.data.GeminiClient
import com.example.oculus.data.HistoryRepository
import com.example.oculus.data.ImageUtils
import com.example.oculus.data.SavedScore
import com.example.oculus.data.ScanQuota
import com.example.oculus.data.SettingsRepository
import com.example.oculus.model.Score
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log
import kotlin.time.Duration.Companion.milliseconds

sealed interface Screen {
    data object Splash : Screen
    data object Home : Screen
    data class Scanning(val image: Bitmap) : Screen
    data class Result(val saved: SavedScore) : Screen
    data class Edit(val saved: SavedScore) : Screen
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val gemini = GeminiClient()
    private val quota = ScanQuota(app)
    private val settingsRepo = SettingsRepository(app)
    val history = HistoryRepository(app)

    var screen by mutableStateOf<Screen>(Screen.Splash)
        private set
    var homePage by mutableIntStateOf(1)
    var blurryImage by mutableStateOf<Bitmap?>(null)
        private set

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val remaining = quota.remaining.stateIn(viewModelScope, SharingStarted.Eagerly, ScanQuota.MAX)
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            delay(1500.milliseconds)
            if (screen == Screen.Splash) screen = Screen.Home
        }
    }

    fun onImage(raw: Bitmap, skipBlurCheck: Boolean = false) {
        viewModelScope.launch {
            val page = withContext(Dispatchers.Default) { ImageUtils.downscale(raw, 2400) }
            val img = withContext(Dispatchers.Default) { ImageUtils.downscale(page) }
            if (!skipBlurCheck && settings.value.blurCheck) {
                val sharp = withContext(Dispatchers.Default) { ImageUtils.sharpness(img) }
                if (sharp < ImageUtils.BLUR_THRESHOLD) {
                    blurryImage = page
                    return@launch
                }
            }
            blurryImage = null
            analyze(img, page)
        }
    }

    fun dismissBlur() { blurryImage = null }

    private fun analyze(img: Bitmap, page: Bitmap) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            if (!quota.tryConsume()) {
                messages.tryEmit("Daily limit reached (${ScanQuota.MAX} scans). Try again tomorrow.")
                return@launch
            }
//            COMMENT IF BLOCK ABOVE FOR TESTING
            screen = Screen.Scanning(img)
            try {
                val score = gemini.analyze(page)
                if (!score.isSheetMusic || score.staves.isEmpty()) {
                    quota.refund()
                    messages.tryEmit("No sheet music found. Try a clearer photo.")
                    screen = Screen.Home
                    return@launch
                }
                screen = Screen.Result(history.save(score, img))
            } catch (e: CancellationException) {
                withContext(NonCancellable) { quota.refund() }
                throw e
            } catch (e: Exception) {
                Log.e("Oculus", "Scan failed", e)   // full error in Logcat
                quota.refund()
                val msg = e.message.orEmpty()
                messages.tryEmit(
                    when {
                        e is com.example.oculus.data.StalledException ->
                            "Gemini stopped responding. Your scan wasn't used, so try again (fitting fewer lines in the frame helps)."
                        "503" in msg || "overloaded" in msg.lowercase() || "UNAVAILABLE" in msg ->
                            "Gemini is busy right now. Your scan wasn't used, so try again in a minute."
                        "429" in msg || "quota" in msg.lowercase() ->
                            "Gemini's free limit was reached. Try again later."
                        "App Check" in msg || "403" in msg || "PERMISSION_DENIED" in msg ->
                            "This device isn't allowed yet. Add the App Check debug token in the Firebase console."
                        "allocated time" in msg || "timed out" in msg.lowercase() || "timeout" in msg.lowercase() ->
                            "That took too long. Fit 1–2 lines of music in the frame and try again (your scan wasn't used)."
                        e is kotlinx.serialization.SerializationException ->
                            "Couldn't read Gemini's answer. Try fitting fewer bars in the frame."
                        else -> "Couldn't read that: ${msg.take(120)}"
                    }
                )
                screen = Screen.Home
            }
        }
    }

    fun submitTyped(score: Score) {
        viewModelScope.launch { screen = Screen.Result(history.save(score, null)) }
    }

    fun open(saved: SavedScore) { screen = Screen.Result(saved) }

    fun edit(saved: SavedScore) { screen = Screen.Edit(saved) }

    fun saveEdit(saved: SavedScore, score: Score) {
        viewModelScope.launch {
            val updated = history.update(saved.copy(score = score))
            messages.tryEmit("Saved")
            screen = Screen.Result(updated)
        }
    }

    fun delete(saved: SavedScore) {
        viewModelScope.launch { history.delete(saved.id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            history.clear()
            messages.tryEmit("History cleared")
        }
    }

    fun updateSettings(s: AppSettings) {
        viewModelScope.launch { settingsRepo.save(s) }
    }

    fun markPillSeen() {
        viewModelScope.launch { settingsRepo.save(settings.value.copy(seenPillHint = true)) }
    }

    fun go(s: Screen) { screen = s }

    fun back() {
        when (screen) {
            is Screen.Scanning -> { scanJob?.cancel(); homePage = 1; screen = Screen.Home }
            is Screen.Edit -> { homePage = 0; screen = Screen.Home }
            is Screen.Result -> { homePage = 1; screen = Screen.Home }
            Screen.Home, Screen.Splash -> Unit
        }
    }

    fun export(format: ExportFormat, data: ByteArray, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val bytes = if (format == ExportFormat.PDF) ExportUtils.pngToPdf(data) else data
                val resolver = getApplication<Application>().contentResolver
                val name = title.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "Oculus" } + "." + format.ext
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, format.mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Oculus")
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("write failed")
                name
            }
            messages.tryEmit(result.fold({ "Saved to Downloads/Oculus/$it" }, { "Couldn't save ${format.label}" }))
        }
    }
}
