package com.imjeex.masar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.imjeex.masar.pdf.*

/** A book for the tests: its pages are drawn here, and where its letters stand is known. */
class PaperBook(private val texts: List<String>) : BookPages, BookWords {
    override val count get() = texts.size
    private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 34f; color = Color.BLACK }
    private fun lay(i: Int) = StaticLayout.Builder.obtain(texts[i], 0, texts[i].length, paint, W - 2 * EDGE).setLineSpacing(14f, 1f).setTextDirection(android.text.TextDirectionHeuristics.ANYRTL_LTR).build()
    override suspend fun render(index: Int, width: Int, crop: Boolean): PageImage {
        val b = Bitmap.createBitmap(width, width * H / W, Bitmap.Config.ARGB_8888); val k = width / W.toFloat()
        Canvas(b).apply { drawColor(Color.WHITE); scale(k, k); if (texts[index].isEmpty()) drawCircle(W / 2f, H / 2f, 180f, paint) else { translate(EDGE.toFloat(), EDGE.toFloat()); lay(index).draw(this) } }
        return if (crop) PdfPages.cutEdges(b) else PageImage(b)
    }
    override suspend fun page(page: Int, text: String): PageSeen? {
        if (text.isBlank()) return null; val l = lay(page); val t = texts[page]; val out = ArrayList<WordAt>()
        for (n in 0 until l.lineCount) { val base = l.getLineBaseline(n) + EDGE; val rtl = l.getParagraphDirection(n) == Layout.DIR_RIGHT_TO_LEFT
            for (m in Regex("\\S+").findAll(t.substring(l.getLineStart(n), l.getLineEnd(n)))) { val from = l.getLineStart(n) + m.range.first
                val letters = m.value.indices.map { i -> val a = l.getPrimaryHorizontal(from + i); val z = if (from + i + 1 < l.getLineEnd(n)) l.getPrimaryHorizontal(from + i + 1) else if (rtl) l.getLineLeft(n) else l.getLineRight(n); Spot((minOf(a, z) + EDGE) / W, (base - 30f) / H, (maxOf(a, z) + EDGE) / W, (base + 12f) / H) }
                out.add(WordAt(m.value, n, letters.reduce { x, y -> x.with(y) }, letters, rtl, base / H.toFloat())) } }
        return PageSeen(out, PageMap(text, out.map { Triple(it.text, it.line, it.spot) }), true)
    }
    override fun close() {}
    companion object { const val W = 900; const val H = 1300; const val EDGE = 90 }
}
