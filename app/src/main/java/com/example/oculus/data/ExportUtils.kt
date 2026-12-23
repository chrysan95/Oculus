package com.example.oculus.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.example.oculus.R
import com.example.oculus.music.CellStaff
import com.example.oculus.ui.components.NotationLayout
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.min

enum class ExportFormat(val label: String, val ext: String, val mime: String) {
    PNG("Image (PNG)", "png", "image/png"),
    PDF("PDF", "pdf", "application/pdf"),
    MUSICXML("MusicXML", "musicxml", "application/vnd.recordare.musicxml+xml"),
    MIDI("MIDI (audio)", "mid", "audio/midi")
}

object ExportUtils {
    /** Puts a PNG on A4 pages, splitting it across pages if it is long. */
    fun pngToPdf(png: ByteArray): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(png, 0, png.size)
        val pageW = 595
        val pageH = 842
        val margin = 36
        val contentW = pageW - 2 * margin
        val scale = contentW.toFloat() / bmp.width
        val slice = ((pageH - 2 * margin) / scale).toInt()
        val doc = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var y = 0
        var n = 1
        while (y < bmp.height) {
            val h = min(slice, bmp.height - y)
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, n++).create())
            page.canvas.drawBitmap(
                bmp,
                Rect(0, y, bmp.width, y + h),
                RectF(margin.toFloat(), margin.toFloat(), (margin + contentW).toFloat(), margin + h * scale),
                paint
            )
            doc.finishPage(page)
            y += h
        }
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /** Draws the 123 / ABC view as a PNG, using the same layout as the screen. */
    fun notationPng(
        context: Context, staves: List<CellStaff>, hands: Set<String>, header: String,
        title: String, composer: String, tempo: Int? = null
    ): ByteArray {
        val shown = staves.filter { it.hand in hands }.ifEmpty { staves }
        val tf = ResourcesCompat.getFont(context, R.font.barlow_semi_condensed_semibold)
        val w = 1600f
        val layout = NotationLayout(shown, header, w, 40f, tf, title, composer, tempo = tempo)
        val bmp = Bitmap.createBitmap(w.toInt(), ceil(layout.height).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        layout.draw(c)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
