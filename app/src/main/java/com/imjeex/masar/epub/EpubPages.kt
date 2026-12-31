package com.imjeex.masar.epub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import com.imjeex.masar.data.Fonts
import com.imjeex.masar.pdf.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Measures and writes with one of the app's own fonts, so a page is the same on every phone. */
class Pen(ctx: Context, arabic: Boolean) : Ruler {
    private val face: Typeface = Fonts.get(ctx, if (arabic) "Amiri" else "Literata"); private val bold = Typeface.create(face, Typeface.BOLD)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { hinting = Paint.HINTING_OFF; color = Color.BLACK }
    fun of(style: Style, title: Int): Paint = paint.apply { typeface = if (style.bold || title > 0) bold else face; textSkewX = if (style.italic) -.2f else 0f; textSize = Layout.LETTER * (when (title) { 0 -> 1f; 1 -> 1.5f; 2 -> 1.25f; else -> 1.12f }) * style.size }
    override fun width(text: String, start: Int, end: Int, rtl: Boolean, style: Style, title: Int): Float = synchronized(this) { of(style, title).getRunAdvance(text, start, end, 0, text.length, rtl, end) }
}

/** An EPUB as the reader sees any book: pages that are drawn, the words on them, and its chapters. Where its pages end is written beside its file the first time. */
class EpubPages private constructor(ctx: Context, file: File) : BookPages, BookWords {
    val book = Epub(file)
    private val blocks = book.blocks; private val rtl = book.language?.let { it in RTL } ?: arabic(blocks); private val pen = Pen(ctx, rtl || arabic(blocks))
    private val layout = Layout(blocks, rtl, pen, ::size)
    private val beside = beside(file)
    private val pages: List<List<Line>> = read() ?: layout.pages().also(::write)
    private val lock = Mutex(); private var holders = 0; private val path = file.path
    private val cache = object : LruCache<String, PageImage>((Runtime.getRuntime().maxMemory() / 6).toInt()) { override fun sizeOf(key: String, value: PageImage) = value.bitmap.byteCount }
    private val seen = LruCache<Pair<Int, Int>, PageSeen>(12)

    override val count get() = pages.size
    val language: String get() = if (arabic(blocks)) "ar" else "en"
    val texts: List<String> by lazy { pages.map(layout::text) }
    val hasText get() = texts.sumOf { it.length } >= 40
    /** Its chapters, each at its own words. */
    fun chapters(): List<Chapter> { val out = ArrayList<Chapter>(); var p = 0
        for (e in book.chapters) { while (p < pages.size && (pages[p].lastOrNull()?.block ?: -1) < e.block) p++; if (p >= pages.size) break
            var at = 0; for ((i, r) in layout.parts(pages[p])) { if (i >= e.block) break; at += r.last - r.first + 2 }; out.add(Chapter(e.title, p, at)) }
        return out }

