package com.example.oculus.music

import com.example.oculus.model.Note
import kotlin.math.abs

object PitchUtils {
    private val letterSemis = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
    private const val SHARP_ORDER = "FCGDAEB"
    private const val FLAT_ORDER = "BEADGCF"
    private val majorFifths = mapOf(
        "C" to 0, "G" to 1, "D" to 2, "A" to 3, "E" to 4, "B" to 5, "F#" to 6, "C#" to 7,
        "F" to -1, "Bb" to -2, "Eb" to -3, "Ab" to -4, "Db" to -5, "Gb" to -6, "Cb" to -7
    )
    private val minorFifths = mapOf(
        "A" to 0, "E" to 1, "B" to 2, "F#" to 3, "C#" to 4, "G#" to 5, "D#" to 6, "A#" to 7,
        "D" to -1, "G" to -2, "C" to -3, "F" to -4, "Bb" to -5, "Eb" to -6, "Ab" to -7
    )

    fun isMinor(mode: String) = mode.startsWith("min", ignoreCase = true)

    fun normKey(key: String): String {
        val k = key.trim().replace("♯", "#").replace("♭", "b")
        return if (k.isEmpty()) "C" else k[0].uppercaseChar() + k.substring(1)
    }

    fun fifths(key: String, mode: String): Int =
        (if (isMinor(mode)) minorFifths else majorFifths)[normKey(key)] ?: 0

    fun keyAccidental(letter: Char, fifths: Int): Int = when {
        fifths > 0 && SHARP_ORDER.take(fifths).contains(letter) -> 1
        fifths < 0 && FLAT_ORDER.take(-fifths).contains(letter) -> -1
        else -> 0
    }

    fun accOffset(acc: String): Int = when (acc.lowercase()) {
        "sharp" -> 1
        "flat" -> -1
        "doublesharp" -> 2
        "doubleflat" -> -2
        else -> 0
    }

    fun midi(letter: Char, acc: Int, octave: Int): Int =
        (octave + 1) * 12 + (letterSemis[letter.uppercaseChar()] ?: 0) + acc

    fun noteMidi(n: Note): Int = midi(n.pitch.firstOrNull() ?: 'C', accOffset(n.accidental), n.octave)

    /** Pitch class of "1" (do). Minor keys use their relative major's do. */
    fun doSemitone(key: String, mode: String): Int {
        val k = normKey(key)
        var s = (letterSemis[k[0]] ?: 0) + when {
            k.contains('#') -> 1
            k.length > 1 && k[1] == 'b' -> -1
            else -> 0
        }
        if (isMinor(mode)) s += 3
        return Math.floorMod(s, 12)
    }

    fun beats(n: Note): Double {
        val b = when (n.duration.lowercase()) {
            "whole" -> 4.0
            "half" -> 2.0
            "eighth" -> 0.5
            "sixteenth" -> 0.25
            "thirtysecond" -> 0.125
            else -> 1.0
        }
        return if (n.dotted) b * 1.5 else b
    }

    fun fromBeats(b: Double): Pair<String, Boolean> = listOf(
        4.0 to ("whole" to false), 3.0 to ("half" to true), 2.0 to ("half" to false),
        1.5 to ("quarter" to true), 1.0 to ("quarter" to false), 0.75 to ("eighth" to true),
        0.5 to ("eighth" to false), 0.25 to ("sixteenth" to false)
    ).minBy { abs(it.first - b) }.second

    fun measureBeats(ts: String): Double {
        val p = ts.split("/")
        val n = p.getOrNull(0)?.trim()?.toIntOrNull() ?: 4
        val d = p.getOrNull(1)?.trim()?.toIntOrNull() ?: 4
        return n * 4.0 / d
    }
}