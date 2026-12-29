package com.imjeex.masar.pdf

import java.text.Normalizer
import kotlin.math.abs

/** One character of a page as the file gives it, and its box. */
class Glyph(val c: Char, val l: Float, val r: Float, val bot: Float, val top: Float)

/**
 * The words of an Arabic page, read from where its letters stand on the paper.
 *
 * What a PDF says about the order of its letters depends on the program that made it: words come out turned round,
 * cut after every letter that does not join, or with لا as ال. Where the letters stand is always true, since that is
 * what is seen: from right to left they make the word, and only a real gap ends it.
 */
object PlacedText {
    /** [boxes]: for every character of [text], the box it stands in (left, right, bottom, top), or null. */
    class Row(val text: String, val left: Float, val right: Float, val y: Float, val rtl: Boolean, val size: Float, val boxes: List<FloatArray?>) {
        /** The line its letters stand on. */
        val base: Float by lazy {
            fun low(set: (Char) -> Boolean) = text.indices.mapNotNull { i -> boxes[i]?.takeIf { b -> set(text[i]) && b[3] - b[2] > size * .3f }?.get(2) }.sorted()
            val l = low { it in "ادذأآهةكطظبتث" }.ifEmpty { low { it.isLetterOrDigit() } }.ifEmpty { boxes.filterNotNull().map { it[2] }.sorted() }
            if (l.isEmpty()) y else l[l.size / 2]
        }
    }

    private const val LAM = 'ل'
    private const val ALEFS = "اأإآ"
    fun mark(c: Char) = c in '\u064B'..'\u0652' || c == '\u0670'
    private fun control(c: Char) = c in "\u200F\u200E\u202A\u202B\u202C\u2066\u2067\u2068\u2069\r\n\uFEFF"
    private fun lost(c: Char) = c == '\uFFFE' || c == '\uFFFF' || c == '\uFFFD'
    private fun number(c: Char) = c in '0'..'9' || c in '\u0660'..'\u0669' || c in '\u06F0'..'\u06F9'
    private fun western(c: Char) = number(c) || (c.code < 0x250 && c.isLetter())
    private const val JOINING = "بتثجحخسشصضطظعغفقكلمنهيئـ"
    private const val INSIDE = ".,:/-_@+'’٫٬"

    /**
     * How a file names two letters that are drawn as one: in the order they are read, or turned. It keeps to one way where its line runs as it is read, and to one,
     * maybe the other, where it runs from left to right. [reading] and [across]: are they turned there? Null where that is not known. [opens]: does this bracket open, whatever its name says?
     */
    class Habit(val reading: Boolean? = null, val across: Boolean? = null, val opens: Map<Char, Boolean> = emptyMap())

    /** Something that stands on the line: a letter with its marks, or a stretch ([c] is 0) that only fills its place. */
    private class Item(val c: Char, val l: Float, val r: Float, val bot: Float, val top: Float, val at: Int, val word: Int, val loose: Boolean = false, val tan: Boolean = false, val way: Int = 0, val lean: Float = 0f, val space: Int = 0) { val marks = ArrayList<Char>(); /** where each mark is drawn */ val over = HashMap<Char, Glyph>(); val mid get() = (l + r) / 2 }
    private class Band(var y: Float, var n: Int = 0) { val items = ArrayList<Item>(); val marks = ArrayList<Pair<Glyph, Int>>() }

    /** Letters (and marks) drawn as one shape: a file gives each an equal part of its width, side by side in any order, though they are not beside each other at all. Each stands in the whole of it. */
    private fun joined(raw: List<Glyph>): List<Glyph> {
        fun one(g: Glyph) = g.r > g.l && g.c != '\u0640' && (TextLayer.isArabicLetter(g.c) || mark(g.c))
        fun alike(a: Glyph, b: Glyph) = one(b) && a.c != b.c && abs((b.r - b.l) - (a.r - a.l)) < .03f && abs(a.top - b.top) < .01f && abs(a.bot - b.bot) < .01f
        val out = raw.toMutableList(); val done = BooleanArray(raw.size)
        for (i in raw.indices) {
            if (done[i] || !one(raw[i])) continue
            val group = arrayListOf(i); var l = raw[i].l; var r = raw[i].r; var more = true
            while (more) { more = false
                for (k in i + 1..minOf(i + 8, raw.size - 1)) if (!done[k] && k !in group && alike(raw[i], raw[k]) && (abs(raw[k].l - r) < .03f || abs(raw[k].r - l) < .03f)) { group.add(k); l = minOf(l, raw[k].l); r = maxOf(r, raw[k].r); more = true }
            }
            if (group.size > 1) for (k in group) { done[k] = true; out[k] = Glyph(raw[k].c, l, r, raw[k].bot, raw[k].top) }
        }
        return out
    }
    /** Which way the file's letters run around the shape that the letter at [i] is part of: 1 as they are read, 2 from left to right, 0 when it cannot be told. */
    private fun way(raw: List<Glyph>, i: Int): Int {
        val g = raw[i]; fun one(k: Int) = raw.getOrNull(k)?.takeIf { TextLayer.isArabicLetter(it.c) && !mark(it.c) && it.r > it.l }
        fun next(step: Int): Glyph? { var k = i + step; var n = 0; while (n++ < 6) { val o = raw.getOrNull(k) ?: return null; if (o.c == '\n' || o.c == '\r') return null; one(k)?.let { if (it.l != g.l || it.r != g.r) return it }; k += step }; return null }
        val m = g.l + g.r; val a = next(-1)?.let { it.l + it.r - m }; val b = next(1)?.let { m - it.l - it.r }
        val s = (a?.let { if (it > 0) 1 else -1 } ?: 0) + (b?.let { if (it > 0) 1 else -1 } ?: 0)
        return if (s > 0) 1 else if (s < 0) 2 else 0
    }

