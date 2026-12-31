package com.imjeex.masar.epub

import java.text.Bidi

/** How wide letters are. The page is counted in its own units, the same on every phone. */
interface Ruler { fun width(text: String, start: Int, end: Int, rtl: Boolean, style: Style, title: Int): Float }

/** A line on a page: letters [start] until [end] of a block. A picture has [start] -1 and its height in [end]. [y]: its top. */
class Line(val block: Int, val start: Int, val end: Int, val y: Float, val first: Boolean, val last: Boolean)

/** A piece of one word, in one style and one direction, where it is drawn. [word]: which word of its line. */
class Piece(val start: Int, val end: Int, val x: Float, val width: Float, val rtl: Boolean, val style: Style, val word: Int)

/**
 * A book of flowing words cut into pages, once, when it comes in. A page is always the same page after that: its words, his marks on them and his place do not
 * move with the phone or its letters. Every word's place is known exactly, so the voice, the marker and the nail stand on it as they do on a page of a PDF.
 */
class Layout(val blocks: List<Block>, val rtl: Boolean, private val ruler: Ruler, /** a picture's width and height, or null when it cannot be shown */ private val picture: (String) -> Pair<Int, Int>?) {
    private val inner = WIDTH - 2 * SIDE; private val tall = HEIGHT - TOP - BOTTOM

    fun inset(b: Block) = b.inset * LETTER
    /** Is this block written from the right? Its own first letters say it, else the book. */
    fun right(b: Block): Boolean { for (c in b.text) when (Character.getDirectionality(c)) { Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true; Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false }; return rtl }
    private fun styleAt(b: Block, i: Int) = b.spans.firstOrNull { i >= it.start && i < it.end }?.style ?: PLAIN
    fun size(b: Block) = LETTER * when (b.title) { 0 -> 1f; 1 -> 1.5f; 2 -> 1.25f; else -> 1.12f }
    fun height(b: Block): Float { val most = if (b.title > 0) 1f else (b.spans.maxOfOrNull { if (it.style.lift == 0) it.style.size else 1f } ?: 1f).coerceAtLeast(1f); return size(b) * most * (if (b.title > 0) 1.6f else LEADING) }

    /** The runs of one style and one direction in a part of the block. */
    private fun runs(b: Block, from: Int, to: Int, levels: IntArray): List<Triple<Int, Int, Style>> { val out = ArrayList<Triple<Int, Int, Style>>(); var i = from
        while (i < to) { val s = styleAt(b, i); val l = levels[i]; var j = i + 1; while (j < to && levels[j] == l && styleAt(b, j) == s) j++; out.add(Triple(i, j, s)); i = j }; return out }
    private fun levels(b: Block): IntArray { val r = right(b); val bidi = Bidi(b.text, if (r) Bidi.DIRECTION_RIGHT_TO_LEFT else Bidi.DIRECTION_LEFT_TO_RIGHT); return IntArray(b.text.length) { bidi.getLevelAt(it) } }
    private fun wide(b: Block, from: Int, to: Int, lv: IntArray): Float { var w = 0f; for ((s, e, st) in runs(b, from, to, lv)) w += ruler.width(b.text, s, e, lv[s] % 2 == 1, st, b.title); return w }
    private fun space(b: Block) = size(b) * .26f

    /** Where the block's lines begin and end. */
    fun lines(b: Block): List<IntRange> {
        val lv = levels(b); val room = inner - inset(b); val gap = space(b); val out = ArrayList<IntRange>(); var from = -1; var end = 0; var w = if (b.indent) LETTER * 1.2f else 0f
        fun close() { if (from >= 0) out.add(from until end); from = -1; w = 0f }
        for (m in WORD.findAll(b.text)) { var s = m.range.first; val e = m.range.last + 1
            if (from >= 0 && b.text.substring(end, s).contains('\n')) close()
            var x = wide(b, s, e, lv); if (from >= 0 && w + gap + x > room) close()
            // a word longer than a line, an address of the web, is cut where the line ends
            while (from < 0 && x > room) { var n = e - 1; while (n > s + 1 && wide(b, s, n, lv) > room) n--; if (Character.isLowSurrogate(b.text[n])) n--; if (n <= s) break; out.add(s until n); s = n; x = wide(b, s, e, lv); w = 0f }
            if (from < 0) { from = s; w += x } else w += gap + x
            end = e }
        close(); return out
    }

