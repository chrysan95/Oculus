package com.example.oculus.music

import com.example.oculus.model.Measure
import com.example.oculus.model.Note

object TypedNotesWriter {
    private val degreeTokens = arrayOf(
        "" to 1, "#" to 1, "" to 2, "b" to 3, "" to 3, "" to 4,
        "#" to 4, "" to 5, "#" to 5, "" to 6, "b" to 7, "" to 7
    )

    fun write(measures: List<Measure>, mode: TypedNotesParser.Mode, key: String, keyMode: String, refOctave: Int): String {
        val doMidi = (refOctave + 1) * 12 + PitchUtils.doSemitone(key, keyMode)
        return measures.joinToString(" | ") { m -> m.notes.joinToString(" ") { token(it, mode, doMidi) } }
    }

    private fun token(n: Note, mode: TypedNotesParser.Mode, doMidi: Int): String {
        val (suffix, dashes) = marks(n)
        val body = when {
            n.rest -> if (mode == TypedNotesParser.Mode.NUMBERS) "0" else "R"
            mode == TypedNotesParser.Mode.NUMBERS -> {
                val diff = PitchUtils.noteMidi(n) - doMidi
                val oct = Math.floorDiv(diff, 12)
                val (acc, deg) = degreeTokens[Math.floorMod(diff, 12)]
                acc + deg + if (oct > 0) "'".repeat(oct) else ",".repeat(-oct)
            }
            else -> n.pitch.uppercase() + when (n.accidental.lowercase()) {
                "sharp" -> "#"
                "flat" -> "b"
                else -> ""
            } + n.octave
        }
        return body + suffix + " -".repeat(dashes)
    }

    private fun marks(n: Note): Pair<String, Int> = when (n.duration.lowercase()) {
        "whole" -> "" to if (n.dotted) 5 else 3
        "half" -> "" to if (n.dotted) 2 else 1
        "eighth" -> (if (n.dotted) "_." else "_") to 0
        "sixteenth", "thirtysecond" -> (if (n.dotted) "__." else "__") to 0
        else -> (if (n.dotted) "." else "") to 0
    }
}
