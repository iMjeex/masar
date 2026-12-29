package com.imjeex.masar.pdf

import android.content.Context
import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfiumCore
import java.io.Closeable
import java.io.File
import java.text.Normalizer
import java.util.zip.CRC32
import kotlin.math.abs

/**
 * Reads the real text stored inside a PDF (when the book was typeset, not scanned).
 *
 * Built from each character and its box, because the plain text that PDF libraries give for Arabic often
 * comes out with words split by raised marks, runs in the wrong order, and some two-letter glyphs
 * (يـر، لـم، يـن، لـه) written backwards. Every fix here was checked against a real Hindawi book.
 */
class TextLayer(private val ctx: Context, private val file: File) : Closeable {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val core = PdfiumCore(ctx)
    private val doc = core.newDocument(fd)
    val count: Int = doc.getPageCount()

    /** [size]: how tall its tallest letter is; a heading's is larger than the body's. */
    data class Line(val text: String, val left: Float, val right: Float, val y: Float, val rtl: Boolean, val size: Float = 0f)

    private class Ch(val c: Char, val l: Float, val r: Float, val bot: Float, val top: Float) {
        val hasBox get() = !c.isWhitespace()
    }

    /** Lines of the page in reading order (top to bottom), or empty when the page holds no real text. */
    fun lines(index: Int): List<Line> = read(index, raw = false)

    /**
     * The page's lines exactly as the PDF's own text gives them (its line breaks, its spaces), with a box per line.
     * Used for books typeset in InDesign, whose glyph boxes are too broken to rebuild lines from.
     */
    fun rawLines(index: Int): List<Line> = read(index, raw = true)

    /** The page read from where its letters stand, with the box of every character: see [PlacedText]. */
    fun placed(index: Int): List<PlacedText.Row> = PlacedText.rows(glyphs(index), habit)
    /** Told once for a file, by some of its pages. */
    private val habit by lazy { PlacedText.habit((0 until minOf(10, count)).map { (it * 2 + 1) * count / (2 * minOf(10, count)) }.distinct().mapNotNull { p -> runCatching { glyphs(p) }.getOrNull() }) }
    /** The words of [rows] with their lines and places on the page as it is drawn, whatever its corners and its turn are. */
    fun words(index: Int, rows: List<PlacedText.Row>): List<WordAt> = doc.openPage(index).let { page -> try {
        val n = 20_000; val out = ArrayList<WordAt>()
        fun spot(l: Float, r: Float, low: Float, high: Float): Spot { val p = page.mapPageCoordsToDevice(0, 0, n, n, 0, l.toDouble(), high.toDouble()); val q = page.mapPageCoordsToDevice(0, 0, n, n, 0, r.toDouble(), low.toDouble())
            return Spot(minOf(p.x, q.x) / n.toFloat(), minOf(p.y, q.y) / n.toFloat(), maxOf(p.x, q.x) / n.toFloat(), maxOf(p.y, q.y) / n.toFloat()) }
        for ((line, r) in rows.withIndex()) {
            // a line's words are as high as the line: a marker does not go up and down with every letter
            val ink = r.boxes.filterIndexed { i, _ -> !PlacedText.mark(r.text[i]) }.filterNotNull(); if (ink.isEmpty()) continue; val low = ink.minOf { it[2] }; val high = ink.maxOf { it[3] }
            for (m in WORDS.findAll(r.text)) { val b = m.range.mapNotNull { r.boxes[it] }; if (b.isEmpty()) continue
                out.add(WordAt(m.value, line, spot(b.minOf { it[0] }, b.maxOf { it[1] }, low, high), b.distinct().map { spot(it[0], it[1], it[2], it[3]) }, r.rtl, spot(0f, 1f, r.base, r.base).top)) }
        }
        out
    } finally { page.close() } }
    /** What the odd codes of its fonts stand for: see [Decipher]. Told once for a file by its pages, and kept. */
    val codes: Map<Char, String> by lazy {
        val sum = CRC32(); file.inputStream().use { i -> val b = ByteArray(1 shl 16); val n = i.read(b); if (n > 0) sum.update(b, 0, n) }
        val kept = File(ctx.cacheDir, "codes1-${file.length()}-${sum.value}")
        fun some(most: Int) = minOf(most, count).let { n -> (0 until n).map { (it * 2 + 1) * count / (2 * n) }.distinct().mapNotNull { p -> runCatching { stored(p) }.getOrNull() } }
        runCatching { kept.readLines().associate { it.substringBefore(' ').toInt(16).toChar() to it.substringAfter(' ') } }.getOrNull()
            ?: (if (Decipher.needed(some(40))) Decipher.learn(some(400)) else emptyMap()).also { m -> runCatching { kept.writeText(m.entries.joinToString("\n") { "%x %s".format(it.key.code, it.value) }) } }
    }
    private fun glyphs(index: Int): List<Glyph> = Decipher.read(stored(index), codes).let { l -> l.mapIndexed { i, g ->
        // a stretch that stands alone between two words is their dash
        if (g.c == '\u0640' && l.getOrNull(i - 1)?.c?.isWhitespace() == true && l.getOrNull(i + 1)?.c?.isWhitespace() == true && g.r > g.l) Glyph('–', g.l, g.r, g.bot, g.top) else g } }
    /** The characters of a page as the file names them, one by one: the text given all at once leaves some of them out, and every letter after that would have the place of its neighbour. */
    private fun stored(index: Int): List<Glyph> = doc.openPage(index).let { page -> try { val tp = page.openTextPage(); try {
        List(tp.textPageCountChars().coerceAtLeast(0)) { i -> val b = tp.textPageGetCharBox(i)
            val c = when (val u = tp.textPageGetUnicode(i)) { '\u0000' -> '\uFFFD'; '\u0002' -> '-'; else -> u }     // no name at all; the hyphen that cuts a word at a line's end
            if (b == null) Glyph(c, 0f, 0f, 0f, 0f) else Glyph(c, minOf(b.left, b.right), maxOf(b.left, b.right), minOf(b.top, b.bottom), maxOf(b.top, b.bottom)) }
    } finally { tp.close() } } finally { page.close() } }

