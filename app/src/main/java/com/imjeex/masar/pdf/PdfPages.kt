package com.imjeex.masar.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.imjeex.masar.epub.Epub
import com.imjeex.masar.epub.EpubPages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/** A page as a picture. When its margins are cut, [top]..[bottom] and [left]..[right] are the part of the full page that is left. */
class PageImage(val bitmap: Bitmap, val top: Float = 0f, val bottom: Float = 1f, val left: Float = 0f, val right: Float = 1f) {
    /** Heights are always kept as a part of the full page, so a nail stays on its line with margins and without. */
    fun toPage(seen: Float) = (top + seen * (bottom - top)).coerceIn(0f, 1f)
    fun toPageX(seen: Float) = (left + seen * (right - left)).coerceIn(0f, 1f)
    fun toSeenX(page: Float) = ((page - left) / (right - left)).coerceIn(0f, 1f)
    fun toSeen(page: Float) = ((page - top) / (bottom - top)).coerceIn(0f, 1f)
}

/** The pages of an open book as pictures, and where their words stand. */
interface BookPages : Closeable { val count: Int; suspend fun render(index: Int, width: Int, crop: Boolean = false): PageImage }
interface BookWords : Closeable { suspend fun page(page: Int, text: String): PageSeen? }
/** How a book's file is opened. A test puts pages of its own here: the machine it runs on has no reader of PDF files. */
object Opening { var pages: (android.content.Context, File) -> BookPages = { c, f -> if (Epub.isOne(f)) EpubPages.open(c, f) else PdfPages(f) }; var words: (android.content.Context, File) -> BookWords = { c, f -> if (Epub.isOne(f)) EpubPages.open(c, f) else PageWords(c, f) } }

/** Draws a book's pages, one at a time, with a small memory so that turning back is instant. */
class PdfPages(file: File) : BookPages {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try { PdfRenderer(pfd) } catch (e: Throwable) { pfd.close(); throw e }
    private val lock = Mutex()
    private var closed = false
    override val count: Int = renderer.pageCount
    private val cache = object : LruCache<String, PageImage>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: PageImage) = value.bitmap.byteCount
    }

    override suspend fun render(index: Int, width: Int, crop: Boolean): PageImage {
        val key = "$index:$width:$crop"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val full = lock.withLock {
                check(!closed) { "closed" }
                renderer.openPage(index).use { page ->
                    val h = (width.toLong() * page.height / page.width).toInt().coerceIn(1, width * 4)
                    Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).also { b ->
                        b.eraseColor(Color.WHITE)
                        page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            (if (crop) cutEdges(full) else PageImage(full)).also { cache.put(key, it) }
        }
    }

    /** A page being drawn is finished first: closing under it would crash the phone's own renderer. */
    override fun close() {
        CoroutineScope(Dispatchers.IO).launch { lock.withLock { closed = true; runCatching { renderer.close() }; runCatching { pfd.close() } } }
    }

    companion object {
        fun cutEdges(src: Bitmap): PageImage {
            val r = contentRect(src) ?: return PageImage(src)
            if (r.width() < src.width * 0.3f || r.height() < src.height * 0.3f) return PageImage(src)
            return PageImage(Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height()), r.top.toFloat() / src.height, r.bottom.toFloat() / src.height, r.left.toFloat() / src.width, r.right.toFloat() / src.width)
        }

        /**
         * The block that holds the page's text. Ink is counted row by row and column by column; runs of ink close to
         * each other are joined, and faint runs at the page's outer edge are dropped. So the thin printer's
         * crop marks and the file name a typesetter leaves in the corner do not stop the margins from being cut.
         */
        fun contentRect(b: Bitmap): Rect? {
            val w = b.width; val h = b.height
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            fun ink(c: Int) = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) < 600
            val rows = IntArray(h)
            for (y in 0 until h) { val o = y * w; for (x in 0 until w) if (ink(px[o + x])) rows[y]++ }
            fun span(counts: IntArray, gap: Int): IntRange? {
                val total = counts.sum(); if (total == 0) return null
                val runs = ArrayList<IntArray>()       // start, end, ink
                var i = 0
                while (i < counts.size) {
                    if (counts[i] == 0) { i++; continue }
                    val last = runs.lastOrNull()
                    if (last != null && i - last[1] <= gap) { last[1] = i; last[2] += counts[i] } else runs.add(intArrayOf(i, i, counts[i]))
                    i++
                }
                // a run in the outer 8% of the page with little ink is a printer's mark or a file name, not the book
                val edge = (counts.size * 0.08f).toInt()
                val kept = runs.filter { it[2] * 20 >= total || (it[0] > edge && it[1] < counts.size - 1 - edge) }
                if (kept.isEmpty()) return null
                return kept.minOf { it[0] }..kept.maxOf { it[1] }
            }
            val ry = span(rows, (h * 0.03f).toInt().coerceAtLeast(2)) ?: return null
            // columns are counted only over the rows kept, so marks above or below the text do not widen it
            val cols = IntArray(w)
            for (y in ry) { val o = y * w; for (x in 0 until w) if (ink(px[o + x])) cols[x]++ }
            val rx = span(cols, (w * 0.03f).toInt().coerceAtLeast(2)) ?: return null
            val top = ry.first; val bottom = ry.last; val left = rx.first; val right = rx.last
            if (top >= bottom || left >= right) return null
            val pad = (w * 0.02f).toInt()
            return Rect((left - pad).coerceAtLeast(0), (top - pad).coerceAtLeast(0),
                (right + pad).coerceAtMost(w), (bottom + pad).coerceAtMost(h))
        }
    }
}
