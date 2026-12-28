package com.imjeex.masar.pdf

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/** A place on a page, each side as a part of the page's width or height from its top left corner. */
data class Spot(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun with(o: Spot) = Spot(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
}

/** Which words of the book's text stand where on its original page: so the voice, the marker and the nail work on the page itself. */
class PageMap(text: String, words: List<Triple<String, Int, Spot>>) {
    /** A word of the page: its line, its place, and where it is in the text, or -1. */
    private class W(val line: Int, val spot: Spot, var start: Int = -1, var end: Int = -1)
    private val list = words.map { W(it.second, it.third) }
    val empty get() = list.none { it.start >= 0 }

    init {
        fun bare(s: String) = s.filter { it.isLetterOrDigit() }
        val keys = words.map { bare(it.first) }; var j = 0
        for (m in WORD.findAll(text)) {
            val k = bare(m.value); if (k.isEmpty()) continue
            // the text and the page may differ in a word here and there: the next one that is the same is looked for close by
            val at = (j until minOf(list.size, j + 14)).firstOrNull { keys[it] == k } ?: continue
            list[at].start = m.range.first; list[at].end = m.range.last + 1; j = at + 1
        }
    }

    /** The place in the text of the word nearest to a touch, wherever it is. */
    fun near(x: Float, y: Float): Int? = stroke(x, y, x, y)?.first
    /** Where the text begins at a height of the page, from its top (0) down. */
    fun from(y: Float): Int = list.filter { it.start >= 0 }.let { l -> l.filter { it.spot.top >= y - .001f }.minByOrNull { it.start } ?: l.maxByOrNull { it.start } }?.start ?: 0
    /** The word nearest to a touch, when the touch is on or beside a line. */
    fun word(x: Float, y: Float): IntRange? = stroke(x, y, x, y)?.takeIf { r -> val s = spots(r.first, r.last + 1).firstOrNull() ?: return null; val h = s.bottom - s.top; y > s.top - h * .6f && y < s.bottom + h * .6f }

    /** What to paint for the text from [start] to [end]: one piece for each line. */
    fun spots(start: Int, end: Int): List<Spot> {
        val a = list.indexOfFirst { it.start >= 0 && it.end > start && it.start < end }; if (a < 0) return emptyList()
        val b = list.indexOfLast { it.start >= 0 && it.end > start && it.start < end }
        return list.subList(a, b + 1).groupBy { it.line }.values.map { l -> l.map { it.spot }.reduce { x, y -> x.with(y) } }
    }

    /** The text under a stroke from one point to another. It stays on its line unless the finger clearly left it. */
    fun stroke(x1: Float, y1: Float, x2: Float, y2: Float): IntRange? {
        val a = beside(x1, y1) ?: return null; val h = list[a].spot.let { it.bottom - it.top }
        val b = beside(x2, if (kotlin.math.abs(y2 - y1) < h * 1.1f) (list[a].spot.top + list[a].spot.bottom) / 2 else y2) ?: return null
        val l = list.subList(minOf(a, b), maxOf(a, b) + 1).filter { it.start >= 0 }; if (l.isEmpty()) return null
        return l.minOf { it.start } until l.maxOf { it.end }
    }
    /** The place in the text that was touched, or -1 between the words. */
    fun at(x: Float, y: Float): Int = list.firstOrNull { x in it.spot.left..it.spot.right && y in it.spot.top..it.spot.bottom }?.start ?: -1

    private fun beside(x: Float, y: Float): Int? {
        if (list.isEmpty()) return null
        fun away(v: Float, a: Float, b: Float) = if (v < a) a - v else if (v > b) v - b else 0f
        val line = list.minBy { away(y, it.spot.top, it.spot.bottom) }.line
        return list.indices.filter { list[it].line == line }.minByOrNull { away(x, list[it].spot.left, list[it].spot.right) }
    }
    private companion object { val WORD = Regex("\\S+") }
}

/** A page's words with their places, the book's text on them, and whether that text reads as words at all: [sound] false, and another letter would show nonsense. */
class PageSeen(val words: List<WordAt>, val map: PageMap, val sound: Boolean)

/** Opens a book's file to see where its words stand. One page at a time, the last few remembered. */
class PageWords(private val ctx: Context, private val file: File) : BookWords {
    private val lock = Mutex(); private var layer: TextLayer? = null; private var plain: TextLayer? = null; private var opened = false; private var closed = false
    private val copy = File(ctx.cacheDir, "plain-${System.nanoTime()}.pdf")
    private val seen = LruCache<Pair<Int, Int>, PageSeen>(12)

    /** Null when the page has no words, or they cannot be read. */
    override suspend fun page(page: Int, text: String): PageSeen? {
        if (text.isBlank()) return null
        val key = page to text.hashCode(); seen.get(key)?.let { return it }
        return withContext(Dispatchers.IO) { lock.withLock { runCatching {
            if (closed) return@runCatching null
            if (!opened) { opened = true; layer = TextLayer(ctx, file); if (PlainCopy.make(file, copy)) plain = runCatching { TextLayer(ctx, copy) }.getOrNull() }
            val l = layer ?: return@runCatching null
            val words = whole(l.words(page, TextLayer.best(l, plain, page)), text); val arabic = words.any { it.rtl }
            PageSeen(words, PageMap(text, words.map { Triple(it.text, it.line, it.spot) }), !TextLayer.garbled(text) && (!arabic || Lexicon.strange(words.map { it.text }) < .12)).also { seen.put(key, it) }.takeIf { !it.map.empty }
        }.getOrNull() } }
    }
    override fun close() { CoroutineScope(Dispatchers.IO).launch { lock.withLock { closed = true; layer?.close(); plain?.close(); copy.delete() } } }
}
