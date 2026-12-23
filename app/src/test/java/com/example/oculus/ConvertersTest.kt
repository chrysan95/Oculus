package com.example.oculus

import com.example.oculus.model.Measure
import com.example.oculus.model.Note
import com.example.oculus.model.Score
import com.example.oculus.model.Staff
import com.example.oculus.music.AbcConverter
import com.example.oculus.music.NotationConverter
import com.example.oculus.music.TypedNotesParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvertersTest {
    @Test
    fun fSharpInGMajorIsLow7() {
        val s = Score(key = "G", staves = listOf(Staff(measures = listOf(Measure(listOf(Note("F", "sharp", 4)))))))
        val cell = NotationConverter.jianpu(s)[0].measures[0].cells[0]
        assertEquals("7", cell.main)
        assertEquals(1, cell.down)
    }

    @Test
    fun typedNumbersSplitIntoMeasures() {
        val s = TypedNotesParser.parse("1 1 5 5 6 6 5 -", TypedNotesParser.Mode.NUMBERS, "C", "4/4", 100, "")
        assertEquals(2, s.staves[0].measures.size)
        assertTrue(AbcConverter.convert(s).contains("G8"))
    }

    @Test
    fun typedLettersWork() {
        val s = TypedNotesParser.parse("C4 E4 G4 C5", TypedNotesParser.Mode.LETTERS, "C", "4/4", 100, "")
        assertEquals("C", s.staves[0].measures[0].notes[3].pitch)
        assertEquals(5, s.staves[0].measures[0].notes[3].octave)
    }
}