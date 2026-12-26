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
    class Row(val text: String, val left: Float, val right: Float, val y: Float, val rtl: Boolean, val size: Float, val boxes: List<FloatArray?>)

    private const val LAM = 'ل'
    private const val ALEFS = "اأإآ"
    private fun mark(c: Char) = c in '\u064B'..'\u0652' || c == '\u0670'
    private fun control(c: Char) = c in "\u200F\u200E\u202A\u202B\u202C\u2066\u2067\u2068\u2069\r\n\uFEFF"
    private fun lost(c: Char) = c == '\uFFFE' || c == '\uFFFF' || c == '\uFFFD'
    private fun number(c: Char) = c in '0'..'9' || c in '\u0660'..'\u0669' || c in '\u06F0'..'\u06F9'
    private fun western(c: Char) = number(c) || (c.code < 0x250 && c.isLetter())
    private const val JOINING = "بتثجحخسشصضطظعغفقكلمنهيئـ"
    private const val INSIDE = ".,:/-_@+'’٫٬"

    /** Something that stands on the line: a letter with its marks, or a stretch ([c] is 0) that only fills its place. */
    private class Item(val c: Char, val l: Float, val r: Float, val bot: Float, val top: Float, val at: Int, val word: Int, val loose: Boolean = false, val tan: Boolean = false) { val marks = ArrayList<Char>(); val mid get() = (l + r) / 2 }
    private class Band(var y: Float, var n: Int = 0) { val items = ArrayList<Item>(); val marks = ArrayList<Pair<Glyph, Int>>() }

    fun rows(raw: List<Glyph>): List<Row> {
        val sizes = raw.filter { TextLayer.isArabicLetter(it.c) && !mark(it.c) }.ifEmpty { raw.filter { it.c.isLetterOrDigit() } }.map { it.top - it.bot }.sorted()
        val tall = if (sizes.isEmpty()) 1f else sizes[(sizes.size * .85f).toInt().coerceAtMost(sizes.size - 1)].coerceAtLeast(1f)
        /** A letter and its mark that share one small box, cut in two: the letter is somewhere there, wider than it says. */
        fun loose(i: Int): Boolean { val g = raw[i]; return (-2..2).any { d -> d != 0 && raw.getOrNull(i + d)?.let { m -> mark(m.c) && abs(m.top - g.top) < .05f && abs(m.bot - g.bot) < .05f && abs(m.l + m.r - g.l - g.r) < tall * 1.4f } == true } }
        val letters = ArrayList<Item>(); var word = 0
        for ((i, g) in raw.withIndex()) {
            val h = g.top - g.bot; val w = g.r - g.l; val none = '\u0000'
            if (g.c == '\r' || g.c == '\n') word++
            if (control(g.c)) continue
            // a mark takes up room too, and in some files the letter under it has only the mark's box to its name
            if (mark(g.c)) { if (w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word, true)); continue }
            if (lost(g.c) || g.c == '\u0640') { if (w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)); continue }
            // a "space" that has ink is a stretched line between two letters
            if (g.c.isWhitespace()) { if (h > .3f && w > 0) letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)) else if (raw.getOrNull(i + 1)?.let { mark(it.c) && it.c !in "\u064E\u064F\u0650" } != true) word++; continue }
            if (w <= 0 && h <= 0) continue
            // and so is a flat sign of any name that stands between two Arabic letters
            if ((g.c == '_' || g.c.isLetterOrDigit() && !TextLayer.isArabicLetter(g.c)) && h < tall * .22f && w > 0) { letters.add(Item(none, g.l, g.r, g.bot, g.top, i, word)); continue }
            for (c in Normalizer.normalize(g.c.toString(), Normalizer.Form.NFKC)) if (!c.isWhitespace()) letters.add(Item(c, g.l, g.r, g.bot, g.top, i, word, loose(i), (-2..2).any { d -> raw.getOrNull(i + d)?.c?.let { m -> m in "\u064B\u064C\u064D" } == true }))
        }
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
        // what has no true box of its own stands where the rest of its word does
        val words = letters.filter { it.at in home }.groupBy { it.word }
        for (x in letters) if (x.c == '\u0000' || x.loose) {
            val y = (x.top + x.bot) / 2
            val b = words[x.word]?.filter { abs(it.mid - x.mid) < tall * 6 }?.minByOrNull { abs(it.at - x.at) }?.let { home[it.at] }?.takeIf { abs(it.y - y) <= tall * 1.6f } ?: near(y - tall * .3f, tall * 1.6f) ?: (if (x.c == '\u0000') null else Band(y).also { bands.add(it) }) ?: continue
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
            for (x in sorted) { if (parts.isEmpty() || edge - x.r > tall * 6) parts.add(ArrayList()); if (parts.last().isEmpty()) edge = x.l; parts.last().add(x); edge = minOf(edge, x.l) }
            for (p in parts) row(p, b, tall, pairs)?.let { out.add(p.minOf { x -> x.at } to it) }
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

    private fun row(items: List<Item>, band: Band, tall: Float, pairs: Pairs): Row? {
        val rtl = items.any { TextLayer.isArabicLetter(it.c) }
        val seq = ArrayList<Item>(items.sortedWith(if (rtl) compareByDescending<Item> { it.mid }.thenBy { it.at } else compareBy<Item> { it.mid }.thenBy { it.at }))
        if (rtl) {
            var i = 0
            while (i < seq.size) {
                var j = i + 1; while (j < seq.size && seq[j].l == seq[i].l && seq[j].r == seq[i].r && seq[j].c != '\u0000') j++
                if (j - i == 2 && pairs.turn(seq[i].c, seq[i + 1].c)) { val t = seq[i]; seq[i] = seq[i + 1]; seq[i + 1] = t }
                i = j
            }
        }
        // every mark goes to the letter it stands over
        val ink = seq.filter { it.c != '\u0000' }; if (ink.isEmpty()) return null
        val lo = ink.minOf { it.l }; val hi = ink.maxOf { it.r }
        for ((g, _) in band.marks) { val m = (g.l + g.r) / 2; if (m < lo - 2 || m > hi + 2) continue
            ink.filter { TextLayer.isArabicLetter(it.c) }.minByOrNull { x -> (if (m in x.l..x.r) 0f else minOf(abs(m - x.l), abs(m - x.r))) * 4 + abs(m - x.mid) }?.marks?.add(g.c) }

        // gaps: a word ends where the paper is empty, and more surely so where the file has a space too
        class Part(val item: Item?, val gap: Float)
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
                val least = if (!rtl) (if (apart) .06f else .3f) else if (p.c in "ةى" && x.c in '\u0621'..'\u064A') -9f else if (p.loose && x.c == 'ا') .9f else if (x.loose && !x.tan && !p.loose && apart) (if (touches) .1f else .4f) else if (p.loose || x.loose) (if (x.tan) .8f else if (apart && !p.loose) .3f else .55f) else if (touches) (if (apart) .0f else .1f) else if (apart) .04f else .42f
                if (gap > reach * least) parts.add(Part(null, gap))
            }
            if (x.c != '\u0000') { hole = -Float.MAX_VALUE; before = x; parts.add(Part(x, 0f)) }
            edge = if (e == null) (if (rtl) x.l else x.r) else if (rtl) minOf(e, x.l) else maxOf(e, x.r)
        }
        while (parts.isNotEmpty() && parts.last().item == null) parts.removeAt(parts.lastIndex)
        // no word but و is a single letter: one that was left alone goes to the neighbour it stands closer to
        if (rtl) { var i = 0
            while (i < parts.size) {
                var j = i; while (j < parts.size && parts[j].item != null) j++
                val one = if (j - i == 1) parts[i].item!!.c else null
                if (one != null && one != 'و' && one in '\u0621'..'\u064A') {
                    fun arabic(k: Int) = parts.getOrNull(k)?.item?.c?.let { it in '\u0621'..'\u064A' } == true
                    val a = if (i > 0 && arabic(i - 2)) parts[i - 1].gap else Float.MAX_VALUE; val b = if (j < parts.size && arabic(j + 1) && one !in "ةى") parts[j].gap else Float.MAX_VALUE
                    if (minOf(a, b) < reach * (if (parts[i].item!!.loose) 1.8f else 1f) && (a < b * 1.3f || b < a * .75f)) { if (a < b * 1.3f) { parts.removeAt(i - 1); i--; while (i > 0 && parts[i - 1].item != null) i-- } else parts.removeAt(j); continue }
                }
                i = j + 1
            } }

        val order = if (rtl) turned(parts.map { it.item }) else parts.map { it.item }
        val sb = StringBuilder(); val boxes = ArrayList<FloatArray?>()
        fun put(c: Char, x: Item?) { sb.append(c); boxes.add(x?.let { floatArrayOf(it.l, it.r, it.bot, it.top) }) }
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
        if (rtl) tidy(sb, boxes)
        return if (sb.isEmpty()) null else Row(sb.toString(), lo, hi, band.y, rtl, ink.maxOf { it.top - it.bot }, boxes)
    }

    /** Signs lean on the word before them, and brackets are turned to face what they hold: a file may name them as they are drawn. */
    private fun tidy(sb: StringBuilder, boxes: ArrayList<FloatArray?>) {
        fun drop(i: Int) { sb.deleteCharAt(i); boxes.removeAt(i) }
        fun space(i: Int) { sb.insert(i, ' '); boxes.add(i, null) }
        var i = 0; val open = HashMap<Int, Boolean>()
        while (i < sb.length) {
            val c = sb[i]; val k = BRACKETS.indexOf(c)
            if (k >= 0) {
                val before = i == 0 || sb[i - 1] == ' ' || sb[i - 1] in "([«{"; val after = i + 1 == sb.length || !(sb[i + 1].isLetterOrDigit() || sb[i + 1] in "([«{")
                val opens = if (before != after) before else open[k / 2] != true
                sb[i] = BRACKETS[if (opens) k / 2 * 2 else k / 2 * 2 + 1]; open[k / 2] = opens
                if (opens) { if (sb.getOrNull(i + 1) == ' ') drop(i + 1); if (!before) { space(i); i++ } }
                else { if (i > 0 && sb[i - 1] == ' ') { drop(i - 1); i-- }; if (sb.getOrNull(i + 1)?.isLetterOrDigit() == true) space(i + 1) }
            } else if (c in '\u0621'..'\u064A' && i > 1 && (sb[i - 1] in "\u064C\u064D" || sb[i - 1] == 'ا' && (sb[i - 2] == '\u064B' || sb[i - 2] == '\u0651' && sb.getOrNull(i - 3) == '\u064B')) && !(c == 'ا' && sb[i - 1] == '\u064B')) { space(i); i++     // these end a word, always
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
            var j = i; while (j < l.size && l[j].let { it != null && (western(it.c) || it.c in INSIDE) || it == null && l.getOrNull(j + 1)?.let { n -> n.c.code < 0x250 && n.c.isLetter() } == true && l.getOrNull(j - 1)?.let { p -> p.c.code < 0x250 && p.c.isLetter() } == true }) j++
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
