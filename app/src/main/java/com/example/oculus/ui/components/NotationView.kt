package com.example.oculus.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.example.oculus.R
import com.example.oculus.music.Cell
import com.example.oculus.music.CellMeasure
import com.example.oculus.music.CellStaff
import com.example.oculus.ui.theme.Base
import com.example.oculus.ui.theme.Emphasis
import com.example.oculus.ui.theme.Lighter
import com.example.oculus.ui.theme.TextSoft

fun Modifier.pinchToZoom(onZoom: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                val z = event.calculateZoom()
                if (z != 1f) {
                    onZoom(z)
                    event.changes.forEach { it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
fun NotationView(
    staves: List<CellStaff>,
    hands: Set<String>,
    header: String,
    playingMeasure: Int,
    scale: Float,
    autoScroll: Boolean,
    modifier: Modifier = Modifier,
    title: String? = null,
    composer: String? = null,
    playingNotes: Set<String> = emptySet(),
    tempo: Int? = null
) {
    val shown = remember(staves, hands) { staves.filter { it.hand in hands }.ifEmpty { staves } }
    val ctx = LocalContext.current
    val tf = remember { ResourcesCompat.getFont(ctx, R.font.barlow_semi_condensed_semibold) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth.toFloat()
        val unit = with(density) { (24.dp * scale).toPx() }
        val layout = remember(shown, header, widthPx, unit, title, composer, tempo) {
            NotationLayout(shown, header, widthPx, unit, tf, title, composer, tempo = tempo)
        }
        val scroll = rememberScrollState()
        LaunchedEffect(playingMeasure, layout) {
            if (autoScroll && playingMeasure >= 0) {
                val y = layout.lineTop(layout.lineOfMeasure(playingMeasure)) - unit * 2
                scroll.animateScrollTo(y.toInt().coerceAtLeast(0))
            }
        }
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(
                Modifier.fillMaxWidth()
                    .height(with(density) { layout.height.toDp() })
                    .drawBehind { drawIntoCanvas { layout.draw(it.nativeCanvas, playingMeasure, playingNotes) } }
            )
        }
    }
}

/**
 * Lays out numbered / letter notation in a printed-sheet style (title, "1=C 3/4" header,
 * hands stacked, bar lines through both hands, beat-proportional spacing, justified lines).
 * Used for the screen and for PNG/PDF export.
 */
class NotationLayout(
    private val staves: List<CellStaff>,
    private val header: String,
    private val width: Float,
    private val unit: Float,
    @Suppress("unused") private val typeface: Typeface?,
    private val title: String? = null,
    private val composer: String? = null,
    measuresPerLine: Int? = null,
    private val tempo: Int? = null
) {
    // A note or a dash, positioned in beats inside its measure
    private class Span(val cell: Cell?, val owner: Int, val start: Float, val len: Float, val base: Float)

    private val pad = unit * 0.8f
    private val contentW = width - 2 * pad
    private val count = staves.maxOfOrNull { it.measures.size } ?: 0
    private val mPad = unit * 0.52f

    // Initialize paints before measuring spans so beatW reflects real glyph widths
    private val ink = Emphasis.toArgb()
    private val muted = TextSoft.toArgb()
    private val noteTf = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    private fun text(size: Float, color: Int, tf: Typeface?, align: Paint.Align = Paint.Align.CENTER) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            textAlign = align
            typeface = tf
        }

    private val digitP = text(unit, ink, noteTf)
    private val accP = text(unit * 0.60f, ink, noteTf)
    private val smallP = text(unit * 0.45f, ink, noteTf)
    private val accentP = text(unit * 0.5f, Base.toArgb(), noteTf)
    private val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    private val beamP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = unit * 0.07f }
    private val tieP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = unit * 0.06f
    }
    private val barP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = unit * 0.05f }
    private val endP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = unit * 0.16f }
    private val hlP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Lighter.toArgb() }

    private val spans: List<List<List<Span>>> = staves.map { st ->
        (0 until count).map { m -> st.measures.getOrNull(m)?.let { spansOf(it) } ?: emptyList() }
    }

    private fun spansOf(m: CellMeasure): List<Span> {
        val out = ArrayList<Span>()
        var b = 0f
        m.cells.forEach { c ->
            val base = when (c.underlines) { 0 -> 1f; 1 -> 0.5f; 2 -> 0.25f; else -> 0.125f }
            val len = if (c.dot) base * 1.5f else base
            out += Span(c, c.note, b, len, base)
            b += len
            repeat(c.dashes) {
                out += Span(null, c.note, b, 1f, 1f)
                b += 1f
            }
        }
        return out
    }

    // Actual horizontal width needed for [acc][main][sub/dot] plus breathing room
    private fun cellWidth(cell: Cell): Float {
        val mainW = digitP.measureText(cell.main)
        val accW = if (cell.acc.isNotEmpty()) accP.measureText(cell.acc) + unit * 0.06f else 0f
        val subW = if (cell.sub.isNotEmpty()) smallP.measureText(cell.sub) + unit * 0.05f else 0f
        val dotW = if (cell.dot) unit * 0.26f else 0f
        return accW + mainW + maxOf(subW, dotW) + unit * 0.28f
    }

    // Per-measure size: beats used and px/beat wide enough for the tightest note + accidental + octave
    private val measureBeats = FloatArray(count) { m ->
        spans.maxOfOrNull { s -> s[m].lastOrNull()?.let { it.start + it.len } ?: 0f } ?: 0f
    }
    private val beatW = FloatArray(count) { m ->
        val allSpans = spans.flatMap { it[m] }
        val shortest = allSpans.minOfOrNull { it.base } ?: 1f
        val baseBw = unit * when {
            shortest <= 0.25f -> 2.8f
            shortest <= 0.5f -> 1.9f
            else -> 1.35f
        }
        val neededBw = allSpans.maxOfOrNull { s ->
            val w = s.cell?.let { cellWidth(it) } ?: (digitP.measureText("-") + unit * 0.2f)
            w / s.base.coerceAtLeast(0.125f)
        } ?: baseBw
        maxOf(baseBw, neededBw)
    }
    private val natural = FloatArray(count) { m ->
        if (measureBeats[m] <= 0f) unit * 2f else measureBeats[m] * beatW[m] + 2 * mPad
    }

    // Break into lines, then stretch each line to the full width (a short last line stays natural)
    private val lineStarts = ArrayList<Int>()
    private val mX = FloatArray(count)
    private val mScale = FloatArray(count) { 1f }
    private val lineOf = IntArray(count)

    init {
        val maxPer = measuresPerLine ?: Int.MAX_VALUE
        var i = 0
        while (i < count) {
            lineStarts += i
            var w = 0f
            var j = i
            while (j < count && (j == i || (w + natural[j] <= contentW && j - i < maxPer))) {
                w += natural[j]
                j++
            }
            val isLast = j >= count
            val scale = if (isLast && w < contentW * 0.65f) 1f else contentW / w
            var x = pad
            for (k in i until j) {
                mX[k] = x
                mScale[k] = scale
                lineOf[k] = lineStarts.size - 1
                x += natural[k] * scale
            }
            i = j
        }
    }

    val lines = lineStarts.size

    private val topArea = unit * 1.15f
    private val bottomArea = unit * 1.05f
    private val rowH = topArea + unit + bottomArea
    private val staffGap = unit * 0.05f
    private val systemGap = unit * 1.1f
    private val systemH = staves.size * rowH + (staves.size - 1).coerceAtLeast(0) * staffGap
    private val titleH = if (title != null) unit * 2.0f else 0f
    private val headerH = if (!composer.isNullOrBlank()) unit * 2.4f else unit * 1.7f
    private val firstTop = pad + titleH + headerH
    val height: Float = firstTop + lines * (systemH + systemGap) + pad

    fun lineTop(line: Int) = firstTop + line * (systemH + systemGap)
    fun lineOfMeasure(m: Int) = if (m in 0 until count) lineOf[m] else 0

    fun draw(c: Canvas, highlight: Int = -1, playingNotes: Set<String> = emptySet()) {
        var y = pad
        if (title != null) {
            c.drawText(title, width / 2, y + unit * 1.15f, text(unit * 1.1f, ink, Typeface.SERIF))
            y += titleH
        }
        drawHeader(c, y + unit * 1.0f)

        for (m in 0 until count) {
            val top = lineTop(lineOf[m])
            val mx = mX[m]
            val mw = natural[m] * mScale[m]

            if (playingNotes.isEmpty() && highlight == m) {
                c.drawRoundRect(RectF(mx, top, mx + mw, top + systemH), unit * 0.3f, unit * 0.3f, hlP)
            }
            staves.forEachIndexed { si, st ->
                val rowTop = top + si * (rowH + staffGap)
                val baseline = rowTop + topArea + unit * 0.85f
                drawMeasure(c, spans[si][m], m, si, mx, mScale[m], beatW[m], rowTop, baseline, playingNotes)
                if (st.measures.getOrNull(m)?.lowConfidence == true) {
                    c.drawText("?", mx + mw - unit * 0.3f, rowTop + unit * 0.55f, accentP)
                }
            }

            // Bar line through every hand; thin + thick at the very end
            val barTop = top + topArea * 0.55f
            val barBottom = top + systemH - bottomArea * 0.55f
            val xe = mx + mw
            if (m == count - 1) {
                c.drawLine(xe - unit * 0.28f, barTop, xe - unit * 0.28f, barBottom, barP)
                c.drawLine(xe - unit * 0.08f, barTop, xe - unit * 0.08f, barBottom, endP)
            } else {
                c.drawLine(xe, barTop, xe, barBottom, barP)
            }
        }
    }

    /** "1=D", the time signature stacked like a fraction, then ♩=tempo; composer on the right underneath. */
    private fun drawHeader(c: Canvas, base: Float) {
        val keyPart = header.substringBefore("  ").trim()
        val time = header.substringAfter("  ", "").trim()
        val hp = text(unit * 0.72f, ink, Typeface.SANS_SERIF, Paint.Align.LEFT)
        var x = pad + unit * 0.4f
        c.drawText(keyPart, x, base, hp)
        x += hp.measureText(keyPart) + unit * 0.12f

        val parts = time.split("/")
        if (parts.size == 2) {
            val fp = text(unit * 0.48f, ink, noteTf)
            val fw = maxOf(fp.measureText(parts[0]), fp.measureText(parts[1]))
            val fx = x + fw / 2
            c.drawText(parts[0].trim(), fx, base - unit * 0.3f, fp)
            c.drawText(parts[1].trim(), fx, base + unit * 0.16f, fp)
            x += fw + unit * 0.7f
        }

        if (tempo != null) {
            val hx = x + unit * 0.2f
            val hy = base - unit * 0.12f
            c.save()
            c.rotate(-20f, hx, hy)
            c.drawOval(RectF(hx - unit * 0.19f, hy - unit * 0.13f, hx + unit * 0.19f, hy + unit * 0.13f), dotP)
            c.restore()
            val stem = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = unit * 0.06f }
            c.drawLine(hx + unit * 0.17f, hy - unit * 0.04f, hx + unit * 0.17f, hy - unit * 0.8f, stem)
            c.drawText("=$tempo", x + unit * 0.48f, base, hp)
        }

        if (!composer.isNullOrBlank()) {
            c.drawText(composer, width - pad, base + unit * 0.95f, text(unit * 0.45f, ink, Typeface.SERIF, Paint.Align.RIGHT))
        }
    }

    private fun drawMeasure(
        c: Canvas, list: List<Span>, m: Int, voice: Int,
        mx: Float, scale: Float, bw: Float, rowTop: Float, baseline: Float, playingNotes: Set<String>
    ) {
        val inset = unit * 0.12f
        list.forEachIndexed { i, s ->
            val xs = mx + (mPad + s.start * bw) * scale
            val spanW = s.len * bw * scale
            val baseW = s.base * bw * scale
            val cx = xs + baseW / 2

            if ("$voice:$m:${s.owner}" in playingNotes) {
                c.drawRoundRect(
                    RectF(xs + unit * 0.03f, rowTop + topArea * 0.25f, xs + spanW - unit * 0.03f, rowTop + rowH - bottomArea * 0.25f),
                    unit * 0.25f, unit * 0.25f, hlP
                )
            }

            val cell = s.cell
            if (cell == null) {
                c.drawText("-", cx, baseline, digitP)
                return@forEachIndexed
            }

            // Center the full [acc][main][sub/dot] group inside its horizontal slot
            val mainW = digitP.measureText(cell.main)
            val aw = if (cell.acc.isNotEmpty()) accP.measureText(cell.acc) else 0f
            val accW = if (cell.acc.isNotEmpty()) aw + unit * 0.06f else 0f
            val sw = if (cell.sub.isNotEmpty()) smallP.measureText(cell.sub) else 0f
            val subW = if (cell.sub.isNotEmpty()) sw + unit * 0.05f else 0f
            val dotW = if (cell.dot) unit * 0.26f else 0f
            val totalW = accW + mainW + maxOf(subW, dotW)

            val groupLeft = cx - totalW / 2f
            val mainCx = groupLeft + accW + mainW / 2f

            if (cell.acc.isNotEmpty()) {
                c.drawText(cell.acc, groupLeft + aw / 2f, baseline - unit * 0.06f, accP)
            }
            c.drawText(cell.main, mainCx, baseline, digitP)
            if (cell.sub.isNotEmpty()) {
                c.drawText(cell.sub, mainCx + mainW / 2f + unit * 0.05f + sw / 2f, baseline + unit * 0.06f, smallP)
            }
            if (cell.dot) {
                c.drawCircle(mainCx + mainW / 2f + unit * 0.16f, baseline - unit * 0.34f, unit * 0.07f, dotP)
            }

            for (k in 0 until cell.up) {
                c.drawCircle(mainCx, baseline - unit * 0.98f - k * unit * 0.24f, unit * 0.075f, dotP)
            }
            cell.chord.take(2).forEachIndexed { k, ch ->
                c.drawText(ch, mainCx, baseline - unit * 1.05f - cell.up * unit * 0.24f - k * unit * 0.45f, smallP)
            }

            // Tie: arc from this note to the next note (or to the bar line if it continues into the next bar)
            if (cell.tie) {
                val nextIdx = (i + 1 until list.size).firstOrNull { list[it].cell != null }
                val endX = nextIdx?.let { j ->
                    val ns = list[j]
                    mx + (mPad + ns.start * bw) * scale + ns.base * bw * scale / 2
                } ?: (mx + (mPad + (list.last().start + list.last().len) * bw) * scale)
                val y = baseline - unit * 1.0f
                val path = Path().apply {
                    moveTo(mainCx + unit * 0.1f, y)
                    quadTo((mainCx + endX) / 2, y - unit * 0.45f, endX - unit * 0.1f, y)
                }
                c.drawPath(path, tieP)
            }

            // Underlines join across neighbouring eighths / sixteenths, like a printed beam
            for (k in 1..cell.underlines) {
                val yU = baseline + unit * 0.2f + (k - 1) * unit * 0.18f
                val prev = list.getOrNull(i - 1)?.cell
                val next = list.getOrNull(i + 1)?.cell
                val x1 = if (prev != null && prev.underlines >= k) xs else xs + inset
                val x2 = if (next != null && next.underlines >= k) xs + spanW else xs + spanW - inset
                c.drawLine(x1, yU, x2, yU, beamP)
            }

            val downStart = baseline + unit * 0.32f + cell.underlines * unit * 0.18f
            for (k in 0 until cell.down) {
                c.drawCircle(mainCx, downStart + k * unit * 0.24f, unit * 0.075f, dotP)
            }
        }
    }
}