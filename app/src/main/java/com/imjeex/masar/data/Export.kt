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