    private fun size(path: String): Pair<Int, Int>? = book.bytes(path)?.let { b -> val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); if (o.outWidth > 0) o.outWidth to o.outHeight else null }

    override suspend fun render(index: Int, width: Int, crop: Boolean): PageImage { val key = "$index:$width:$crop"; cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) { val full = lock.withLock { draw(index, width) }; (if (crop) PdfPages.cutEdges(full) else PageImage(full)).also { cache.put(key, it) } } }

    private fun draw(index: Int, width: Int): Bitmap { val k = width / Layout.WIDTH; val out = Bitmap.createBitmap(width, (Layout.HEIGHT * k).toInt(), Bitmap.Config.ARGB_8888); out.eraseColor(Color.WHITE); val c = Canvas(out); c.scale(k, k)
        for (l in pages[index]) { val b = blocks[l.block]; val top = Layout.TOP + l.y
            if (l.start == -1) { picture(b.image!!, width)?.let { p -> val w = l.end.toFloat() * p.width / p.height; val x = (Layout.WIDTH - w) / 2; c.drawBitmap(p, null, android.graphics.RectF(x, top, x + w, top + l.end), SMOOTH) }; continue }
            if (l.start == -2) { c.drawLine(Layout.WIDTH * .4f, top, Layout.WIDTH * .6f, top, RULE); continue }
            for (p in layout.place(b, l)) synchronized(pen) { val paint = pen.of(p.style, b.title); c.drawTextRun(b.text, p.start, p.end, 0, b.text.length, p.x, base(b, top) - p.style.lift * Layout.LETTER * .32f, p.rtl, paint) } }
        return out }
    private fun base(b: Block, top: Float) = top + layout.height(b) * .66f
    private fun picture(path: String, width: Int): Bitmap? = runCatching { val b = book.bytes(path) ?: return null; val s = size(path) ?: return null; BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((s.first / width.coerceAtLeast(1)).coerceAtLeast(1)) }) }.getOrNull()

    /** Every word where it was put: nothing is guessed from ink. */
    override suspend fun page(page: Int, text: String): PageSeen? { if (text.isBlank() || page !in pages.indices) return null; val key = page to text.hashCode(); seen.get(key)?.let { return it }
        return withContext(Dispatchers.Default) { val words = pages[page].filter { it.start >= 0 }.flatMapIndexed { n, l -> val b = blocks[l.block]; val top = Layout.TOP + l.y; val h = layout.height(b); val s = layout.size(b); val base = base(b, top) / Layout.HEIGHT
                layout.place(b, l).groupBy { it.word }.toSortedMap().values.map { p -> val from = p.minOf { it.start }; val to = p.maxOf { it.end }; val spot = Spot(p.minOf { it.x } / Layout.WIDTH, (top + h * .66f - s * .86f) / Layout.HEIGHT, p.maxOf { it.x + it.width } / Layout.WIDTH, (top + h * .66f + s * .42f) / Layout.HEIGHT)
                    WordAt(b.text.substring(from, to), n, spot, listOf(spot), p.count { it.rtl } * 2 >= p.size, base) } }
            // a word that he corrected is written so in the text; on the page it stays as it was printed
            PageSeen(words, PageMap(text, words.map { Triple(it.text, it.line, it.spot) }), true).also { seen.put(key, it) }.takeIf { !it.map.empty } } }

    /** The pages and the words of an open book are one reading of its file: it is let go when the last of those who hold it does. */
    override fun close() = synchronized(open) { if (--holders == 0) { open.remove(path); kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { lock.withLock { runCatching { book.close() } } } } }

    // ---------- where the pages end
    private fun read(): List<List<Line>>? = runCatching { val o = JSONObject(beside.readText()); if (o.getInt("v") != VERSION || o.getInt("blocks") != blocks.size) return null; val a = o.getJSONArray("pages")
        List(a.length()) { p -> val l = a.getJSONArray(p); List(l.length() / 5) { i -> fun n(k: Int): Int { return l.getInt(i * 5 + k) }
            Line(n(0), n(1), n(2), n(3) / 10f, n(4) and 1 != 0, n(4) and 2 != 0) } } }.getOrNull()
    private fun write(p: List<List<Line>>) { runCatching { val o = JSONObject().put("v", VERSION).put("blocks", blocks.size).put("pages", JSONArray(p.map { l -> JSONArray(l.flatMap { listOf(it.block, it.start, it.end, (it.y * 10).toInt(), (if (it.first) 1 else 0) or (if (it.last) 2 else 0)) }) }))
        val t = File(beside.path + ".part"); t.writeText(o.toString()); t.renameTo(beside) } }

    companion object {
        private val open = HashMap<String, EpubPages>()
        fun open(ctx: Context, file: File): EpubPages = synchronized(open) { open.getOrPut(file.path) { EpubPages(ctx.applicationContext, file) }.also { it.holders++ } }
        /** What was written beside the file about its pages. */
        fun beside(file: File) = File(file.path + ".pages")
        /** Raised when a book is cut into pages in another way: his marks are then to be put back on their words. */
        private const val VERSION = 1
        private val RTL = setOf("ar", "fa", "ur", "he"); private val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val RULE = Paint().apply { color = Color.GRAY; strokeWidth = 3f }
        fun arabic(l: List<Block>): Boolean { var a = 0; var n = 0; for (b in l) { for (c in b.text) if (c.isLetter()) { n++; if (c in '\u0590'..'\u08FF' || c in '\uFB1D'..'\uFEFC') a++ }; if (n > 20_000) break }; return a * 2 >= n }
    }
}
