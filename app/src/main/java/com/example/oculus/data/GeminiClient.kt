package com.example.oculus.data

import android.graphics.Bitmap
import android.util.Log
import com.example.oculus.model.ChordTone
import com.example.oculus.model.Measure
import com.example.oculus.model.Note
import com.example.oculus.model.PieceInfo
import com.example.oculus.model.Score
import com.example.oculus.model.Staff
import com.example.oculus.model.Term
import com.example.oculus.music.PitchUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds

/** What Gemini sends back: one short string per bar, e.g. "C4q E4e F#4e G4h". */
@Serializable
private data class CStaff(
    val hand: String = "single",
    val clef: String = "treble",
    val bars: List<String> = emptyList()
)

@Serializable
private data class CScore(
    val ok: Boolean = true,
    val src: String = "staff",
    val title: String = "",
    val composer: String = "",
    val known: Double = 0.0,
    val key: String = "C",
    val mode: String = "major",
    val sig: Int? = null, // sharps (+) or flats (-) printed at the start of the staff
    val time: String = "4/4",
    val bpm: Int = 100,
    val staves: List<CStaff> = emptyList(),
    val terms: List<List<String>> = emptyList()
)

/** Gemini stopped sending text (stuck), as opposed to just being slow. */
class StalledException(message: String) : Exception(message)

