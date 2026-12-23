package com.example.oculus.data

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

object PageSplitter {
    private data class Band(val top: Int, val bottom: Int)

    fun split(page: Bitmap, maxStrips: Int = 3, systemsPerStrip: Int = 2): List<Bitmap> {
        val w = min(1000, page.width)
        val scale = w.toFloat() / page.width
        val h = max(1, (page.height * scale).toInt())
        val small = Bitmap.createScaledBitmap(page, w, h, true)

        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== page) small.recycle()

        val luma = IntArray(w * h) { i ->
            val c = px[i]
            (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
        }
        val meanLuma = luma.average().toInt()
        val cutoff = min(160, (meanLuma * 0.78).toInt().coerceAtLeast(60))
        val dark = BooleanArray(w * h) { luma[it] < cutoff }

        val rowRatio = FloatArray(h) { y ->
            var n = 0
            val rowOffset = y * w
            for (x in 0 until w) if (dark[rowOffset + x]) n++
            n.toFloat() / w
        }

        val staves = findStaves(rowRatio)
        if (staves.isEmpty()) return listOf(page)

        val systems = groupSystems(staves, dark, w)
        if (systems.size <= systemsPerStrip) return listOf(page)

        val perStrip = max(systemsPerStrip, (systems.size + maxStrips - 1) / maxStrips)
        val groups = systems.chunked(perStrip)
        val cuts = mutableListOf(0)
        for (i in 1 until groups.size) {
            cuts += findWhitestRow(rowRatio, groups[i - 1].last().bottom, groups[i].first().top)
        }
        cuts += h

        return (0 until cuts.size - 1).map { i ->
            val top = (cuts[i] / scale).toInt().coerceIn(0, page.height - 1)
            val bottom = (cuts[i + 1] / scale).toInt().coerceIn(top + 1, page.height)
            ImageUtils.downscale(Bitmap.createBitmap(page, 0, top, page.width, bottom - top), 1600)
        }
    }

    private fun findWhitestRow(r: FloatArray, top: Int, bottom: Int): Int {
        if (bottom <= top + 1) return (top + bottom) / 2
        val pad = ((bottom - top) * 0.15f).toInt()
        val lo = (top + pad).coerceIn(0, r.lastIndex)
        val hi = (bottom - pad).coerceIn(lo, r.lastIndex)
        var bestY = (lo + hi) / 2
        var bestVal = Float.MAX_VALUE
        for (y in lo..hi) {
            if (r[y] < bestVal) {
                bestVal = r[y]
                bestY = y
            }
        }
        return bestY
    }

    private fun findStaves(r: FloatArray): List<Band> {
        val lines = mutableListOf<Int>()
        var y = 0
        while (y < r.size) {
            if (r[y] > 0.35f) {
                val s = y
                while (y < r.size && r[y] > 0.35f) y++
                lines += (s + y - 1) / 2
            } else y++
        }
        if (lines.size < 5) return emptyList()

        val gaps = lines.zipWithNext { a, b -> b - a }.sorted()
        val spacing = max(2, gaps[gaps.size / 3])
        val staves = mutableListOf<Band>()
        var start = 0
        for (i in 1..lines.size) {
            if (i == lines.size || lines[i] - lines[i - 1] > spacing * 1.8f) {
                if (i - start >= 4) staves += Band(lines[start], lines[i - 1])
                start = i
            }
        }
        return staves
    }

    private fun groupSystems(staves: List<Band>, dark: BooleanArray, w: Int): List<Band> {
        fun leftEdge(s: Band): Int {
            val hits = mutableListOf<Int>()
            val step = max(1, (s.bottom - s.top) / 4)
            for (y in s.top..s.bottom step step) {
                val rowOffset = y * w
                var run = 0
                for (x in 0 until w) {
                    if (dark[rowOffset + x]) {
                        run++
                        if (run >= 20) {
                            hits += x - run + 1
                            break
                        }
                    } else run = 0
                }
            }
            if (hits.isEmpty()) return 0
            hits.sort()
            return hits[hits.size / 2]
        }

        fun connected(a: Band, b: Band): Boolean {
            val span = b.top - a.bottom
            if (span <= 0) return true
            val x0 = min(leftEdge(a), leftEdge(b))
            for (x in max(0, x0 - 12)..min(w - 1, x0 + 16)) {
                var n = 0
                for (yy in a.bottom..b.top) if (dark[yy * w + x]) n++
                if (n >= span * 0.85f) return true
            }
            return false
        }

        val out = mutableListOf<Band>()
        var cur = staves[0]
        for (i in 1 until staves.size) {
            if (connected(staves[i - 1], staves[i])) cur = Band(cur.top, staves[i].bottom)
            else {
                out += cur
                cur = staves[i]
            }
        }
        out += cur
        return out
    }
}