    private fun read(index: Int, raw: Boolean): List<Line> {
        // a stretch (kashida) glyph with no letter of its own is left out (tested on two real books: keeping it
        // as a joiner reorders letters in stretched poetry)
        val chars = glyphs(index).filter { it.c != '\uFFFE' && it.c != '\uFFFF' && it.c != '\uFFFD' }.map { Ch(it.c, it.l, it.r, it.bot, it.top) }
        return if (chars.isEmpty()) emptyList() else if (raw) rawBuild(chars) else build(chars)
    }

    override fun close() { runCatching { doc.close() }; runCatching { fd.close() } }

    companion object {
        private val WORDS = Regex("\\S+")
        private val SWAP = mapOf("ري" to "ير", "مل" to "لم", "ني" to "ين", "هل" to "له")
        private fun isMark(c: Char) = c in 'ً'..'ْ' || c == 'ٰ'
        private fun isCtrl(c: Char) = c in "‏‎‪‫‬\r\n﻿"
        fun isArabicLetter(c: Char) = (c in '؀'..'ۿ' || c in 'ﭐ'..'﻿') && !c.isDigit()
        private fun ltr(c: Char) = c.isDigit() || (c.code < 128 && (c.isLetterOrDigit() || c in "@._-/:%+"))
        private fun asciiWord(c: Char) = c.code < 128 && c.isLetterOrDigit()
        private fun asciiPart(c: Char) = c.code < 128 && (c.isLetterOrDigit() || c in "@._-/:%+")

        private class T(var c: String, val l: Float?, val r: Float?)
        private class L(var y: Float, var h: Float, val ch: MutableList<T> = ArrayList())

        private fun rawBuild(raw: List<Ch>): List<Line> {
            val out = ArrayList<Line>(); var seg = ArrayList<Ch>()
            fun flush() {
                val t = seg.joinToString("") { it.c.toString() }.replace("\u0640", "").replace(Regex("\\s+"), " ").trim()
                val bx = seg.filter { it.hasBox && it.r > it.l }
                if (t.isNotEmpty() && bx.isNotEmpty())
                    out.add(Line(t, bx.minOf { it.l }, bx.maxOf { it.r }, bx.sumOf { ((it.top + it.bot) / 2).toDouble() }.toFloat() / bx.size, bx.any { isArabicLetter(it.c) }, bx.maxOf { it.top - it.bot }))
                seg = ArrayList()
            }
            for (ch in raw) if (ch.c == '\r' || ch.c == '\n') flush() else seg.add(ch)
            flush()
            return out
        }

        private fun build(raw: List<Ch>): List<Line> {
            // 1. letters that share one glyph box and came out backwards
            val cs = raw.map { it.c }.toCharArray()
            for (i in 0 until raw.size - 1) {
                val a = raw[i]; val b = raw[i + 1]
                if (a.l == b.l && a.r == b.r && a.bot == b.bot && a.top == b.top && a.hasBox && b.hasBox) {
                    SWAP["" + cs[i] + cs[i + 1]]?.let { s -> cs[i] = s[0]; cs[i + 1] = s[1] }
                }
            }
            // 2. group into lines by height (marks are dropped: their positions in the file are unreliable)
            val lines = ArrayList<L>()
            var cur: L? = null
            var brk = false   // the PDF's own text broke the line here
            for ((i, ch) in raw.withIndex()) {
                val c = cs[i]
                if (c == '\r' || c == '\n') brk = true
                if (isCtrl(c) || isMark(c)) continue
                if (c.isWhitespace()) { cur?.ch?.add(T(" ", null, null)); continue }
                val y = (ch.top + ch.bot) / 2; val h = maxOf(ch.top - ch.bot, 1f)
                val cl = cur
                // a small glyph (a hamza, a dot) sitting high or low does not start a new line by itself
                val d = if (cl == null) 0f else abs(y - cl.y); val m = if (cl == null) h else maxOf(cl.h, h)
                if (cl == null || (brk && d > m * 0.75f) || d > m * 1.6f) {
                    cur = L(y, h); lines.add(cur!!)
                } else { cl.y = (cl.y * 3 + y) / 4; cl.h = maxOf(cl.h, h) }
                brk = false
                cur!!.ch.add(T(c.toString(), ch.l, ch.r))
            }
            val out = ArrayList<Line>()
            for (line in lines) {
                val boxed = line.ch.filter { it.l != null }
                if (boxed.isEmpty()) continue
                val rtl = boxed.any { isArabicLetter(it.c[0]) }
                // 3. split into runs where the position jumps backwards, then order the runs on the page
                val runs = ArrayList<MutableList<T>>(); var run = ArrayList<T>(); var last: Float? = null
                for (t in line.ch) {
                    if (t.l != null && last != null) {
                        val jump = if (rtl) t.l > last + 8 else t.r!! < last - 8
                        if (jump && !(rtl && ltr(t.c[0]))) { runs.add(run); run = ArrayList() }
                    }
                    run.add(t)
                    if (t.l != null) last = if (rtl) t.l else t.r
                }
                runs.add(run)
                runs.sortBy { r ->
                    val xs = r.mapNotNull { if (rtl) it.r else it.l }
                    if (xs.isEmpty()) 0f else if (rtl) -xs.max() else xs.min()
                }
                var seq: List<T> = runs.flatten()
                if (rtl) seq = fixLatinInside(seq)
                // 4. spaces: drop the fake ones inside words, add missing ones between words
                val sb = StringBuilder()
                for ((k, t) in seq.withIndex()) {
                    if (t.c == " ") {
                        val p = seq.subList(0, k).lastOrNull { it.l != null }
                        val q = seq.subList(k + 1, seq.size).firstOrNull { it.l != null }
                        if (p != null && q != null && !ltr(p.c[0]) && !ltr(q.c[0])) {
                            val gap = if (rtl) p.l!! - q.r!! else q.l!! - p.r!!
                            if (gap > -1.5f && gap < 2.0f) continue
                        }
                    } else if (sb.isNotEmpty() && sb.last() != ' ') {
                        val p = seq.subList(0, k).lastOrNull { it.l != null }
                        if (p != null && !(ltr(p.c[0]) && ltr(t.c[0]))) {
                            val gap = if (rtl) p.l!! - t.r!! else t.l!! - p.r!!
                            if (gap > 2.2f) sb.append(' ')
                        }
                    }
                    sb.append(t.c)
                }
                val txt = Normalizer.normalize(sb.toString().replace("\u0640", ""), Normalizer.Form.NFKC).trim().replace(Regex("\\s+"), " ")
                if (txt.isNotEmpty()) out.add(Line(txt, boxed.minOf { it.l!! }, boxed.maxOf { it.r!! }, line.y, rtl, line.h))
            }
            return out
        }

        /** Latin words and numbers inside an Arabic line go back to left-to-right order. */
        private fun fixLatinInside(seq: List<T>): List<T> {
            val out = ArrayList<T>(); var k = 0
            while (k < seq.size) {
                val t = seq[k]
                if (t.l != null && asciiWord(t.c[0])) {
                    var j = k
                    while (j < seq.size && (seq[j].c == " " || (seq[j].l != null && asciiPart(seq[j].c[0])))) j++
                    while (j > k && seq[j - 1].c == " ") j--
                    val words = ArrayList<MutableList<T>>(); var w = ArrayList<T>()
                    for (x in seq.subList(k, j)) { if (x.c == " ") { if (w.isNotEmpty()) { words.add(w); w = ArrayList() } } else w.add(x) }
                    if (w.isNotEmpty()) words.add(w)
                    val sorted = words.map { ws -> ws.sortedBy { it.l } }.sortedBy { it.first().l }
                    sorted.forEachIndexed { i, ws -> if (i > 0) out.add(T(" ", null, null)); out.addAll(ws) }
                    k = j
                } else { out.add(t); k++ }
            }
            return out
        }

        private val ONLY_NUMBER = Regex("^[\\d\\u0660-\\u0669\\s\\-–—|]+$")

        /**
         * Turns page lines into the page text: drops running headers and page numbers (the reader shows its
         * own; [sizes]: how large each is) and joins wrapped lines into paragraphs.
         */
        fun pageText(lines: List<Line>, headers: Set<String>, ligFix: Boolean = false, indents: Boolean = false, sizes: Map<String, Float> = emptyMap()): String {
            fun extra(l: Line) = ONLY_NUMBER.matches(l.text) || l.text in headers && l.size <= (sizes[l.text] ?: l.size) * 1.15f
            // the typesetter's slug ("BOOK_1.indd 40  10/14/2025 4:02 PM") is not part of the book
            val ls = lines.filterNot { SLUG.containsMatchIn(it.text) }.map { if (ligFix) it.copy(text = fixText(it.text)) else it }.toMutableList()
            while (ls.isNotEmpty() && extra(ls.first())) ls.removeAt(0)
            while (ls.isNotEmpty() && extra(ls.last())) ls.removeAt(ls.lastIndex)
            if (ls.isEmpty()) return ""
            val left = ls.minOf { it.left }; val right = ls.maxOf { it.right }; val w = right - left
            val paras = ArrayList<String>(); val cur = StringBuilder()
            for ((i, l) in ls.withIndex()) {
                // a first line that is set in begins a new paragraph, however full the one before it was
                if (indents && l.rtl && i > 0 && cur.isNotEmpty() && right - l.right > l.size * .9f && right - ls[i - 1].right < l.size * .5f) { paras.add(cur.toString()); cur.clear() }
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(l.text)
                val short = if (l.rtl) l.left - left > w * 0.12f else right - l.right > w * 0.12f
                val bigGap = i > 0 && i + 1 < ls.size && abs(l.y - ls[i + 1].y) > abs(ls[i - 1].y - l.y) * 1.6f
                if (short || bigGap) { paras.add(cur.toString()); cur.clear() }
            }
            if (cur.isNotEmpty()) paras.add(cur.toString())
            return paras.joinToString("\n\n") { it.replace(STOP_BEFORE, " $2$1").replace(ASKED) { m -> "؟؛،"["?;,".indexOf(m.value)].toString() } }
        }
        /** The full stop after a number that ends an Arabic paragraph comes out in front of it: "عام .١٩١٠". */
        private val STOP_BEFORE = Regex("(?<=[\\u0600-\\u06FF]) ([.،؛])([\\u0660-\\u0669]{1,4}|\\d{3,4})$")

        /** A Latin question mark, semicolon or comma after an Arabic word. */
        private val ASKED = Regex("(?<=[\\u0621-\\u0652][»)\\].! ]{0,2})[?;,](?![A-Za-z\\d])")

        /** The mark of broken lam-alef ligatures (InDesign Arabic): never found in correctly extracted text. */
        val LIG_SIGN = Regex("األأ|اإلإ|ألأن")
        private val SLUG = Regex("""\.indd\s+\d+""")
        fun isSlug(line: String) = SLUG.containsMatchIn(line)
        private val LAM_ALEF_HAMZA = Regex("([أإآ])ل\\1")
        private val LONE_LA = Regex("(?<![\\u0621-\\u064A])ال(?![\\u0621-\\u064A])")
        private val DOUBLE_HAMZA_ALEF = Regex("([أإآ])\\1")
        private val LONE_ILLA = Regex("(?<![\\u0621-\\u064A])الإ(?![\\u0621-\\u064A])")
        private val LONE_WALA = Regex("(?<![\\u0621-\\u064A])الو(?![\\u0621-\\u064A])")
        private val TANWEEN_GAP = Regex("ً\\s+ا(?![\\u0621-\\u064A])")
        private val TANWEEN_LAM = Regex("([\\u0621-\\u064A]*ل[\\u0621-\\u064A]*)(?:ًاً|ًا\\s+ً)")
        private val GLUED_ILLA = Regex("إلا(?=[أإ])")
        private val DOUBLE_ALEF = Regex("(?<![\\u0621-\\u064A])اال")
        private val AL_HAMZA_SWAP = Regex("(?<![\\u0621-\\u064A])ا([أإ])ل")
        private val BULLET_X = Regex("^\\s*x\\s*(?=[\\u0600-\\u06FF])")

        /**
         * Repairs how Arabic typeset with ligatures often comes out of a PDF: the لأ/لإ/لآ ligature as "ألأ", the
         * standalone لا as "ال", إلا as "الإ", a doubled hamza-alef, quotes «» swapped, and a bullet glyph as "x". Checked on real books (InDesign Arabic).
         */
        fun fixText(s: String): String = s
            // a word ending in the لًا ligature comes out with its letters from the ل on reversed ("بلدًاً" for بدلًا,
            // "ليوطًا ً" for طويلًا): checked on every such word of a real book (90 words, all right after the repair)
            .replace(TANWEEN_LAM) { m -> val w = m.groupValues[1]; val i = w.indexOf('ل'); w.substring(0, i) + w.substring(i).reversed() + "ًا" }
            .replace(LAM_ALEF_HAMZA) { "ل" + it.groupValues[1] }
            .replace(LONE_LA, "لا")
            .replace(DOUBLE_HAMZA_ALEF) { it.groupValues[1] }
            .replace(LONE_ILLA, "إلا")
            .replace(LONE_WALA, "ولا")
            .replace(TANWEEN_GAP, "ًا")
            .replace(GLUED_ILLA, "إلا ")
            .replace(DOUBLE_ALEF, "الا")
            .replace(AL_HAMZA_SWAP) { "ال" + it.groupValues[1] }
            .map { when (it) { '(' -> ')'; ')' -> '('; else -> it } }.joinToString("")
            .map { when (it) { '«' -> '»'; '»' -> '«'; else -> it } }.joinToString("")
            .replace(BULLET_X, "• ")
            .let(::mend)

        /** The later part of [fixText], for a line that has been through the rest of it. */
        fun mend(s: String): String = s.replace(MARK_APART, "$1").replace(KULLAN, "كلًّا").replace(AWWALAN, "أولًا")
            .replace(NUMBER_COLON, " $1:").replace(NUMBER_STOP, " $3$2$1").replace(STOP_APART, "")
            // several Latin words inside an Arabic line come out with their order turned round
            .let { l -> if (l.any(::isArabicLetter)) l.replace(LATIN_WORDS) { m -> m.value.split(' ').reversed().joinToString(" ") } else l }

        private val MARK_APART = Regex("(?<=[\\u0621-\\u064A]{2}) +([\\u064B-\\u0652])")
        private val KULLAN = Regex("(?<![\\u0621-\\u064A])لك[\\u064B\\u0651]{2}ا(?: ?[\\u064B\\u0651]{2})?")
        private val AWWALAN = Regex("أوًلًا")
        /** 2017, 1,500, 10:30 or 15/3/2020: never cut in its middle. */
        private const val NUMBER = "\\d++(?:[.,:/٫-]\\d++)*+"
        private val NUMBER_COLON = Regex("(?<=[\\u0621-\\u064A]) :($NUMBER)")
        /** "في عام ،2017" and "بنسبة ،%85": the sign that follows a number comes out before it. */
        private val NUMBER_STOP = Regex("(?<=[\\u0621-\\u064A]) ([،؛.])(%?)($NUMBER)(?![\\d.])")
        private val STOP_APART = Regex("(?<=[\\u0621-\\u0652]) +(?=[،؛؟!](?!\\.)|\\.(?![.\\d]))")
        private val LATIN_WORDS = Regex("[A-Za-z][A-Za-z'’-]*(?: [A-Za-z][A-Za-z'’-]*)+")

        private val WORD = Regex("[\\u0621-\\u0652\\u0670]+")
        private val LA_GLUED = Regex("(?<![\\u0621-\\u0652])([وف]?لا)(?=[أإ][\\u0621-\\u064A]{2})")
        private val PREFIX = Regex("[وف]?[بك]?ال.?|[وف]?است")
        fun wordsOf(texts: List<String>): Set<String> = texts.flatMapTo(HashSet()) { t -> WORD.findAll(t).map { it.value } }

        /**
         * The same books lose the space before a word that begins with أ ("نعلمأننا"). It is put back only when both
         * halves stand as words of their own elsewhere in the book. On a real book of 27,000 words: every split was right.
         */
        fun splitGlued(text: String, words: Set<String>): String = WORD.replace(LA_GLUED.replace(text, "$1 ")) { m ->
            val w = m.value
            val i = (3..w.length - 3).firstOrNull { i -> w[i] in "أإ" && w.substring(i) in words && w.substring(0, i).let { l -> !PREFIX.matches(l) && (l in words || (l.length > 3 && l[0] in "وف" && l.drop(1) in words)) } }
            if (i == null) w else w.substring(0, i) + " " + w.substring(i)
        }

        /**
         * The text of every page. The file is read in each way there is, and the one whose words are most like words is kept:
         * its own order, that order with broken ligatures mended, and the places of the letters ([PlacedText]). [plain]: the same file without its labels.
         */
        fun bookText(layer: TextLayer, plain: TextLayer?, alive: () -> Unit = {}): List<String> {
            fun each(f: (Int) -> List<Line>) = List(layer.count) { p -> alive(); runCatching { f(p) }.getOrDefault(emptyList()) }
            fun first(l: List<Line>) = l.firstOrNull { !ONLY_NUMBER.matches(it.text) }
            fun headers(l: List<List<Line>>) = findHeaders(l.map { first(it)?.text }) + findHeaders(l.map { first(it.asReversed())?.text })
            // where a chapter begins its name is drawn large: there it is its title
            fun usual(l: List<List<Line>>, of: Set<String>) = l.flatMap { p -> listOfNotNull(first(p), first(p.asReversed())) }.filter { it.text in of }.groupBy({ it.text }, { it.size }).mapValues { (_, v) -> v.sorted()[v.size / 2] }
            var lines = each(layer::lines)
            // Arabic typeset in InDesign gives its lam-alef ligatures back broken: only such books get them repaired,
            // and they read best from the PDF's own lines and spaces (glyph boxes split their words and lines)
            val ligatures = lines.sumOf { pg -> pg.sumOf { l -> LIG_SIGN.findAll(l.text).count() } } >= 5
            if (ligatures) lines = each(layer::rawLines)
            // repeated first and last lines (the book's title, a printer's code) are not the book's words
            val top = headers(lines); val small = usual(lines, top); val known = if (ligatures) wordsOf(lines.map { pageText(it, top, true) }) else emptySet()
            val said = lines.map { l -> if (l.isEmpty()) "" else pageText(l, top, ligatures, sizes = small).let { if (ligatures) splitGlued(it, known) else it } }
            if (PlacedText.broken(said) > .001 || Lexicon.strange(said) > .01) {
                val rows = List(layer.count) { p -> alive(); best(layer, plain, p).map { Line(it.text, it.left, it.right, it.y, it.rtl, it.size) } }; val ends = headers(rows); val low = usual(rows, ends)
                val placed = rows.map { l -> if (l.isEmpty()) "" else pageText(l, ends, indents = true, sizes = low) }
                if (Lexicon.better(placed, said)) return placed.map { if (garbled(it)) "" else it }
            }
            return said.map { if (garbled(it)) "" else it }
        }
        /** The rows of a page from the truer of the two files. */
        fun best(layer: TextLayer, plain: TextLayer?, page: Int): List<PlacedText.Row> {
            val a = runCatching { layer.placed(page) }.getOrDefault(emptyList()); val b = plain?.let { runCatching { it.placed(page) }.getOrNull() } ?: return a
            return if (Lexicon.better(b.map { it.text }, a.map { it.text })) b else a
        }

        /** Lines that start most pages (book title, chapter name) are running headers. */
        fun findHeaders(firstLines: List<String?>): Set<String> {
            val counts = firstLines.filterNotNull().groupingBy { it }.eachCount()
            val min = maxOf(3, (firstLines.size * 0.05).toInt())
            // a chapter's name stands at the top of its own pages only: three of them near each other are enough
            val near = HashSet<String>(); val at = HashMap<String, ArrayList<Int>>(); for ((p, t) in firstLines.withIndex()) if (t != null) at.getOrPut(t) { ArrayList() }.add(p)
            for ((t, l) in at) if (t.length < 60 && (2 until l.size).any { l[it] - l[it - 2] <= 8 }) near.add(t)
            return counts.filter { it.value >= min }.keys + near
        }

        /** True when most of a sample of the book's pages hold real, unbroken text. A file that cannot be read throws: that is not the same as having no text. */
        fun bookHasText(ctx: Context, file: File): Boolean = TextLayer(ctx, file).use { l ->
            val n = l.count; if (n <= 0) return false
            // looked at from its first page to its last, not at its cover: a book of pictures may have a page of text, and one of text many a picture
            val many = minOf(32, n); val sample = (0 until many).map { (it * 2 + 1) * n / (many * 2) }.distinct().map { p -> runCatching { l.lines(p) } }
            if (sample.all { it.isFailure }) throw sample.first().exceptionOrNull()!!
            sample.count { hasText(it.getOrDefault(emptyList())) } * 2 >= sample.size
        }

        /** "ar" or "en" by the letters on a sample of the pages; null when there are too few to tell. */
        fun language(ctx: Context, file: File): String? = runCatching {
            TextLayer(ctx, file).use { l ->
                val n = l.count
                val t = (0 until minOf(8, n)).map { it * n / minOf(8, n) }.distinct().joinToString(" ") { p -> l.rawLines(p).joinToString(" ") { it.text } }
                val ar = t.count { isArabicLetter(it) }; val la = t.count { it in 'a'..'z' || it in 'A'..'Z' }
                if (ar + la < 40) null else if (ar >= la) "ar" else "en"
            }
        }.getOrNull()

        /** A page counts as real text when it has enough letters and they are not mojibake from a broken font map. */
        fun hasText(lines: List<Line>): Boolean =
            lines.sumOf { l -> l.text.count { it.isLetterOrDigit() } } >= 20 && !garbled(lines.joinToString("\n") { it.text })

        /**
         * True when a page's stored text is broken: characters no font can show (private-use, unassigned, the
         * replacement sign, box glyphs) or one Arabic letter repeated through every word, which is how a PDF with a
         * wrong character map comes out. Such a page is read from its image instead.
         */
        fun garbled(text: String): Boolean {
            var letters = 0; var arabic = 0; var bad = 0; var sheen = 0
            fun odd(ch: Char): Boolean { val t = Character.getType(ch)
                return ch == '\uFFFD' || ch in '\u25A0'..'\u25FF' || t == Character.PRIVATE_USE.toInt() || t == Character.UNASSIGNED.toInt() ||
                    (t == Character.CONTROL.toInt() && !ch.isWhitespace()) }
            for ((i, ch) in text.withIndex()) {
                if (ch.isLetter()) letters++
                if (ch in '\u0600'..'\u06FF') arabic++
                if (ch == 'ش') sheen++
                // only an odd sign stuck inside a word counts: a bullet or a symbol before a space is normal
                if (odd(ch) && (text.getOrNull(i - 1)?.isLetter() == true || text.getOrNull(i + 1)?.isLetter() == true)) bad++
            }
            if (letters == 0) return bad > 0
            return bad * 50 > letters || (arabic >= 40 && sheen * 5 > arabic)
        }
    }
}