    /** Which [Habit] makes the most words of these pages. */
    fun habit(pages: List<List<Glyph>>): Habit {
        fun cost(h: Habit) = Lexicon.weigh(pages.flatMap { p -> rows(p, h).map { it.text } }).first
        val none = cost(Habit()); var best = Habit()
        fun pick(make: (Boolean) -> Habit): Boolean? { val straight = cost(make(false)); val turned = cost(make(true)); return if (abs(straight - turned) < 8f || minOf(straight, turned) > none) null else turned < straight }
        best = Habit(pick { Habit(it, null) }, null); val r = best.reading
        return Habit(r, pick { Habit(r, it) }, opens(pages))
    }
    /** A bracket opens when the letter that touches it is on its left. A font draws one name in one way, so what most of them do, all do. */
    private fun opens(pages: List<List<Glyph>>): Map<Char, Boolean> {
        val n = HashMap<Char, IntArray>()
        for (p in pages) for (i in p.indices) if (p[i].c in BRACKETS) { val g = p[i]
            val by = listOfNotNull(p.getOrNull(i - 1), p.getOrNull(i + 1)).filter { TextLayer.isArabicLetter(it.c) && !mark(it.c) && it.r > it.l }.map { it.l + it.r < g.l + g.r }.distinct()
            if (by.size == 1) n.getOrPut(g.c) { IntArray(2) }[if (by[0]) 1 else 0]++ }
        return n.filterValues { it.sum() >= 8 && it.max() >= it.sum() * .9f }.mapValues { it.value[1] > it.value[0] }
    }

