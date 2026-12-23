package com.example.oculus.music

import com.example.oculus.model.Note
import com.example.oculus.model.Score
import kotlin.math.roundToInt

object MusicXmlConverter {
    private const val DIV = 8 // divisions per quarter note

    fun convert(score: Score): String {
        val staves = score.staves
        val fifths = PitchUtils.fifths(score.key, score.mode)
        val ts = score.timeSignature.split("/")
        val beats = ts.getOrNull(0)?.trim() ?: "4"
        val beatType = ts.getOrNull(1)?.trim() ?: "4"
        val measureDur = (PitchUtils.measureBeats(score.timeSignature) * DIV).roundToInt()
        val total = staves.maxOfOrNull { it.measures.size } ?: 0
        val multi = staves.size > 1
        // Tracked per staff across measures so ties over bar lines export properly
        val tieOpen = BooleanArray(staves.size)

        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n")
        sb.append("<!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" \"http://www.musicxml.org/dtds/partwise.dtd\">\n")
        sb.append("<score-partwise version=\"4.0\">\n")
        sb.append("<work><work-title>${esc(score.piece.title)}</work-title></work>\n")
        if (score.piece.composer.isNotBlank()) {
            sb.append("<identification><creator type=\"composer\">${esc(score.piece.composer)}</creator></identification>\n")
        }
        sb.append("<part-list><score-part id=\"P1\"><part-name>Music</part-name></score-part></part-list>\n")
        sb.append("<part id=\"P1\">\n")

        for (m in 0 until total) {
            sb.append("<measure number=\"${m + 1}\">\n")
            if (m == 0) {
                sb.append("<attributes><divisions>$DIV</divisions>")
                sb.append("<key><fifths>$fifths</fifths><mode>${if (PitchUtils.isMinor(score.mode)) "minor" else "major"}</mode></key>")
                sb.append("<time><beats>$beats</beats><beat-type>$beatType</beat-type></time>")
                if (multi) sb.append("<staves>${staves.size}</staves>")
                staves.forEachIndexed { i, st ->
                    val bass = st.clef == "bass" || st.hand == "left"
                    sb.append("<clef number=\"${i + 1}\"><sign>${if (bass) "F" else "G"}</sign><line>${if (bass) 4 else 2}</line></clef>")
                }
                sb.append("</attributes>\n")
                sb.append("<direction placement=\"above\"><direction-type><metronome><beat-unit>quarter</beat-unit>")
                sb.append("<per-minute>${score.tempoBpm}</per-minute></metronome></direction-type><sound tempo=\"${score.tempoBpm}\"/></direction>\n")
            }
            var prevUsed = 0
            staves.forEachIndexed { i, st ->
                val staff = i + 1
                if (i > 0) sb.append("<backup><duration>$prevUsed</duration></backup>\n")
                val notes = st.measures.getOrNull(m)?.notes.orEmpty()
                var used = 0
                if (notes.isEmpty()) {
                    sb.append("<note><rest measure=\"yes\"/><duration>$measureDur</duration><voice>$staff</voice>")
                    if (multi) sb.append("<staff>$staff</staff>")
                    sb.append("</note>\n")
                    used = measureDur
                } else notes.forEach { n ->
                    val d = (PitchUtils.beats(n) * DIV).roundToInt()
                    used += d
                    sb.append(note(n, d, staff, multi, tieStop = tieOpen[i]))
                    tieOpen[i] = n.tie && !n.rest
                }
                prevUsed = used
            }
            sb.append("</measure>\n")
        }
        sb.append("</part>\n</score-partwise>\n")
        return sb.toString()
    }

    private fun note(n: Note, d: Int, staff: Int, multi: Boolean, tieStop: Boolean = false): String {
        val sb = StringBuilder()
        val tones: List<Triple<String, String, Int>?> =
            if (n.rest) listOf(null)
            else listOf(Triple(n.pitch, n.accidental, n.octave)) + n.chordWith.map { Triple(it.pitch, it.accidental, it.octave) }
        val tieStart = n.tie && !n.rest
        tones.forEachIndexed { idx, t ->
            sb.append("<note>")
            if (idx > 0) sb.append("<chord/>")
            if (t == null) sb.append("<rest/>") else {
                val step = t.first.firstOrNull()?.uppercaseChar() ?: 'C'
                val alter = PitchUtils.accOffset(t.second)
                sb.append("<pitch><step>$step</step>")
                if (alter != 0) sb.append("<alter>$alter</alter>")
                sb.append("<octave>${t.third}</octave></pitch>")
            }
            sb.append("<duration>$d</duration>")
            if (tieStop && !n.rest) sb.append("<tie type=\"stop\"/>")
            if (tieStart) sb.append("<tie type=\"start\"/>")
            sb.append("<voice>$staff</voice><type>${type(n.duration)}</type>")
            if (n.dotted) sb.append("<dot/>")
            if (multi) sb.append("<staff>$staff</staff>")
            if ((tieStop && !n.rest) || tieStart) {
                sb.append("<notations>")
                if (tieStop) sb.append("<tied type=\"stop\"/>")
                if (tieStart) sb.append("<tied type=\"start\"/>")
                sb.append("</notations>")
            }
            sb.append("</note>\n")
        }
        return sb.toString()
    }

    private fun type(d: String) = when (d.lowercase()) {
        "whole", "half", "quarter", "eighth", "sixteenth" -> d.lowercase()
        "thirtysecond" -> "32nd"
        else -> "quarter"
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}