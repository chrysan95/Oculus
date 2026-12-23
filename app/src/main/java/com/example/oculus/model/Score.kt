package com.example.oculus.model

import kotlinx.serialization.Serializable

@Serializable
data class Score(
    val isSheetMusic: Boolean = true,
    val sourceNotation: String = "staff",
    val piece: PieceInfo = PieceInfo(),
    val key: String = "C",
    val mode: String = "major",
    val timeSignature: String = "4/4",
    val tempoBpm: Int = 100,
    val staves: List<Staff> = emptyList(),
    val terms: List<Term> = emptyList()
)

@Serializable
data class PieceInfo(val title: String = "Unknown piece", val composer: String = "", val confidence: Double = 0.0)

@Serializable
data class Staff(val hand: String = "single", val clef: String = "treble", val measures: List<Measure> = emptyList())

@Serializable
data class Measure(val notes: List<Note> = emptyList(), val confidence: Double = 1.0)

@Serializable
data class Note(
    val pitch: String = "C",
    val accidental: String = "natural",
    val octave: Int = 4,
    val duration: String = "quarter",
    val dotted: Boolean = false,
    val rest: Boolean = false,
    val tie: Boolean = false, // tied to the next note of the same pitch
    val chordWith: List<ChordTone> = emptyList()
)

@Serializable
data class ChordTone(val pitch: String = "C", val accidental: String = "natural", val octave: Int = 4)

@Serializable
data class Term(val term: String = "", val meaning: String = "")