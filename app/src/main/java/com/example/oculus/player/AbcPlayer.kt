package com.example.oculus.player

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

class AbcPlayer {
    var webView: WebView? = null
    var onMidi: ((ByteArray) -> Unit)? = null
    var onPng: ((ByteArray) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    val isPlaying = MutableStateFlow(false)
    val currentMeasure = MutableStateFlow(-1)
    /** "voice:measure:note" keys of the notes sounding right now. */
    val currentNotes = MutableStateFlow<Set<String>>(emptySet())
    private var charMap: Map<Int, String> = emptyMap()
    /** Playback position in ms (-1 = stopped); drives the per-note highlight in 123 / ABC. */
    val currentMs = MutableStateFlow(-1.0)

    private var ready = false
    private var pendingAbc: String? = null
    private val main = Handler(Looper.getMainLooper())

    inner class Bridge {
        @JavascriptInterface
        fun onReady() {
            main.post {
                ready = true
                pendingAbc?.let { render(it) }
            }
        }

        @JavascriptInterface
        fun onStarted() { isPlaying.value = true }

        @JavascriptInterface
        fun onMeasure(i: Int) { currentMeasure.value = i }

        @JavascriptInterface
        fun onChars(csv: String) {
            currentNotes.value = csv.split(',').mapNotNull { it.trim().toIntOrNull()?.let { p -> charMap[p] } }.toSet()
        }

        @JavascriptInterface
        fun onTime(ms: Double) { currentMs.value = ms }

        @JavascriptInterface
        fun onEnded() {
            isPlaying.value = false
            currentMeasure.value = -1
            currentNotes.value = emptySet()
            currentMs.value = -1.0
        }

        @JavascriptInterface
        fun onError(msg: String) {
            isPlaying.value = false
            main.post { onError?.invoke(msg) }
        }

        @JavascriptInterface
        fun onMidi(b64: String) {
            main.post { onMidi?.invoke(Base64.decode(b64, Base64.DEFAULT)) }
        }

        @JavascriptInterface
        fun onPng(b64: String) {
            main.post { onPng?.invoke(Base64.decode(b64, Base64.DEFAULT)) }
        }
    }

    fun render(abc: String, map: Map<Int, String> = emptyMap()) {
        pendingAbc = abc
        charMap = map
        if (!ready) return
        isPlaying.value = false
        currentMeasure.value = -1
        currentNotes.value = emptySet()
        currentMs.value = -1.0
        js("renderAbc(${JSONObject.quote(abc)})")
    }

    fun toggle(metronome: Boolean, beats: Int, autoScroll: Boolean) {
        if (isPlaying.value) {
            js("pauseMusic()")
            isPlaying.value = false
        } else {
            js("playMusic($metronome, $beats, $autoScroll)")
        }
    }

    fun exportMidi() = js("exportMidi()")
    fun exportPng() = js("exportPng()")

    fun release() {
        js("stopMusic()")
        webView?.destroy()
        webView = null
        ready = false
    }

    private fun js(code: String) {
        webView?.evaluateJavascript(code, null)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AbcWebView(player: AbcPlayer, modifier: Modifier = Modifier) {
    AndroidView(modifier = modifier, factory = { ctx ->
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
            .build()
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            setBackgroundColor(android.graphics.Color.WHITE)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    loader.shouldInterceptRequest(request.url)
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    Log.d("OculusWeb", "${m.message()} (line ${m.lineNumber()})")
                    return true
                }
            }
            addJavascriptInterface(player.Bridge(), "Android")
            player.webView = this
            loadUrl("https://appassets.androidplatform.net/assets/abc/player.html")
        }
    })
}
