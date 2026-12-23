package com.example.oculus.data

import android.content.Context
import android.graphics.Bitmap
import com.example.oculus.model.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class SavedScore(val id: String, val createdAt: Long, val imagePath: String?, val score: Score)

class HistoryRepository(context: Context) {
    private val dir = File(context.filesDir, "scores").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<SavedScore>> = _items

    private fun load(): List<SavedScore> =
        dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { json.decodeFromString(SavedScore.serializer(), it.readText()) }.getOrNull() }
            .sortedByDescending { it.createdAt }

    suspend fun save(score: Score, image: Bitmap?): SavedScore = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val imagePath = image?.let { bmp ->
            val f = File(dir, "$id.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            f.absolutePath
        }
        val saved = SavedScore(id, System.currentTimeMillis(), imagePath, score)
        File(dir, "$id.json").writeText(json.encodeToString(SavedScore.serializer(), saved))
        _items.value = load()
        saved
    }

    suspend fun update(saved: SavedScore): SavedScore = withContext(Dispatchers.IO) {
        File(dir, "${saved.id}.json").writeText(json.encodeToString(SavedScore.serializer(), saved))
        _items.value = load()
        saved
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(dir, "$id.json").delete()
        File(dir, "$id.jpg").delete()
        _items.value = load()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        _items.value = emptyList()
    }
}
