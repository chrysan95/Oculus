package com.example.oculus.music

import com.example.oculus.model.Measure
import com.example.oculus.model.Score
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

object AbcConverter {
    const val MEASURES_PER_LINE = 4

    fun convert(score: Score, hands: Set<String> = setOf("right", "left", "single"), tempo: Int = score.tempoBpm): String =
        convertWithMap(score, hands, tempo).first

    /**
     * Returns the ABC text plus a map from each note's character position in that text to "voice:measure:note".
     * abcjs reports these positions while playing, so the 123 / ABC views can light up the exact note.
     */
    fun convertWithMap(
        score: Score,
        hands: Set<String> = setOf("right", "left", "single"),
        tempo: Int = score.tempoBpm
    ): Pair<String, Map<Int, String>> {
        val staves = score.staves.filter { it.hand in hands }.ifEmpty { score.staves }
        val fifths = PitchUtils.fifths(score.key, score.mode)
        val keyName = PitchUtils.normKey(score.key) + if (PitchUtils.isMinor(score.mode)) "m" else ""
        val map = HashMap<Int, String>()
        val sb = StringBuilder()
        sb.appendLine("X:1")
        sb.appendLine("T:${score.piece.title.replace("\n", " ")}")
        if (score.piece.composer.isNotBlank()) sb.appendLine("C:${score.piece.composer.replace("\n", " ")}")
        sb.appendLine("M:${score.timeSignature}")
        sb.appendLine("L:1/16")
        sb.appendLine("Q:1/4=$tempo")
        if (staves.size == 2) sb.appendLine("%%staves {1 2}")
        sb.appendLine("K:$keyName")
        staves.forEachIndexed { i, st ->
            val clef = if (st.clef == "bass" || st.hand == "left") "bass" else "treble"
            sb.appendLine("V:${i + 1} clef=$clef")
        }
        val total = staves.maxOfOrNull { it.measures.size } ?: 0
        for (start in 0 until total step MEASURES_PER_LINE) {
            staves.forEachIndexed { vi, st ->
                sb.append("[V:${vi + 1}] ")
                for (m in start until min(start + MEASURES_PER_LINE, total)) {
                    appendMeasure(sb, map, vi, m, st.measures.getOrNull(m), fifths, score.timeSignature)
                    sb.append(if (m == total - 1) " |]" else " | ")
                }
                sb.appendLine()
            }
        }
        return sb.toString() to map
    }

    private fun appendMeasure(
        sb: StringBuilder, map: MutableMap<Int, String>,
        vi: Int, mi: Int, m: Measure?, fifths: Int, ts: String
    ) {
        if (m == null || m.notes.isEmpty()) {
            sb.append("z${len(PitchUtils.measureBeats(ts))}")
            return
        }
        val state = mutableMapOf<String, Int>()
        val group = groupBeats(ts)
        var pos = 0.0
        var prevShort = false

        m.notes.forEachIndexed { k, n ->
            val beats = PitchUtils.beats(n)
            val short = beats < 1.0 && !n.rest
            val onBeat = abs(pos / group - round(pos / group)) < 1e-6
            // No space between adjacent short notes in the same beat so abcjs beams them
            if (k > 0 && !(short && prevShort && !onBeat)) sb.append(' ')
            map[sb.length] = "$vi:$mi:$k"
            val l = len(beats)
            if (n.rest) {
                sb.append("z$l")
            } else {
                val tones = listOf(Triple(n.pitch, n.accidental, n.octave)) +
                        n.chordWith.map { Triple(it.pitch, it.accidental, it.octave) }
                val body = tones.joinToString("") { (p, a, o) ->
                    pitch(p.firstOrNull()?.uppercaseChar() ?: 'C', PitchUtils.accOffset(a), o, fifths, state)
                }
                sb.append(if (tones.size > 1) "[$body]$l" else "$body$l")
                if (n.tie) sb.append('-')
            }
            pos += beats
            prevShort = short
        }
    }

    /** Beam groups: a quarter note in x/4 and x/2, a dotted quarter in 6/8, 9/8, 12/8. */
    private fun groupBeats(ts: String): Double {
        val p = ts.split("/")
        val n = p.getOrNull(0)?.trim()?.toIntOrNull() ?: 4
        val d = p.getOrNull(1)?.trim()?.toIntOrNull() ?: 4
        return if (d == 8 && n % 3 == 0) 1.5 else 1.0
    }

    private fun pitch(letter: Char, acc: Int, octave: Int, fifths: Int, state: MutableMap<String, Int>): String {
        val k = "$letter$octave"
        val current = state[k] ?: PitchUtils.keyAccidental(letter, fifths)
        val mark = if (acc == current) "" else when (acc) {
            1 -> "^"
            -1 -> "_"
            2 -> "^^"
            -2 -> "__"
            else -> "="
        }
        state[k] = acc
        val name = if (octave >= 5) letter.lowercaseChar() + "'".repeat(octave - 5)
        else letter + ",".repeat(max(0, 4 - octave))
        return mark + name
    }

    private fun len(beats: Double): String {
        val sixteenths = beats * 4
        return if (sixteenths == floor(sixteenths)) {
            val i = sixteenths.toInt()
            if (i == 1) "" else "$i"
        } else "${(sixteenths * 2).toInt()}/2"
    }
}