    /** The words of a line, each where it stands. */
    fun place(b: Block, l: Line): List<Piece> {
        val lv = levels(b); val r = right(b); val words = WORD.findAll(b.text.substring(0, l.end), l.start).map { it.range.first to it.range.last + 1 }.toList(); if (words.isEmpty()) return emptyList()
        class P(val s: Int, val e: Int, val st: Style, val w: Float, val word: Int, val level: Int)
        val all = words.flatMapIndexed { i, (s, e) -> runs(b, s, e, lv).map { (x, y, st) -> P(x, y, st, ruler.width(b.text, x, y, lv[x] % 2 == 1, st, b.title), i, lv[x]) } }
        val used = all.sumOf { it.w.toDouble() }.toFloat(); val first = if (b.indent && l.first) LETTER * 1.2f else 0f; val room = inner - inset(b) - first; val gaps = words.size - 1; var gap = space(b)
        val full = b.align == Align.FULL && b.title == 0 && !l.last && gaps > 0 && used + gaps * gap > room * .72f; if (full) gap = (room - used) / gaps
        val whole = used + gaps * gap; val order = all.toTypedArray<Any>(); Bidi.reorderVisually(ByteArray(all.size) { all[it].level.toByte() }, 0, order, 0, all.size)
        // from the left: the beginning of a line is on its right in a block written from the right
        val lead = when (b.align) { Align.CENTER -> (room - whole) / 2; Align.END -> room - whole; else -> 0f }.coerceAtLeast(0f)
        var x = SIDE + if (r) room - whole - lead else inset(b) + first + lead; val out = ArrayList<Piece>(); var was: P? = null
        for (o in order) { val p = o as P; if (was != null && was.word != p.word) x += gap; out.add(Piece(p.s, p.e, x, p.w, p.level % 2 == 1, p.st, p.word)); x += p.w; was = p }
        return out
    }

    /** The whole book, page after page. */
    fun pages(alive: () -> Unit = {}): List<List<Line>> {
        val out = ArrayList<List<Line>>(); var page = ArrayList<Line>(); var y = 0f
        fun turn() { if (page.isNotEmpty()) out.add(page); page = ArrayList(); y = 0f }
        blocks.forEachIndexed { i, b -> alive()
            if (i > 0 && blocks[i - 1].part != b.part) turn()
            val gap = if (page.isEmpty()) 0f else if (b.title > 0) LETTER * 1.3f else if (b.image != null || blocks[i - 1].image != null) LETTER * .8f else if (blocks[i - 1].title > 0) LETTER * .7f else LETTER * .45f
            if (b.image != null) { val (w, h) = picture(b.image)?.takeIf { it.first > 0 && it.second > 0 } ?: return@forEachIndexed
                // alone in its file it has the page to itself; in the middle of words it is as wide as they are, unless it is a small one
                val alone = blocks.getOrNull(i - 1)?.part != b.part && blocks.getOrNull(i + 1)?.part != b.part; val k = if (alone) minOf(WIDTH / w, HEIGHT / h) else minOf(inner / w, tall * .8f / h, 3f); val high = h * k
                if (y + gap + high > tall && !alone) turn(); val top = if (alone) (HEIGHT - high) / 2 - TOP else y + if (page.isEmpty()) 0f else gap; page.add(Line(i, -1, high.toInt(), top, true, true)); y = top + high; return@forEachIndexed }
            if (b.rule) { if (page.isNotEmpty()) { if (y + LETTER * 2 > tall) turn() else { page.add(Line(i, -2, 0, y + LETTER, true, true)); y += LETTER * 1.6f } }; return@forEachIndexed }
            val h = height(b); val ls = lines(b); if (ls.isEmpty()) return@forEachIndexed; y += gap
            // a title does not stand at the foot of a page without what it is the title of, and no line of a paragraph stands alone
            val next = if (b.title > 0) blocks.getOrNull(i + 1)?.takeIf { it.part == b.part && it.image == null && !it.rule }?.let { LETTER * .7f + height(it) * 2 } ?: 0f else 0f
            if (page.isNotEmpty() && y + (if (b.title > 0) h * ls.size + next else h * minOf(2, ls.size)) > tall) turn()
            ls.forEachIndexed { n, r -> if (y + h > tall || ls.size > 3 && n == ls.size - 2 && y + 2 * h > tall) turn()
                val ended = n == ls.size - 1 || b.text.substring(r.last + 1, ls[n + 1].first).contains('\n'); page.add(Line(i, r.first, r.last + 1, y, n == 0, ended)); y += h } }
        turn(); return out
    }

    /** The words of a page as the rest of the app reads them: a block is a line of its own. */
    fun text(page: List<Line>): String { val sb = StringBuilder(); for ((i, l) in parts(page)) { if (sb.isNotEmpty()) sb.append('\n'); sb.append(blocks[i].text.substring(l.first, l.last + 1).replace('\n', ' ')) }; return sb.toString() }
    /** Which part of which block a page holds, in order. */
    fun parts(page: List<Line>): List<Pair<Int, IntRange>> = page.filter { it.start >= 0 }.groupBy { it.block }.map { (i, l) -> i to (l.first().start until l.last().end) }

    companion object {
        /** A page: as wide as a phone counts itself (360) three times over, and as high as leaves nothing of it off a phone's screen. */
        const val WIDTH = 1080f; const val HEIGHT = 1944f; const val SIDE = 72f; const val TOP = 96f; const val BOTTOM = 84f; const val LETTER = 58f; const val LEADING = 1.62f
        private val PLAIN = Style(); private val WORD = Regex("\\S+")
    }
}
