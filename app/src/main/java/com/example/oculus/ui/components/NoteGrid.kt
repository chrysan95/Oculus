package com.example.oculus.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.oculus.music.NoteTokens
import com.example.oculus.music.Tok
import com.example.oculus.ui.theme.Barlow
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Lighter
import com.example.oculus.ui.theme.TextMuted
import kotlin.math.ceil

private val CellBg = Color(0xFF2A3150)
private val CellShape = RoundedCornerShape(6.dp)

/**
 * Note grid. [cursor] is the selected cell: 0 until toks.size = an existing note, toks.size = the next empty cell.
 * [editing] = keypad open: cells are boxed and the selected one is outlined. Otherwise it reads like plain sheet music.
 */
@Composable
fun NoteGrid(
    toks: List<Tok>,
    cursor: Int,
    numbers: Boolean,
    measureBeats: Double,
    editing: Boolean,
    onCursor: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pending: String = ""
) {
    val (measures, lastUsed) = NoteTokens.measures(toks, measureBeats)
    val n = toks.size
    val slots = ceil(measureBeats - 1e-6).toInt().coerceAtLeast(1)
    val perRow = if (measureBeats <= 4.0) 2 else 1
    val total = ((measures.size + perRow - 1) / perRow) * perRow
    val overfull = measures.map { m -> m.sumOf { NoteTokens.beats(toks, it) } > measureBeats + 1e-6 }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (editing) 10.dp else 14.dp)) {
        (0 until total).chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                BarLine()
                row.forEach { mi ->
                    Row(
                        Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val m = measures.getOrNull(mi)
                        if (m == null) {
                            repeat(slots) { EmptyCell(selected = false, boxed = editing) { onCursor(n) } }
                        } else {
                            m.forEach { i ->
                                TokenCell(toks[i], numbers, selected = editing && cursor == i, boxed = editing) { onCursor(i) }
                            }
                            if (mi == measures.lastIndex) {
                                val remaining = ceil(measureBeats - lastUsed - 1e-6).toInt().coerceAtLeast(0)
                                repeat(remaining) { j ->
                                    val sel = editing && cursor == n && j == 0
                                    EmptyCell(selected = sel, boxed = editing, pending = if (sel) pending else "") { onCursor(n) }
                                }
                            }
                        }
                    }
                    BarLine(warn = overfull.getOrElse(mi) { false })
                }
            }
        }
    }
}

@Composable
private fun BarLine(warn: Boolean = false) {
    Box(Modifier.width(2.dp).height(46.dp).clip(CircleShape).background(if (warn) WarnRed else Base))
}

val WarnRed = Color(0xFFFF8A8A)

@Composable
private fun RowScope.EmptyCell(selected: Boolean, boxed: Boolean, pending: String = "", onClick: () -> Unit) {
    var m = Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp).clip(CellShape)
    if (selected) m = m.background(CellBg).border(2.dp, Base, CellShape)
    else if (boxed) m = m.border(1.dp, CellBg, CellShape)
    Box(m.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (selected) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Modifiers waiting for the next note (e.g. # ↑ ♪)
                if (pending.isNotEmpty()) Text(pending, fontSize = 13.sp, color = Base, fontFamily = Barlow, fontWeight = FontWeight.Bold)
                BlinkingCaret()
            }
        }
    }
}

@Composable
private fun RowScope.TokenCell(t: Tok, numbers: Boolean, selected: Boolean, boxed: Boolean, onClick: () -> Unit) {
    var m = Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp).clip(CellShape)
    if (boxed) m = m.background(CellBg)
    if (selected) m = m.border(2.dp, Base, CellShape)
    Box(m.clickable(onClick = onClick), contentAlignment = Alignment.Center) { TokGlyph(t, numbers) }
}

@Composable
private fun BlinkingCaret() {
    val t = rememberInfiniteTransition(label = "caret")
    val a by t.animateFloat(1f, 0f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "blink")
    Box(Modifier.width(2.dp).height(22.dp).alpha(a).background(Lighter))
}

@Composable
private fun TokGlyph(t: Tok, numbers: Boolean) {
    when (t) {
        is Tok.N -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (numbers) OctDots(maxOf(t.oct, 0))
            Row(verticalAlignment = Alignment.Bottom) {
                if (numbers && t.acc != 0) Text(accSym(t.acc), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Base)
                Text(t.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Lighter, fontFamily = Barlow)
                if (!numbers) {
                    if (t.acc != 0) Text(accSym(t.acc), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Base)
                    Text("${t.oct}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                }
            }
            Beams(t.beam)
            if (numbers) OctDots(maxOf(-t.oct, 0))
        }
        is Tok.Rest -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (numbers) "0" else "R", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Lighter, fontFamily = Barlow)
            Beams(t.beam)
        }
        Tok.Hold -> Text("–", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Lighter, fontFamily = Barlow)
        Tok.Dot -> Text("·", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Lighter, fontFamily = Barlow)
    }
}

private fun accSym(a: Int) = if (a > 0) "#" else "♭"

@Composable
private fun OctDots(count: Int) {
    if (count <= 0) return
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(count) { Box(Modifier.size(5.dp).clip(CircleShape).background(Lighter)) }
    }
}

@Composable
private fun Beams(count: Int) {
    if (count <= 0) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 2.dp)) {
        repeat(count) { Box(Modifier.width(18.dp).height(2.5.dp).clip(CircleShape).background(Lighter)) }
    }
}
