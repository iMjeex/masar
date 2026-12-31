package com.imjeex.masar.pdf

import android.content.Context
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.Library
import com.imjeex.masar.epub.Epub
import com.imjeex.masar.epub.EpubPages
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Finds the chapters of any book, once, and remembers them beside its file: from the PDF's own list, else from the contents page
 * printed in the book, else from the chapters' titles in the text.
 */
class ChapterFinder(private val ctx: Context, private val lib: Library) {
    private fun file(id: Long) = File(lib.folder(id), "chapters.json")

    suspend fun find(book: Book): List<Chapter> {
        val pdf = lib.file(book.id)
        val texts = if (book.hasText) lib.texts(book.id) else emptyList()
        if (!book.hasText && lib.gaveUp(book.id).exists()) return emptyList()       // this file may bring the app down
        if (Epub.isOne(pdf)) return Chapters.settle(read(book) ?: EpubPages.open(ctx, pdf).use { it.chapters() }.also { save(book, it) }, texts)
        val list = read(book) ?: look(book, pdf, texts).also { if (pdf.exists()) save(book, it) }
        // the titles spelled right, each on its line in the text
        val names = Chapters.spelled(list.map { it.title }); val placed = Chapters.onTheirPages(list.mapIndexed { i, ch -> ch.copy(title = names[i]) }, texts)
        return if (book.hasText) Chapters.settle(placed, texts) else placed
    }

    private suspend fun look(book: Book, pdf: File, texts: List<String>): List<Chapter> {
        Chapters.outline(ctx, pdf, book.pages).takeIf { it.isNotEmpty() }?.let { l -> return if (l.all { it.title.isNotEmpty() }) l else named(l, pdf, texts) }
        val layer = typeset(pdf); if (layer == null && texts.isEmpty()) return emptyList()
        val lines = List(book.pages) { p -> if (layer != null) layer.getOrNull(p).orEmpty().map { it.text } else texts.getOrElse(p) { "" }.lines().map { it.trim() }.filter { it.isNotEmpty() } }
        val tops by lazy { lines.map { l -> l.take(8).map(Contents::norm) } }
        val numbers = lines.withIndex().mapNotNull { (p, l) -> Contents.footer(l)?.let { p to it } }.toMap()
        Contents.find(book.pages) { lines[it] }?.let { f -> Contents.place(f, book.pages, numbers - f.pages.toSet()) { tops[it] }.takeIf { it.size >= 2 } }?.let { return it }
        // a novel may have a foreword by name and then chapters that are only numbers
        val pages = texts.ifEmpty { lines.map { it.joinToString("\n") } }
        val named = Chapters.headings(pages).let { h -> if (h.any { !Chapters.NAMED.matches(it.title) }) h else (h + Chapters.numbered(lines.map { it.firstOrNull() }, book.language == "en")).sortedBy { it.page } }
        return if (named.size >= 2 || layer == null) named else Chapters.large(layer).ifEmpty { named }
    }

    /** An entry without a name takes the title that is written on its page. When that is drawn as a picture it stays without one, and a page with nothing on it begins no chapter. */
    private suspend fun named(l: List<Chapter>, pdf: File, texts: List<String>): List<Chapter> = runCatching { Opening.pages(ctx, pdf) }.getOrNull().use { pages ->
        l.mapNotNull { ch -> val text = texts.getOrElse(ch.page) { "" }
            if (ch.title.isNotEmpty()) ch else Chapters.titleOn(text).let { t -> if (t.isNotEmpty() || text.isNotBlank()) ch.copy(title = t) else if (pages == null || runCatching { PdfPages.contentRect(pages.render(ch.page, 240).bitmap) }.getOrNull() == null) null else ch } }
            // two entries on one page are one chapter: the one with a name
            .groupBy { it.page }.values.flatMap { a -> a.filter { it.title.isNotEmpty() }.ifEmpty { a.take(1) } }
    }

    /** The lines stored in the file, mended as its text is; null when it is a book of pictures. */
    private fun typeset(pdf: File): List<List<TextLayer.Line>>? = runCatching {
        TextLayer(ctx, pdf).use { l ->
            var lines = List(l.count) { p -> runCatching { l.lines(p) }.getOrDefault(emptyList()) }
            if (lines.count { TextLayer.hasText(it) } * 3 < lines.size) return@use null
            val ligatures = lines.sumOf { pg -> pg.sumOf { x -> TextLayer.LIG_SIGN.findAll(x.text).count() } } >= 5
            if (ligatures) lines = List(l.count) { p -> runCatching { l.rawLines(p) }.getOrDefault(emptyList()).map { it.copy(text = TextLayer.fixText(it.text)) } }
            lines.map { pg -> if (TextLayer.garbled(pg.joinToString("\n") { it.text })) emptyList() else pg.filterNot { TextLayer.isSlug(it.text) } }
        }
    }.getOrNull()

    // ---------- remembered
    private fun read(b: Book): List<Chapter>? = runCatching { JSONObject(file(b.id).readText()) }.getOrNull()?.takeIf { it.optInt("v") == VERSION && it.optString("for") == mark(b) }?.optJSONArray("chapters")?.let { a ->
        List(a.length()) { i -> a.getJSONArray(i).let { Chapter(it.getString(0), it.getInt(1)) } }
    }
    private fun save(b: Book, list: List<Chapter>) {
        val o = JSONObject().put("v", VERSION).put("for", mark(b)).put("chapters", JSONArray(list.map { JSONArray(listOf(it.title, it.page)) }))
        runCatching { val tmp = File(lib.folder(b.id), "chapters.part"); tmp.writeText(o.toString()); tmp.renameTo(file(b.id)) }
    }
    /** What they were read with: with other text, or as another language, they are looked for again. */
    private fun mark(b: Book) = "${b.hasText}:${b.language}"

    /** Raised when chapters are found in a better way. */
    private companion object { const val VERSION = 3 }     // 3: no names of files and tags
}
