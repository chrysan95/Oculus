package com.example.oculus.music

/** One cell in the note editor. Numbers: name = "1".."7", oct = octave shift. Letters: name = "C".."B", oct = octave. */
sealed interface Tok {
    data class N(val name: String, val acc: Int = 0, val oct: Int = 0, val beam: Int = 0) : Tok
    data class Rest(val beam: Int = 0) : Tok
    data object Hold : Tok
    data object Dot : Tok
}

object NoteTokens {
    private val numRe = Regex("""^([#b]?)([0-7])([',]*)(_{0,2})(\.?)$""")
    private val letRe = Regex("""^([A-Ga-gRr])([#b]?)(\d?)(_{0,2})(\.?)$""")

    private fun base(beam: Int) = when (beam) {
        1 -> 0.5
        2 -> 0.25
        else -> 1.0
    }

    private fun accStr(a: Int) = when (a) {
        1 -> "#"
        -1 -> "b"
        else -> ""
    }

    private fun accOf(s: String) = when (s) {
        "#" -> 1
        "b" -> -1
        else -> 0
    }

    fun beats(toks: List<Tok>, i: Int): Double = when (val t = toks[i]) {
        is Tok.N -> base(t.beam)
        is Tok.Rest -> base(t.beam)
        Tok.Hold -> 1.0
        Tok.Dot -> when (val p = toks.getOrNull(i - 1)) {
            is Tok.N -> base(p.beam) / 2
            is Tok.Rest -> base(p.beam) / 2
            else -> 0.5
        }
    }

    /** Tokens → the text syntax TypedNotesParser reads. */
    fun toText(toks: List<Tok>, numbers: Boolean): String {
        val sb = StringBuilder()
        toks.forEach { t ->
            when (t) {
                is Tok.N -> {
                    sb.append(' ')
                    if (numbers) {
                        sb.append(accStr(t.acc)).append(t.name)
                        sb.append(if (t.oct > 0) "'".repeat(t.oct) else ",".repeat(-t.oct))
                    } else {
                        sb.append(t.name).append(accStr(t.acc)).append(t.oct)
                    }
                    sb.append("_".repeat(t.beam))
                }
                is Tok.Rest -> sb.append(' ').append(if (numbers) "0" else "R").append("_".repeat(t.beam))
                Tok.Hold -> sb.append(" -")
                Tok.Dot -> sb.append('.')
            }
        }
        return sb.toString().trim()
    }

    /** Text syntax → tokens. */
    fun fromText(text: String, numbers: Boolean): List<Tok> {
        val out = mutableListOf<Tok>()
        text.replace("|", " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { tok ->
            if (tok.all { it == '-' }) {
                repeat(tok.length) { out += Tok.Hold }
                return@forEach
            }
            if (numbers) {
                numRe.matchEntire(tok)?.let { m ->
                    val (a, d, o, u, dot) = m.destructured
                    out += if (d == "0") Tok.Rest(u.length)
                    else Tok.N(d, accOf(a), o.count { it == '\'' } - o.count { it == ',' }, u.length)
                    if (dot.isNotEmpty()) out += Tok.Dot
                }
            } else {
                letRe.matchEntire(tok)?.let { m ->
                    val (l, a, o, u, dot) = m.destructured
                    out += if (l.equals("R", true)) Tok.Rest(u.length)
                    else Tok.N(l.uppercase(), accOf(a), o.toIntOrNull() ?: 4, u.length)
                    if (dot.isNotEmpty()) out += Tok.Dot
                }
            }
        }
        return out
    }

    /**
     * Splits tokens into measures (lists of token indices). The last list is the measure being written
     * (it may be empty). Also returns the beats used in that last measure.
     */
    fun measures(toks: List<Tok>, measureBeats: Double): Pair<List<List<Int>>, Double> {
        val out = mutableListOf<List<Int>>()
        var cur = mutableListOf<Int>()
        var used = 0.0
        toks.indices.forEach { i ->
            cur += i
            used += beats(toks, i)
            if (used >= measureBeats - 1e-6) {
                out += cur
                cur = mutableListOf()
                used = 0.0
            }
        }
        out += cur
        return out to used
    }

    /** 1-based numbers of measures holding more beats than the time signature allows. */
    fun overfull(toks: List<Tok>, measureBeats: Double): List<Int> {
        val (ms, _) = measures(toks, measureBeats)
        return ms.mapIndexedNotNull { i, m ->
            val used = m.sumOf { beats(toks, it) }
            if (used > measureBeats + 1e-6) i + 1 else null
        }
    }
}