class GeminiClient {
    companion object {
        const val FIRST_CHUNK_MS = 150_000L          // thinking happens before the first text arrives (under Firebase's 180s cap)
        const val FALLBACK_FIRST_CHUNK_MS = 90_000L  // shorter wait for fallback models so total wait stays reasonable
        const val IDLE_MS = 30_000L                  // once text is flowing, a 30s silence means it's stuck
        // Tried in order if a model is overloaded (503), rate-limited (429), or stalls
        val MODELS = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.1-flash-lite")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    private fun getModel(modelName: String): GenerativeModel =
        modelCache.getOrPut(modelName) {
            Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    // Keep default temperature (1.0) for Gemini 3.x to prevent looping
                    responseMimeType = "application/json"
                    maxOutputTokens = 32768 // thinking counts toward this, so leave room
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                },
                systemInstruction = content { text(Prompts.SYSTEM) }
            )
        }

    suspend fun analyze(page: Bitmap): Score = coroutineScope {
        val startedAll = System.currentTimeMillis()
        val strips = withContext(Dispatchers.Default) {
            PageSplitter.split(page, maxStrips = 2)
        }
        Log.d("Oculus", "Scanning in ${strips.size} part(s) starting with${MODELS.first()}")

        if (strips.size == 1) {
            val score = readPart(
                bitmap = strips[0],
                instruction = "Read every bar in this sheet music (at most 24 bars per staff).",
                partLabel = "1/1"
            ).toScore()
            Log.d("Oculus", "Total scan: ${System.currentTimeMillis() - startedAll}ms")
            return@coroutineScope score
        }

        val results = strips.mapIndexed { i, strip ->
            async {
                runCatching {
                    val hint = if (i == 0) {
                        "This image is part 1 of ${strips.size} (top of page). Read every bar in it. If each system has two staves (piano grand staff), return BOTH staves (hand \"right\" treble AND hand \"left\" bass) with the exact same number of bars."
                    } else {
                        "This image is part ${i + 1} of${strips.size} of the same page, continuing below the previous part. Leave title \"\" and bpm 100. If each system has two staves (piano grand staff), return BOTH staves (hand \"right\" treble AND hand \"left\" bass) with the exact same number of bars—do NOT skip the left hand."
                    }
                    readPart(strip, hint, partLabel = "${i + 1}/${strips.size}")
                }
            }
        }.awaitAll()

        val ok = results.mapNotNull { it.getOrNull() }
        if (ok.isEmpty() || results[0].isFailure) {
            val firstFail = results.indexOfFirst { it.isFailure }
            Log.e("Oculus", "Part ${firstFail + 1}/${strips.size} failed", results[firstFail].exceptionOrNull())
            throw results[firstFail].exceptionOrNull()!!
        }
        if (ok.size < results.size) {
            Log.w("Oculus", "${results.size - ok.size} part(s) failed; showing the rest")
        }
        val merged = mergeParts(ok).toScore()
        Log.d("Oculus", "Total parallel scan (${strips.size} parts):${System.currentTimeMillis() - startedAll}ms")
        merged
    }

    private suspend fun readPart(
        bitmap: Bitmap,
        instruction: String,
        partLabel: String
    ): CScore = withContext(Dispatchers.IO) {
        val prompt = content {
            image(bitmap)
            text(instruction)
        }
        var lastError: Exception? = null
        for ((attempt, modelName) in MODELS.withIndex()) {
            val model = getModel(modelName)
            val started = System.currentTimeMillis()
            val lastChunk = AtomicLong(started)
            val gotFirst = AtomicBoolean(false)
            val firstLimit = if (attempt == 0) FIRST_CHUNK_MS else FALLBACK_FIRST_CHUNK_MS
            val raw = StringBuilder(2048)

            try {
                coroutineScope {
                    // Watchdog: fails the request only if no new text arrives for too long
                    val watchdog = launch {
                        while (isActive) {
                            delay(1000.milliseconds)
                            val limit = if (gotFirst.get()) IDLE_MS else firstLimit
                            if (System.currentTimeMillis() - lastChunk.get() > limit) {
                                throw StalledException(
                                    if (gotFirst.get()) "Gemini stopped sending text for ${IDLE_MS / 1000}s"
                                    else "Gemini didn't start answering within ${firstLimit / 1000}s"
                                )
                            }
                        }
                    }
                    try {
                        model.generateContentStream(prompt).collect { chunk ->
                            if (gotFirst.compareAndSet(false, true)) {
                                Log.d(
                                    "Oculus",
                                    "Gemini [$partLabel|$modelName]: first chunk after${System.currentTimeMillis() - started}ms"
                                )
                            }
                            lastChunk.set(System.currentTimeMillis())
                            raw.append(chunk.text.orEmpty())
                        }
                    } finally {
                        watchdog.cancel()
                    }
                }

                Log.d(
                    "Oculus",
                    "Gemini [$partLabel/vert{}$modelName]: done in ${System.currentTimeMillis() - started}ms,${raw.length} chars"
                )
                val clean = extractJson(raw.toString())
                if (clean.isEmpty()) error("Empty response")
                val decoded = json.decodeFromString(CScore.serializer(), clean)
                Log.d(
                    "Oculus",
                    "Gemini [$partLabel|$modelName] parsed: staves=${decoded.staves.map { "${it.hand}:${it.bars.size}" }}"
                )
                return@withContext decoded
            } catch (e: StalledException) {
                Log.w("Oculus", "Gemini [$partLabel/vert{}$modelName] stalled after ${System.currentTimeMillis() - started}ms:${e.message}")
                lastError = e
            } catch (e: ServerException) {
                Log.w("Oculus", "Gemini [$partLabel/vert{}$modelName] overloaded after ${System.currentTimeMillis() - started}ms:${e.message}")
                lastError = e
                delay(1500L.milliseconds)
            } catch (e: QuotaExceededException) {
                Log.w("Oculus", "Gemini [$partLabel/vert{}$modelName] quota hit after ${System.currentTimeMillis() - started}ms:${e.message}")
                lastError = e
                delay(1000L.milliseconds)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    "Oculus",
                    "Gemini [$partLabel / $modelName] error after ${System.currentTimeMillis() - started}ms: ${e::class.simpleName}: ${e.message}",
                    e
                )
                throw e
            }
        }
        throw lastError ?: error("All Gemini models failed")
    }

    private fun extractJson(raw: String): String {
        val clean = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        return if (start >= 0 && end > start) clean.substring(start, end + 1) else clean
    }

    private fun mergeParts(parts: List<CScore>): CScore {
        val head = parts.firstOrNull { it.ok } ?: parts.first()
        val twoHands = parts.any { it.staves.size >= 2 }
        val order = if (twoHands) listOf("right", "left") else listOf("single")
        val bars = order.associateWith { mutableListOf<String>() }
        val clefs = mutableMapOf<String, String>()

        parts.forEach { p ->
            val usedHands = mutableSetOf<String>()
            p.staves.take(2).forEachIndexed { i, st ->
                val preferred = when {
                    !twoHands -> "single"
                    st.hand == "right" || st.hand == "left" -> st.hand
                    i == 0 -> "right"
                    else -> "left"
                }
                val hand = if (preferred !in usedHands) preferred else order.first { it !in usedHands }
                usedHands += hand
                bars.getValue(hand).addAll(st.bars)
                clefs.putIfAbsent(hand, st.clef)
            }
            val longest = bars.values.maxOf { it.size }
            bars.values.forEach { list -> while (list.size < longest) list += "" }
        }

        return head.copy(
            ok = true,
            title = parts.firstOrNull { it.title.isNotBlank() }?.title ?: "",
            composer = parts.firstOrNull { it.composer.isNotBlank() }?.composer ?: "",
            known = parts.maxOf { it.known },
            staves = order.map {
                CStaff(it, clefs[it] ?: if (it == "left") "bass" else "treble", bars.getValue(it))
            },
            terms = parts.flatMap { it.terms }.distinctBy { it.firstOrNull()?.lowercase() }.take(10)
        )
    }
}

// ---- compact format -> the app's Score ----

private val tokRe = Regex("""^(?:r|([A-Ga-g])([#bn]?)(\d))([whqest])(\.?)((?:\+[A-Ga-g][#bn]?\d)*)(~?)$""")
private val chordRe = Regex("""\+([A-Ga-g])([#bn]?)(\d)""")

