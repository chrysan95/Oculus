package com.example.oculus.music

import com.example.oculus.model.Note
import com.example.oculus.model.Score

data class Cell(
    val main: String,
    val acc: String = "",
    val sub: String = "",
    val up: Int = 0,
    val down: Int = 0,
    val underlines: Int = 0,
    val dashes: Int = 0,
    val dot: Boolean = false,
    val chord: List<String> = emptyList(),
    /** Index of the note inside its measure (dashes belong to the note before them). */
    val note: Int = -1,
    val tie: Boolean = false
)

data class CellMeasure(val index: Int, val lowConfidence: Boolean, val cells: List<Cell>)
data class CellStaff(val hand: String, val measures: List<CellMeasure>)

object NotationConverter {
    private val degreeOf = arrayOf(
        "1" to "", "1" to "♯", "2" to "", "3" to "♭", "3" to "", "4" to "",
        "4" to "♯", "5" to "", "5" to "♯", "6" to "", "7" to "♭", "7" to ""
    )

    private data class Shape(val underlines: Int, val dashes: Int, val dot: Boolean)

    private fun shape(n: Note): Shape = when (n.duration.lowercase()) {
        "whole" -> Shape(0, if (n.dotted) 5 else 3, false)
        "half" -> Shape(0, if (n.dotted) 2 else 1, false)
        "eighth" -> Shape(1, 0, n.dotted)
        "sixteenth" -> Shape(2, 0, n.dotted)
        "thirtysecond" -> Shape(3, 0, n.dotted)
        else -> Shape(0, 0, n.dotted)
    }

    fun header(score: Score, numbers: Boolean): String {
        val fifths = PitchUtils.fifths(score.key, score.mode)
        val names = if (fifths < 0)
            arrayOf("C", "♭D", "D", "♭E", "E", "F", "♭G", "G", "♭A", "A", "♭B", "B")
        else
            arrayOf("C", "♯C", "D", "♯D", "E", "F", "♯F", "G", "♯G", "A", "♯A", "B")
        return if (numbers) "1=${names[PitchUtils.doSemitone(score.key, score.mode)]}  ${score.timeSignature}"
        else "Key ${PitchUtils.normKey(score.key).replace("#", "♯").replace("b", "♭")} ${score.mode}  ${score.timeSignature}"
    }

    fun jianpu(score: Score): List<CellStaff> {
        val doS = PitchUtils.doSemitone(score.key, score.mode)
        return score.staves.map { st ->
            val refOct = if (st.hand == "left" || st.clef == "bass") 3 else 4
            val doMidi = (refOct + 1) * 12 + doS
            CellStaff(st.hand, st.measures.mapIndexed { i, m ->
                CellMeasure(
                    i,
                    m.confidence < 0.6,
                    m.notes.mapIndexed { k, n -> jianpuCell(n, doMidi).copy(note = k, tie = n.tie && !n.rest) }
                )
            })
        }
    }

    private fun jianpuCell(n: Note, doMidi: Int): Cell {
        val s = shape(n)
        if (n.rest) return Cell("0", underlines = s.underlines, dashes = s.dashes, dot = s.dot)
        val diff = PitchUtils.noteMidi(n) - doMidi
        val oct = Math.floorDiv(diff, 12)
        val (d, a) = degreeOf[Math.floorMod(diff, 12)]
        val chord = n.chordWith.map { c ->
            val cd = PitchUtils.midi(c.pitch.firstOrNull() ?: 'C', PitchUtils.accOffset(c.accidental), c.octave) - doMidi
            degreeOf[Math.floorMod(cd, 12)].let { it.second + it.first }
        }
        return Cell(d, a, "", maxOf(oct, 0), maxOf(-oct, 0), s.underlines, s.dashes, s.dot, chord)
    }

    fun letters(score: Score): List<CellStaff> = score.staves.map { st ->
        CellStaff(st.hand, st.measures.mapIndexed { i, m ->
            CellMeasure(i, m.confidence < 0.6, m.notes.mapIndexed { k, n ->
                val s = shape(n)
                if (n.rest) Cell("R", underlines = s.underlines, dashes = s.dashes, dot = s.dot, note = k)
                else Cell(
                    main = n.pitch.uppercase(),
                    acc = accSymbol(n.accidental),
                    sub = n.octave.toString(),
                    underlines = s.underlines,
                    dashes = s.dashes,
                    dot = s.dot,
                    chord = n.chordWith.map { it.pitch.uppercase() + accSymbol(it.accidental) + it.octave },
                    note = k,
                    tie = n.tie
                )
            })
        })
    }

    private fun accSymbol(a: String) = when (a.lowercase()) {
        "sharp" -> "♯"
        "flat" -> "♭"
        "doublesharp" -> "x"
        "doubleflat" -> "♭♭"
        else -> ""
    }
}