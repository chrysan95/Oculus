package com.example.oculus.music

import com.example.oculus.model.Measure
import com.example.oculus.model.Note
import com.example.oculus.model.PieceInfo
import com.example.oculus.model.Score
import com.example.oculus.model.Staff

object TypedNotesParser {
    enum class Mode { NUMBERS, LETTERS }

    private val numRe = Regex("""^([#b]?)([0-7])([',]*)(_{0,2})(\.?)$""")
    private val letRe = Regex("""^([A-Ga-gRr])([#b]?)(\d?)(_{0,2})(\.?)$""")
    private val majorScale = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val sharpNames = listOf("C" to 0, "C" to 1, "D" to 0, "D" to 1, "E" to 0, "F" to 0, "F" to 1, "G" to 0, "G" to 1, "A" to 0, "A" to 1, "B" to 0)
    private val flatNames = listOf("C" to 0, "D" to -1, "D" to 0, "E" to -1, "E" to 0, "F" to 0, "G" to -1, "G" to 0, "A" to -1, "A" to 0, "B" to -1, "B" to 0)

    private class Raw(val midi: Int?, var beats: Double, val preferFlat: Boolean)

    fun parse(text: String, mode: Mode, key: String, timeSignature: String, tempo: Int, title: String, composer: String = ""): Score {
        val measures = parseMeasures(text, mode, key, "major", timeSignature, 4)
        val pitched = measures.flatMap { it.notes }.filter { !it.rest }.map { PitchUtils.noteMidi(it) }
        val clef = if (pitched.isNotEmpty() && pitched.average() < 57) "bass" else "treble"
        return Score(
            sourceNotation = "typed",
            piece = PieceInfo(title.ifBlank { "My melody" }, composer, 1.0),
            key = key,
            mode = "major",
            timeSignature = timeSignature,
            tempoBpm = tempo,
            staves = listOf(Staff("single", clef, measures))
        )
    }

    fun parseMeasures(text: String, mode: Mode, key: String, keyMode: String, timeSignature: String, refOctave: Int): List<Measure> {
        val fifths = PitchUtils.fifths(key, keyMode)
        val doMidi = (refOctave + 1) * 12 + PitchUtils.doSemitone(key, keyMode)
        val raws = mutableListOf<Raw>()

        val tokens = text.replace("|", " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        for (tok in tokens) {
            if (tok.all { it == '-' }) {
                val last = raws.lastOrNull() ?: throw IllegalArgumentException("\"-\" needs a note before it")
                last.beats += tok.length
                continue
            }
            if (mode == Mode.NUMBERS) {
                val m = numRe.matchEntire(tok) ?: throw IllegalArgumentException("Can't read \"$tok\"")
                val (acc, deg, oct, und, dot) = m.destructured
                val beats = baseBeats(und, dot)
                if (deg == "0") { raws += Raw(null, beats, false); continue }
                val accOff = when (acc) { "#" -> 1; "b" -> -1; else -> 0 }
                val octOff = oct.count { it == '\'' } - oct.count { it == ',' }
                raws += Raw(doMidi + majorScale[deg.toInt() - 1] + accOff + 12 * octOff, beats, acc == "b" || (acc.isEmpty() && fifths < 0))
            } else {
                val m = letRe.matchEntire(tok) ?: throw IllegalArgumentException("Can't read \"$tok\"")
                val (l, acc, oct, und, dot) = m.destructured
                val beats = baseBeats(und, dot)
                if (l.equals("R", ignoreCase = true)) { raws += Raw(null, beats, false); continue }
                val accOff = when (acc) { "#" -> 1; "b" -> -1; else -> 0 }
                raws += Raw(PitchUtils.midi(l[0].uppercaseChar(), accOff, oct.toIntOrNull() ?: 4), beats, acc == "b" || (acc.isEmpty() && fifths < 0))
            }
        }
        if (raws.isEmpty()) throw IllegalArgumentException("Type some notes first")

        val perMeasure = PitchUtils.measureBeats(timeSignature)
        val measures = mutableListOf<Measure>()
        var cur = mutableListOf<Note>()
        var filled = 0.0
        for (r in raws) {
            val (dur, dotted) = PitchUtils.fromBeats(r.beats)
            cur += if (r.midi == null) Note(rest = true, duration = dur, dotted = dotted) else toNote(r.midi, r.preferFlat, dur, dotted)
            filled += r.beats
            if (filled >= perMeasure - 1e-6) {
                measures += Measure(cur)
                cur = mutableListOf()
                filled = 0.0
            }
        }
        if (cur.isNotEmpty()) measures += Measure(cur)
        return measures
    }

    private fun toNote(midi: Int, preferFlat: Boolean, dur: String, dotted: Boolean): Note {
        val (letter, acc) = (if (preferFlat) flatNames else sharpNames)[Math.floorMod(midi, 12)]
        val octave = Math.floorDiv(midi - acc, 12) - 1
        val accName = when (acc) { 1 -> "sharp"; -1 -> "flat"; else -> "natural" }
        return Note(pitch = letter, accidental = accName, octave = octave, duration = dur, dotted = dotted)
    }

    private fun baseBeats(und: String, dot: String): Double {
        var b = when (und.length) { 1 -> 0.5; 2 -> 0.25; else -> 1.0 }
        if (dot.isNotEmpty()) b *= 1.5
        return b
    }
}
