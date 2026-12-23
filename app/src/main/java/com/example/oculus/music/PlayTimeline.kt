package com.example.oculus.music

import com.example.oculus.model.Score

/**
 * When each note sounds, worked out from the note lengths and the tempo.
 * The player reports the playback time, and [at] turns it into the notes to light up
 * ("voice:measure:note", the same keys the 123 / ABC views use).
 */
object PlayTimeline {
    data class Slot(val start: Double, val end: Double, val key: String)

    fun build(score: Score, hands: Set<String>, tempo: Int): List<List<Slot>> {
        val staves = score.staves.filter { it.hand in hands }.ifEmpty { score.staves }
        val total = staves.maxOfOrNull { it.measures.size } ?: 0
        val msPerBeat = 60000.0 / tempo.coerceAtLeast(1)
        val measureMs = PitchUtils.measureBeats(score.timeSignature) * msPerBeat
        return staves.mapIndexed { v, st ->
            var t = 0.0
            val out = ArrayList<Slot>()
            for (m in 0 until total) {
                val notes = st.measures.getOrNull(m)?.notes.orEmpty()
                if (notes.isEmpty()) {
                    t += measureMs // played as a whole-bar rest
                    continue
                }
                notes.forEachIndexed { k, n ->
                    val d = PitchUtils.beats(n) * msPerBeat
                    out += Slot(t, t + d, "$v:$m:$k")
                    t += d
                }
            }
            out
        }
    }

    fun at(timeline: List<List<Slot>>, ms: Double): Set<String> {
        if (ms < 0) return emptySet()
        return timeline.mapNotNull { slots ->
            slots.firstOrNull { ms >= it.start - 2 && ms < it.end - 2 }?.key
        }.toSet()
    }
}
