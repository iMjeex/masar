package com.imjeex.masar.data

import android.content.Context
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.OutputStream

/** The fonts a book can be read in. */
object Fonts {
    val names = listOf("Amiri", "Scheherazade", "Vazirmatn", "Literata", "Serif", "النظام")
    private val cache = HashMap<String, Typeface>()
    @Synchronized fun get(ctx: Context, name: String): Typeface = cache.getOrPut(name) {
        if (name == "النظام") Typeface.DEFAULT else runCatching { Typeface.createFromAsset(ctx.assets, "fonts/$name.ttf") }.getOrDefault(Typeface.SERIF)
    }
}

object Export {
    /** Makes a real text PDF (A5) of the book's words, in the font he reads with. */
    fun textPdf(ctx: Context, b: Book, texts: List<String>, font: String, out: OutputStream) {
        val doc = PdfDocument()
        val w = 420; val h = 595; val margin = 36
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.get(ctx, font); textSize = 12.5f; color = 0xFF111111.toInt() }
        val big = TextPaint(paint).apply { textSize = 20f; isFakeBoldText = true }
        val small = TextPaint(paint).apply { textSize = 9f; color = 0xFF888888.toInt(); textAlign = android.graphics.Paint.Align.CENTER }
        val dir = if (b.language == "en") TextDirectionHeuristics.LTR else TextDirectionHeuristics.RTL
        fun lay(t: CharSequence, p: TextPaint) = StaticLayout.Builder.obtain(t, 0, t.length, p, w - 2 * margin).setTextDirection(dir)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.45f).build()
        try {
            var no = 1
            doc.startPage(PdfDocument.PageInfo.Builder(w, h, no).create()).let { pg ->
                pg.canvas.translate(margin.toFloat(), h / 3f); lay(listOf(b.title, b.author).filter { it.isNotBlank() }.joinToString("\n\n"), big).draw(pg.canvas); doc.finishPage(pg)
            }
            val body = lay(texts.filter { it.isNotBlank() }.joinToString("\n\n"), paint)
            var line = 0
            while (line < body.lineCount) {
                val top = body.getLineTop(line); var last = line
                while (last + 1 < body.lineCount && body.getLineBottom(last + 1) - top <= h - 2 * margin) last++
                val pg = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++no).create()); val c = pg.canvas
                c.save(); c.translate(margin.toFloat(), margin.toFloat() - top); c.clipRect(-margin, top, w, body.getLineBottom(last)); body.draw(c); c.restore()
                c.drawText("${no - 1}", w / 2f, h - 16f, small)
                doc.finishPage(pg)
                line = last + 1
            }
            doc.writeTo(out)
        } finally { doc.close() }
    }

    fun highlights(a: Shelves, bookId: Long?): String = a.books.filter { bookId == null || it.id == bookId }.mapNotNull { b ->
        val hs = a.highlights.filter { it.bookId == b.id }.sortedWith(compareBy({ it.page }, { it.start }))
        if (hs.isEmpty()) null else buildString {
            append("# ").append(b.title).append('\n'); if (b.author.isNotBlank()) append(b.author).append('\n')
            for (h in hs) {
                append("\nص ").append(h.page + 1).append(": «").append(h.text.trim()).append("»\n")
                if (h.tags.isNotEmpty()) append("  وسوم: ").append(h.tags.joinToString("، ")).append('\n')
                if (h.note.isNotBlank()) append("  ملاحظة: ").append(h.note).append('\n')
            }
        }
    }.joinToString("\n\n")

    fun words(a: Shelves, bookId: Long?): String = a.words.filter { bookId == null || it.bookId == bookId }.sortedBy { it.word }.joinToString("\n\n") { w ->
        listOf(w.word + if (w.meaning.isBlank()) "" else ": ${w.meaning}", "«${w.sentence}»", "${a.book(w.bookId)?.title.orEmpty()}، ص ${w.page + 1}").joinToString("\n")
    }
}
