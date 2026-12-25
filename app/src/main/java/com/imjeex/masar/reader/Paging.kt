package com.imjeex.masar.reader

import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** One screen of text: a slice [start, end) of a book page's text. */
data class Chunk(val page: Int, val start: Int, val end: Int) {
    fun holds(page: Int, offset: Int) = page == this.page && offset >= start && (offset < end || start == end)
}

/**
 * Cuts one page's text into slices that fit the screen exactly. A paragraph with any Arabic in it runs from the right:
 * going by its first letter, a slice that happens to begin with an English word would flip its direction.
 */
fun cutPage(page: Int, text: String, paint: TextPaint, width: Int, height: Int, spacing: Float): List<Chunk> {
    if (text.isBlank() || width <= 0 || height <= 0) return listOf(Chunk(page, 0, text.length))
    val l = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setLineSpacing(0f, spacing).setIncludePad(true)
        .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        .apply { if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true) }
        .setTextDirection(TextDirectionHeuristics.ANYRTL_LTR).build()
    val out = ArrayList<Chunk>()
    var first = 0
    while (first < l.lineCount) {
        val top = l.getLineTop(first); var last = first
        while (last + 1 < l.lineCount && l.getLineBottom(last + 1) - top <= height) last++
        out += Chunk(page, l.getLineStart(first), l.getLineEnd(last))
        first = last + 1
    }
    return out
}

/** The whole book, cut on all of the phone's cores. */
suspend fun cutBook(texts: List<String>, paint: () -> TextPaint, width: Int, height: Int, spacing: Float): List<Chunk> = withContext(Dispatchers.Default) {
    val parts = Runtime.getRuntime().availableProcessors().coerceIn(1, 6)
    val size = (texts.size + parts - 1) / parts
    texts.indices.chunked(size.coerceAtLeast(1)).map { part -> async { val p = paint(); part.flatMap { ensureActive(); cutPage(it, texts[it], p, width, height, spacing) } } }.awaitAll().flatten()
}

/** The screen that shows this place of the book. */
fun List<Chunk>.at(page: Int, offset: Int): Int {
    val i = indexOfFirst { it.page == page && (offset < it.end || it.start == it.end) }
    return if (i >= 0) i else indexOfLast { it.page <= page }.coerceAtLeast(0)
}