    fun rows(given: List<Glyph>, habit: Habit = Habit()): List<Row> {
        val raw = joined(given)
        val sizes = raw.filter { TextLayer.isArabicLetter(it.c) && !mark(it.c) }.ifEmpty { raw.filter { it.c.isLetterOrDigit() } }.map { it.top - it.bot }.sorted()
        val tall = if (sizes.isEmpty()) 1f else sizes[(sizes.size * .85f).toInt().coerceAtMost(sizes.size - 1)].coerceAtLeast(1f)
        /** A letter and its mark that share one small box, cut in two: the letter is somewhere there, wider than it says. */
        fun loose(i: Int): Boolean { val g = raw[i]
            // in some fonts the dots are drawn by themselves, and the letter has only their box to its name
            if (g.c in "بتثجخذزشضظغفقنية" && g.top - g.bot < tall * .3f) return true
            return (-8..8).any { d -> d != 0 && raw.getOrNull(i + d)?.let { m -> mark(m.c) && m.l == g.l && m.r == g.r && m.top == g.top } == true } || (-2..2).any { d -> d != 0 && raw.getOrNull(i + d)?.let { m -> mark(m.c) && abs(m.top - g.top) < .05f && abs(m.bot - g.bot) < .05f && abs(m.l + m.r - g.l - g.r) < tall * 1.4f } == true } }
        /** How far the line is from a box that is only a mark's: up from a kasra, down from the others. */
        fun lean(i: Int): Float { val g = raw[i]; if (g.top - g.bot > tall * .6f) return 0f
            val m = (-8..8).mapNotNull { d -> raw.getOrNull(i + d)?.takeIf { mark(it.c) && it.l == g.l && it.r == g.r && it.top == g.top } }
            return if (m.isEmpty()) 0f else if (m.all { it.c in "\u0650\u064D" }) tall * .7f else tall * -.6f }
        val letters = ArrayList<Item>(); var word = 0; var space = 0
        for ((i, g) in raw.withIndex()) {
            val h = g.top - g.bot; val w = g.r - g.l; val none = '\u0000'
            if (g.c == '\r' || g.c == '\n') word++
            if (control(g.c)) continue
            // a mark takes up room too, and in some files the letter under it has only the mark's box to its name
            if (mark(g.c)) { if (w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word, true, lean = lean(i))); continue }
            if (lost(g.c) || g.c == '\u0640') { if (w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)); continue }
            // a "space" that has ink is a stretched line between two letters
            if (g.c.isWhitespace()) { space++; if (h > .3f && w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)).also { if (raw.getOrNull(i - 1)?.let { it.l == g.l && it.r == g.r } == true) word++ } else if (raw.getOrNull(i + 1)?.let { mark(it.c) && it.c !in "\u064E\u064F\u0650" } != true) word++; continue }
            if (w <= 0 && h <= 0) continue
            // and so is a flat sign of any name that stands between two Arabic letters
            if ((g.c == '_' || g.c.isLetterOrDigit() && !TextLayer.isArabicLetter(g.c)) && h < tall * .22f && w > 0) { letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)); continue }
            for (c in Normalizer.normalize(g.c.toString(), Normalizer.Form.NFKC)) if (!c.isWhitespace()) letters.add(Item(c, g.l, g.r, g.bot, g.top, i, word, loose(i), (-2..2).any { d -> raw.getOrNull(i + d)?.c?.let { m -> m in "\u064B\u064C\u064D" } == true }, if (raw.getOrNull(i - 1)?.let { it.l == g.l && it.r == g.r } == true || raw.getOrNull(i + 1)?.let { it.l == g.l && it.r == g.r } == true) way(raw, i) else 0, lean(i), space))
        }
        // a hamza that is drawn by itself, over or under a letter that has its place already: the two are one letter
        run { val at = HashMap<Int, ArrayList<Item>>(); for (x in letters) if (x.c in "اأإآوؤ" && x.top - x.bot > tall * .45f) at.getOrPut((x.mid / tall).toInt()) { ArrayList() }.add(x)
            for (x in letters.filter { it.c in "أإآؤ" && it.top - it.bot <= tall * .45f }) for (k in -1..1) at[(x.mid / tall).toInt() + k]?.firstOrNull { o ->
                x.c in "أإآ" == o.c in "اأإآ" && minOf(o.r, x.r) - maxOf(o.l, x.l) > .5f * minOf(o.r - o.l, x.r - x.l) && x.bot < o.top + tall * .4f && x.top > o.bot - tall * .4f }?.let { o ->
                val k2 = letters.indexOf(o); letters.remove(x); if (k2 >= 0 && o.c in "او") { val n = Item(x.c, o.l, o.r, o.bot, o.top, o.at, o.word, o.loose, o.tan, o.way, o.lean, o.space); letters[letters.indexOf(o)] = n } } }
        // dots that carry the name of a letter which is there already
        run { val gone = letters.indices.filter { i -> val x = letters[i]; x.loose && x.c != '\u0000' && x.top - x.bot < tall * .3f && (-6..6).any { d -> letters.getOrNull(i + d)?.let { o -> o !== x && o.c == x.c && !o.loose && minOf(o.r, x.r) - maxOf(o.l, x.l) > .5f * (x.r - x.l) && abs(o.mid - x.mid) < tall && x.bot < o.top + tall * .5f && x.top > o.bot - tall * .5f } == true } }.map { letters[it] }.toSet(); letters.removeAll(gone) }
        if (letters.none { it.c != '\u0000' }) return emptyList()

        // lines: by height on the page, whatever order the file has them in
        val bands = ArrayList<Band>()
        fun near(y: Float, h: Float) = bands.minByOrNull { abs(it.y - y) }?.takeIf { abs(it.y - y) <= maxOf(tall, h) * .62f }
        var last: Band? = null; var lastWord = -1; val home = HashMap<Int, Band>()
        for (x in letters) if (x.c != '\u0000' && !x.loose) {
            val h = x.top - x.bot; val y = (x.top + x.bot) / 2
            // a hamza or a cut-off tail has a small box high or low, but its word stays on its line
            val b = last?.takeIf { abs(it.y - y) <= maxOf(tall, h) * (if (h < tall * .6f && x.word == lastWord) 1.25f else .5f) } ?: near(y, h) ?: Band(y).also { bands.add(it) }
            if (h > tall * .3f) { b.n++; b.y += (y - b.y) / minOf(b.n, 40) }
            b.items.add(x); home[x.at] = b; last = b; lastWord = x.word
        }
        // the low tail of a ي that is cut off from its word fills a hole in the line above it: it is no line of its own
        for (b in bands.sortedBy { it.items.size }) {
            val to = bands.filter { it !== b && it.items.size > b.items.size && abs(it.y - b.y) < tall * .95f }.minByOrNull { abs(it.y - b.y) } ?: continue
            if (b.items.any { x -> to.items.any { minOf(it.r, x.r) - maxOf(it.l, x.l) > tall * .3f } }) continue
            to.items.addAll(b.items); b.items.forEach { home[it.at] = to }; b.items.clear()
        }
        bands.removeAll { it.items.isEmpty() }
        // what has no true box of its own stands where the rest of its word does
        val words = letters.filter { it.at in home }.groupBy { it.word }
        for (x in letters) if (x.c == '\u0000' || x.loose) {
            val y = (x.top + x.bot) / 2
            val b = (if (x.lean != 0f) near(y + x.lean, tall) else null) ?: words[x.word]?.filter { abs(it.mid - x.mid) < tall * 6 }?.minByOrNull { abs(it.at - x.at) }?.let { home[it.at] }?.takeIf { abs(it.y - y) <= tall * 1.6f } ?: near(y - tall * .3f, tall * 1.6f) ?: (if (x.c == '\u0000') null else Band(y).also { bands.add(it) }) ?: continue
            b.items.add(x); home[x.at] = b
        }
        for ((i, g) in raw.withIndex()) {
            if (mark(g.c)) home[i]?.marks?.add(g to i)
        }

        val pairs = pairs(raw); val out = ArrayList<Pair<Int, Row>>()
        for (b in bands) {
            if (b.items.none { it.c != '\u0000' }) continue
            // columns, or a page number at the far side, are lines of their own
            val sorted = b.items.sortedByDescending { it.mid }; val parts = ArrayList<MutableList<Item>>(); var edge = Float.MAX_VALUE
            // and so is a side note: the file wrote whole lines between the letters on the two sides of a wide gap
            fun apart(a: Item, x: Item): Boolean { if (edge - x.r < tall * .8f || a.c == '\u0000' || x.c == '\u0000') return false; var n = 0; for (k in minOf(a.at, x.at) + 1 until maxOf(a.at, x.at)) if (home[k].let { it != null && it !== b } && ++n > 20) return true; return false }
            for (x in sorted) { if (parts.isEmpty() || edge - x.r > tall * 6 || apart(parts.last().last(), x)) parts.add(ArrayList()); if (parts.last().isEmpty()) edge = x.l; parts.last().add(x); edge = minOf(edge, x.l) }
            for (p in parts) row(p, b, tall, pairs, habit)?.let { out.add(p.minOf { x -> x.at } to it) }
        }
        val rows = out.sortedBy { it.first }.map { it.second }
        // the tops of a line that the page's edge cuts off leave a few lone letters behind
        return if (rows.size < 4) rows else rows.filter { r -> !r.rtl || r.text.any { it.isDigit() } || r.text.split(' ').any { w -> w.count { it.isLetter() } > 1 } }
    }

    /** Two letters drawn as one share a box, and a file names them in either order. True when [b] is the one read first. Null when the letters themselves do not tell. */
    private fun turnedPair(a: Char, b: Char): Boolean? = when {
        !TextLayer.isArabicLetter(a) || !TextLayer.isArabicLetter(b) -> false
        b == LAM && a in ALEFS -> true
        a == LAM && b in ALEFS -> false
        a in "ىة" -> true
        b in "ىة" -> false
        a in SECOND && b !in SECOND -> true
        b in SECOND && a !in SECOND -> false
        else -> null
    }
    /** The letters that come second when two are drawn as one: في, لم, نج, ير. */
    private const val SECOND = "يمجحخرزن"
    /** What a page tells about its double letters: how often one letter follows another where each has a place of its own, and whether the sure pairs come turned. */
    private class Pairs(val follow: Map<String, Int>, val turned: Boolean) { fun turn(a: Char, b: Char): Boolean = turnedPair(a, b) ?: run { val x = follow["" + a + b] ?: 0; val y = follow["" + b + a] ?: 0; if (maxOf(x, y) >= 3 && maxOf(x, y) >= 3 * minOf(x, y)) y > x else turned } }
    private fun pairs(raw: List<Glyph>): Pairs {
        val n = HashMap<String, Int>(); var yes = 0; var no = 0
        for (i in 0 until raw.size - 1) { val a = raw[i]; val b = raw[i + 1]; if (!a.c.isLetter() || !b.c.isLetter()) continue
            if (a.l == b.l && a.r == b.r) { when (turnedPair(a.c, b.c)) { true -> yes++; false -> no++; null -> {} } }
            else { val k = if (a.l > b.l) "" + a.c + b.c else "" + b.c + a.c; n[k] = (n[k] ?: 0) + 1 } }
        return Pairs(n, yes > no)
    }

    private fun row(items: List<Item>, band: Band, tall: Float, pairs: Pairs, habit: Habit): Row? {
        val rtl = items.any { TextLayer.isArabicLetter(it.c) }
        val seq = ArrayList<Item>(items.sortedWith(if (rtl) compareByDescending<Item> { it.mid }.thenBy { it.c != '\u0000' }.thenBy { it.at } else compareBy<Item> { it.mid }.thenBy { it.at }))
        val either = HashSet<Item>()     // the first of two that may be the second
        if (rtl) {
            var i = 0
            while (i < seq.size) {
                if (seq[i].c == '\u0000') { i++; continue }
                var j = i + 1; while (j < seq.size && seq[j].l == seq[i].l && seq[j].r == seq[i].r && seq[j].c != '\u0000') j++
                // لا is told by its letters; of the rest, the file's own habit is surer than a guess
                val la = j - i == 2 && (seq[i].c == LAM && seq[i + 1].c in ALEFS || seq[i + 1].c == LAM && seq[i].c in ALEFS)
                val known = if (la) null else when (seq[i].way) { 1 -> habit.reading; 2 -> habit.across; else -> null }
                // three as one, turned: الله, and لمح as in المحبة
                val god = j - i == 3 && seq[i + 2].c == LAM && (seq[i].c == 'ه' && seq[i + 1].c == LAM || seq[i].c in "جحخ" && seq[i + 1].c == 'م')
                if (j - i >= 2 && (god || known ?: (j - i == 2 && pairs.turn(seq[i].c, seq[i + 1].c)))) seq.subList(i, j).reverse()
                if (j - i == 2 && !la) either.add(seq[i])
                i = j
            }
        }
        // every mark goes to the letter it stands over
        val ink = seq.filter { it.c != '\u0000' }; if (ink.isEmpty()) return null
        val lo = ink.minOf { it.l }; val hi = ink.maxOf { it.r }
        for ((g, _) in band.marks) { val m = (g.l + g.r) / 2; if (m < lo - 2 || m > hi + 2) continue
            ink.filter { TextLayer.isArabicLetter(it.c) }.minByOrNull { x -> (if (m in x.l..x.r) 0f else minOf(abs(m - x.l), abs(m - x.r))) * 4 + abs(m - x.mid) }?.let { it.marks.add(g.c); it.over[g.c] = g } }

        // gaps: a word ends where the paper is empty, and more surely so where the file has a space too
        class Part(val item: Item?, val gap: Float)
        val sure = HashMap<Item, Float>()     // before a letter: how surely a word begins there, 1 is the edge between yes and no
        val parts = ArrayList<Part>(); var edge: Float? = null; var before: Item? = null; var hole = -Float.MAX_VALUE
        val reach = ink.filter { TextLayer.isArabicLetter(it.c) }.maxOfOrNull { it.top - it.bot }?.coerceAtMost(tall * 2.5f)?.coerceAtLeast(tall * .8f) ?: tall
        for (x in seq) {
            val e = edge
            val p = before
            // a stretch or a mark may stand between two letters: what counts is the widest empty place
            if (e != null) hole = maxOf(hole, if (rtl) e - x.r else x.l - e)
            if (e != null && p != null && x.c != '\u0000') {
                val gap = hole; val apart = x.word != p.word
                // ب, س and their like always touch the letter after them: any gap ends the word. After ا, د, ر or و only a wide one does
                val touches = p.c in JOINING && x.c in '\u0622'..'\u064A'
                val least = if (!rtl) (if (apart) .06f else .3f) else if (p.c in BRACKETS != x.c in BRACKETS) .16f else if (p.c in "ةى" && x.c in '\u0621'..'\u064A') -9f else if (p.loose && x.c == 'ا') .9f else if (x.loose && !x.tan && !p.loose && apart) (if (touches) .1f else .4f) else if (p.loose || x.loose) (if (x.tan) .8f else if (apart && !p.loose) .3f else .55f) else if (touches) (if (apart) .0f else .1f) else if (apart) .04f else .42f
                sure[x] = if (least <= 0f) (if (least < 0f) 4f else if (gap > 0f) minOf(1.3f + gap / (reach * .2f), 4f) else .4f) else (gap / (reach * least)).let { if (p.loose || x.loose) it.coerceIn(.8f, 1.2f) + (if (x.space != p.space) .5f else -.3f) else if (x.space != p.space && !touches) maxOf(it, .7f) else it }     // the true width of a loose letter is not known
                // several words drawn as one shape, صلى الله عليه وسلم: the file's own spaces part them
                val whole = apart && x.l == p.l && x.r == p.r; if (whole) sure[x] = 6f
                if (whole || gap > reach * least) parts.add(Part(null, gap))
            }
            if (x.c != '\u0000') { hole = -Float.MAX_VALUE; before = x; parts.add(Part(x, 0f)) }
            edge = if (e == null) (if (rtl) x.l else x.r) else if (rtl) minOf(e, x.l) else maxOf(e, x.r)
        }
        while (parts.isNotEmpty() && parts.last().item == null) parts.removeAt(parts.lastIndex)
        if (rtl) { val l = decode(parts.map { it.item }, sure, either); parts.clear(); l.forEach { parts.add(Part(it, 0f)) } }

        // a tanween ends its word: wherever it is drawn, it is the last letter's, and a shadda drawn with it goes with it
        if (rtl) { var from = 0; for (i in 0..parts.size) if (i == parts.size || parts[i].item.let { it == null || it.c !in '\u0621'..'\u064A' }) { val word = parts.subList(from, i).map { it.item!! }; from = i + 1
            val last = word.lastOrNull() ?: continue
            for (x in word.dropLast(1)) { val t = x.marks.filter { it in "\u064B\u064C\u064D" }; if (t.isEmpty() || t[0] != '\u064B' && last.c == 'ا') continue
                if ('\u0651' in x.marks && x.l == last.l && x.r == last.r) { x.marks.remove('\u0651'); last.marks.add('\u0651') }; x.marks.removeAll(t); last.marks.addAll(t); last.over.putAll(x.over) } } }
        val order = if (rtl) turned(parts.map { it.item }) else parts.map { it.item }
        val sb = StringBuilder(); val boxes = ArrayList<FloatArray?>()
        fun put(c: Char, x: Item?) { sb.append(c); val m = x?.over?.get(c); boxes.add(if (m != null && m.r > m.l) floatArrayOf(m.l, m.r, m.bot, m.top) else x?.let { floatArrayOf(it.l, it.r, it.bot, it.top) }) }
        for (x in order) {
            if (x == null) { if (sb.isNotEmpty() && sb.last() != ' ') put(' ', null); continue }
            // the fathatan, and a shadda with it, is written before its alef: دفترًا, جدًّا
            val tan = x.c == 'ا' && x.marks.any { it == '\u064B' || it == '\u0651' } && sb.isNotEmpty() && sb.last() != ' '
            val marks = x.marks.distinct().sortedBy { if (it == '\u0651') 0 else 1 }
            if (tan) marks.forEach { put(it, x) }
            put(x.c, x)
            if (!tan) marks.forEach { put(it, x) }
        }
        while (sb.isNotEmpty() && sb.last() == ' ') { sb.setLength(sb.length - 1); boxes.removeAt(boxes.lastIndex) }
        if (rtl) tidy(sb, boxes, habit.opens)
        return if (sb.isEmpty()) null else Row(sb.toString(), lo, hi, band.y, rtl, ink.maxOf { it.top - it.bot }, boxes)
    }

    /**
     * Where the words of a line begin and end, and which of two joined letters is first: what the paper shows, weighed with what makes words.
     * [l] is as the gaps alone would have it. A word that is known keeps to the paper unless another reading is much more likely.
     */
    private fun decode(l: List<Item?>, sure: Map<Item, Float>, either: Set<Item>): List<Item?> {
        fun arabic(x: Item?) = x != null && x.c in '\u0621'..'\u064A' && x.c != '\u0640'
        val out = ArrayList<Item?>(); var i = 0
        while (i < l.size) {
            if (!arabic(l[i])) { out.add(l[i]); i++; continue }
            var j = i; while (j < l.size && (arabic(l[j]) || l[j] == null && arabic(l.getOrNull(j + 1)))) j++
            val run = l.subList(i, j).filterNotNull().toMutableList(); val n = run.size; val gap = BooleanArray(n); run { var k = 0; for (q in i until j) if (l[q] == null) gap[k] = true else k++ }
            // the cost of a word's edge before letter k, and of none there
            fun edge(k: Int): Float { val v = sure[run[k]] ?: 1f; return if (gap[k]) 0f else if (v <= 0f && run[k - 1].c in JOINING) 30f else (if (run[k - 1].c in JOINING) 9f else 5f) * (1 - v.coerceIn(0f, 1f)) + 1f }
            fun whole(k: Int): Float { val v = sure[run[k]] ?: 1f; return if (!gap[k]) 0f else minOf(1f + (v - 1) * 3f, 14f) }
            val best = FloatArray(n + 1) { if (it == 0) 0f else Float.MAX_VALUE }; val from = IntArray(n + 1); val turn = arrayOfNulls<List<Int>>(n + 1)
            for (a in 0 until n) { if (best[a] == Float.MAX_VALUE) continue
                var inner = 0f; val e = if (a == 0) 0f else edge(a); if (e >= 30f) continue
                for (b in a + 1..minOf(n, a + 22)) {
                    if (b - 1 > a) inner += whole(b - 1)
                    if (b < n && edge(b) >= 30f) continue
                    if (b < n && run[b - 1] in either) continue      // the two are one shape
                    val two = (a until b - 1).filter { run[it] in either }.take(5); val w = CharArray(b - a) { run[a + it].c }
                    for (m in 0 until (1 shl two.size)) {
                        val v = w.copyOf(); two.forEachIndexed { q, at -> if (m shr q and 1 == 1) { val t = v[at - a]; v[at - a] = v[at - a + 1]; v[at - a + 1] = t } }
                        val c = best[a] + e + inner + Lexicon.cost(String(v)) + Integer.bitCount(m) * TURN
                        if (c < best[b] - .001f) { best[b] = c; from[b] = a; turn[b] = two.filterIndexed { q, _ -> m shr q and 1 == 1 } }
                    }
                }
            }
            val cuts = ArrayList<Int>(); var k = n; while (k > 0) { cuts.add(from[k]); turn[k]?.forEach { at -> val t = run[at]; run[at] = run[at + 1]; run[at + 1] = t }; k = from[k] }
            for (q in 0 until n) { if (q > 0 && q in cuts) out.add(null); out.add(run[q]) }
            i = j
        }
        return out
    }
    private const val TURN = .4f

    /**
     * Signs lean on the word before them, and brackets are turned to face what they hold: a file may name them as they are drawn. [known]: which of them open
     * all over the book; the others are told by where they stand.
     */
    private fun tidy(sb: StringBuilder, boxes: ArrayList<FloatArray?>, known: Map<Char, Boolean>) {
        fun drop(i: Int) { sb.deleteCharAt(i); boxes.removeAt(i) }
        fun space(i: Int) { sb.insert(i, ' '); boxes.add(i, null) }
        var i = 0; val open = HashMap<Int, Boolean>()
        while (i < sb.length) {
            val c = sb[i]; val k = BRACKETS.indexOf(c)
            if (k >= 0) {
                val before = i == 0 || sb[i - 1] == ' ' || sb[i - 1] in "([«{"; val after = i + 1 == sb.length || !(sb[i + 1].isLetterOrDigit() || sb[i + 1] in "([«{")
                // with a gap on either side it leans on the nearer one: what it closes may have begun on the line before
                fun away(j: Int): Float? { val a = boxes[i] ?: return null; val b0 = boxes.getOrNull(j) ?: return null
                    // a number is written from left to right: the end that touches the bracket is its other one
                    val b = if (!western(sb[j])) b0 else { var f = j; while (f > 0 && western(sb[f - 1])) f--; var t = j; while (t + 1 < sb.length && western(sb[t + 1])) t++; val all = (f..t).mapNotNull { boxes[it] }; floatArrayOf(all.minOf { it[0] }, all.maxOf { it[1] }) }
                    return maxOf(0f, maxOf(a[0], b[0]) - minOf(a[1], b[1])) }
                val back = if (before && after) away(i - 2) else null; val on = if (before && after) away(i + 2) else null
                // beside a Latin word or a number stands the bracket of another font
                val other = western(sb.getOrElse(i - 1) { ' ' }) || western(sb.getOrElse(i + 1) { ' ' })
                val opens = known[c]?.takeIf { !other } ?: if (before != after) before else if (back != null && on != null && minOf(back, on) < maxOf(back, on) * .7f) on < back else open[k / 2] != true
                sb[i] = BRACKETS[if (opens) k / 2 * 2 else k / 2 * 2 + 1]; open[k / 2] = opens
                if (opens) { if (sb.getOrNull(i + 1) == ' ') drop(i + 1); if (!before) { space(i); i++ } }
                else { if (i > 0 && sb[i - 1] == ' ') { drop(i - 1); i-- }; if (sb.getOrNull(i + 1)?.isLetterOrDigit() == true) space(i + 1) }
            } else if (c == 'ا' && i > 1 && sb[i - 1] in "\u064C\u064D" && sb.getOrNull(i + 1)?.let { it in '\u0621'..'\u0652' } != true) { sb.setCharAt(i - 1, '\u064B')
            } else if (c in '\u0621'..'\u064A' && i > 1 && (sb[i - 1] in "\u064C\u064D" || sb[i - 1] == 'ا' && (sb[i - 2] == '\u064B' || sb[i - 2] == '\u0651' && sb.getOrNull(i - 3) == '\u064B')) && !(c == 'ا' && sb[i - 1] == '\u064B')) { space(i); i++     // these end a word, always
            } else if (i > 0 && (c in '\u0621'..'\u064A' && western(sb[i - 1]) || number(c) && i > 2 && sb[i - 1] in '\u0621'..'\u064A' && sb[i - 2] in '\u0621'..'\u064A' && sb[i - 3] in '\u0621'..'\u064A')) { space(i); i++
            } else if (c in "?;," && (i - 1 downTo maxOf(0, i - 4)).firstOrNull { sb[it].isLetterOrDigit() || mark(sb[it]) }?.let { sb[it] in '\u0621'..'\u0652' } == true && sb.getOrNull(i + 1)?.isLetterOrDigit() != true) { sb.setCharAt(i, "؟؛،"["?;,".indexOf(c)]); i--     // an Arabic question has an Arabic mark
            } else if (c in "،؛؟.!:" && !(c in ".:" && sb.getOrNull(i + 1)?.isDigit() == true)) {
                if (i > 1 && sb[i - 1] == ' ') { drop(i - 1); i-- }
                if (sb.getOrNull(i + 1)?.let { it in '\u0621'..'\u064A' } == true) space(i + 1)
            }
            i++
        }
    }
    private const val BRACKETS = "()«»[]{}"

    /** Numbers and Latin words run from left to right inside an Arabic line. [l]: from right to left, null for a gap. */
    private fun turned(l: List<Item?>): List<Item?> {
        val out = ArrayList<Item?>(); var i = 0
        while (i < l.size) {
            val x = l[i]; if (x == null || !(western(x.c) || x.c in INSIDE)) { out.add(x); i++; continue }
            // a gap is inside it when there are Latin letters on both its sides, over a full stop too: B. F. Skinner
            fun latin(from: Int, step: Int): Boolean { var k = from; while (l.getOrNull(k)?.let { it.c in INSIDE } == true) k += step; return l.getOrNull(k)?.let { it.c.code < 0x250 && it.c.isLetter() } == true }
            var j = i; while (j < l.size && l[j].let { it != null && (western(it.c) || it.c in INSIDE) || it == null && latin(j + 1, 1) && latin(j - 1, -1) }) j++
            val run = l.subList(i, j)
            if (run.none { it != null && western(it.c) }) out.addAll(run) else {
                // signs at the ends of the run belong to the Arabic sentence, except what is part of the number
                val a = run.indexOfFirst { it != null && (western(it.c) || it.c == '+') }; val b = run.indexOfLast { it != null && (western(it.c) || it.c == '+') }
                out.addAll(run.subList(0, a)); out.addAll(run.subList(a, b + 1).reversed()); out.addAll(run.subList(b + 1, run.size))
            }
            i = j
        }
        return out
    }

    /** How much of a text cannot be Arabic: a letter alone, a word that begins with ة, ى or ء, or has them in its middle, ال with nothing after it. From 0 to 1; 0 for a text with few Arabic words. */
    fun broken(texts: List<String>): Double {
        var words = 0; var bad = 0
        for (t in texts) for (m in WORD.findAll(t)) {
            words++; if (wrong(m.value.filter { !mark(it) })) bad++
        }
        return if (words < 30) 0.0 else bad.toDouble() / words
    }
    /** Is [a] a truer reading of a page than [b]? */
    fun better(a: String, b: String): Boolean { val x = faults(a); val y = faults(b); return x.first < y.first || x.first == y.first && x.second > y.second }
    private fun faults(t: String): Pair<Int, Int> { var bad = 0; var n = 0; for (m in WORD.findAll(t)) { val w = m.value.filter { !mark(it) }; n += w.length; if (wrong(w)) bad++ }; return bad to n }
    private fun wrong(w: String) = w.isEmpty() || w.length == 1 && w != "و" || w == "ال" || w == "أل" || w == "إل" || w[0] in "ةىءئؤ" || w.dropLast(1).any { it in "ةى" } || "اال" in w || w.length == 3 && w.endsWith("ال") && w[0] in "وف"
    private val WORD = Regex("[\\u0621-\\u0652\\u0670]+")
}