private val MAJOR_BY_SIG = listOf("Cb", "Gb", "Db", "Ab", "Eb", "Bb", "F", "C", "G", "D", "A", "E", "B", "F#", "C#")
private val MINOR_BY_SIG = listOf("Ab", "Eb", "Bb", "F", "C", "G", "D", "A", "E", "B", "F#", "C#", "G#", "D#", "A#")

private fun accName(a: String) = when (a) {
    "#" -> "sharp"
    "b" -> "flat"
    else -> "natural"
}

private fun durName(d: String) = when (d) {
    "w" -> "whole"
    "h" -> "half"
    "e" -> "eighth"
    "s" -> "sixteenth"
    "t" -> "thirtysecond"
    else -> "quarter"
}

private fun parseBar(bar: String): Measure {
    val b = bar.trim()
    val unsure = b.startsWith("?")
    val notes = b.removePrefix("?").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.mapNotNull { tok ->
        val m = tokRe.matchEntire(tok) ?: return@mapNotNull null
        val (letter, acc, oct, dur, dot, chord, tie) = m.destructured
        if (letter.isEmpty()) {
            Note(rest = true, duration = durName(dur), dotted = dot.isNotEmpty())
        } else {
            Note(
                pitch = letter.uppercase(),
                accidental = accName(acc),
                octave = oct.toInt(),
                duration = durName(dur),
                dotted = dot.isNotEmpty(),
                tie = tie.isNotEmpty(),
                chordWith = chordRe.findAll(chord).map { c ->
                    ChordTone(c.groupValues[1].uppercase(), accName(c.groupValues[2]), c.groupValues[3].toInt())
                }.toList()
            )
        }
    }
    return Measure(notes, if (unsure) 0.5 else 1.0)
}

private fun CScore.toScore(): Score = Score(
    isSheetMusic = ok && staves.isNotEmpty(),
    sourceNotation = src,
    piece = PieceInfo(title.ifBlank { "Unknown piece" }, composer, known),
    key = sig?.coerceIn(-7, 7)?.let { s ->
        if (PitchUtils.isMinor(mode)) MINOR_BY_SIG[s + 7] else MAJOR_BY_SIG[s + 7]
    } ?: key.ifBlank { "C" },
    mode = mode,
    timeSignature = time,
    tempoBpm = bpm.coerceIn(30, 260),
    staves = staves.take(2).map { st -> Staff(st.hand, st.clef, st.bars.map(::parseBar)) },
    terms = terms.mapNotNull { if (it.size >= 2) Term(it[0], it[1]) else null }.take(10)
)

object Prompts {
    val SYSTEM = """
Think silently and answer directly.
You read photos of sheet music (staff notation or numbered/jianpu notation) for a beginner app.
Answer with ONLY this compact JSON, no spaces or line breaks:
{"ok":true,"src":"staff","title":"","composer":"","known":0,"key":"C","mode":"major","sig":0,"time":"4/4","bpm":100,"staves":[{"hand":"right","clef":"treble","bars":["C4q C4q G4q G4q","A4q A4q G4h"]}],"terms":[["Allegro","fast and lively"]]}

Note tokens, separated by spaces, one string per bar:
- pitch letter + accidental + octave + length + optional dot. Middle C = C4.
- accidental: # sharp, b flat, nothing = natural. Write the pitch as it SOUNDS (apply the key signature: in G major an F is F#).
- length: w whole, h half, q quarter, e eighth, s sixteenth, t thirty-second. "." = dotted (D5q.).
- rest: r + length (rq, re, rh.).
- chord: top note first, then +other notes, same length (E5q+C5+G4).
- start a bar with ? if you are unsure about it.
- tie: add ~ at the end when the note is tied (curved line) to the next note of the same pitch, also across a bar line (G4h~ | G4q).

Rules:
- No music in the image: {"ok":false}.
- sig: count the sharps (+) or flats (-) printed in the key signature at the start of the staff; 0 if there are none. Copy what is printed; do not work it out from the melody. mode: "minor" if the piece sounds minor.
- title / composer: copy them if printed on the page. known = 0-1, how sure you are of the title. If nothing is printed but you instantly recognise a famous melody, name it with known at most 0.6. Do not spend time on this.
- Piano: treble staff = hand "right", bass staff = hand "left" with clef "bass". One melody line = one staff, hand "single". At most 2 staves. Always include BOTH hands for piano grand-staff systems—never omit the left hand.
- Read the bars in order, top to bottom. Write what you see; do not re-check the counting.
- If this image is only part of a page and has no title or tempo, leave title "" and bpm 100.
- Jianpu: "1=G" means do = G; convert the numbers to real pitches.
- bpm: from the marking, else a typical tempo for the tempo word, else 100.
- terms: up to 6 musical words or symbols on the page (tempo words, dynamics, repeats, fermata, pedal...), each explained in one short sentence for a beginner.
""".trimIndent()
}