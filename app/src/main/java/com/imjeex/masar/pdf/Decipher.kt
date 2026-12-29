package com.imjeex.masar.pdf

import java.nio.charset.Charset

/**
 * Old Arabic books were often set with fonts that keep some of their shapes under the numbers of Latin letters: the page is right
 * to the eye, but its text says "صباحاQ" for «صباحا،» and "Hيكن" for «لم يكن». What each such code stands for is told by the
 * book itself: of all the letters it could be, the right ones are those that make words, again and again.
 */
object Decipher {
    /** Has the book a code inside its Arabic words at all, or is it all in the wrong letters? */
    fun needed(pages: List<List<Glyph>>): Boolean = shifted(pages) != null || pages.sumOf { p -> (1 until p.size - 1).count { odd(p[it].c) && (arabic(p[it - 1].c) || arabic(p[it + 1].c)) } } >= LEAST

    /** What each code of a book stands for: letters, a comma, or nothing ("", a mark that cannot be told). */
    fun learn(given: List<List<Glyph>>): Map<Char, String> {
        shifted(given)?.let { return it }
        val pages = given.map(::bare)
        val seen = HashMap<String, Int>(); val sizes = HashMap<Char, FloatArray>()
        for (p in pages) {
            val tall = p.filter { arabic(it.c) }.map { it.top - it.bot }.sorted().let { if (it.isEmpty()) 0f else it[(it.size * .85f).toInt().coerceAtMost(it.size - 1)] }; if (tall <= 0f) continue
            for (g in p) if (odd(g.c)) sizes.getOrPut(g.c) { FloatArray(3) }.let { it[0] += 1f; it[1] += (g.top - g.bot) / tall; it[2] += (g.r - g.l) / tall }
            val w = StringBuilder()
            fun end() { if (w.any(::arabic) || w.length == 1 && odd(w[0])) seen.merge(w.toString(), 1, Int::plus); w.setLength(0) }
            for (g in p) if (g.c.isWhitespace() || g.c in STOPS || g.c.isDigit()) end() else if (g.c != '\u0640' && !PlacedText.mark(g.c)) w.append(g.c)
            end()
        }
        // a letter by itself may be just that; one that is found inside the words too is a word there
        seen.keys.removeAll { w -> w.length == 1 && odd(w[0]) && seen.keys.count { w[0] in it } < 3 }
        val plain = seen.filterKeys { w -> w.all(::arabic) }
        val codes = seen.keys.flatMap { w -> w.filter(::odd).toSet() }.toSet()
        val found = HashMap<Char, String>()
        fun words(c: Char): Map<String, Int> { val out = HashMap<String, Int>(); for ((w, n) in seen) if (c in w) { val s = put(w, found, c); if (s.none { it != c && odd(it) }) out.merge(s, n, Int::plus) }; return out }
        // the commonest first: what is known of one helps to read the words of the next; and once more with all of them known
        for (round in 0..1) for (c in codes.sortedByDescending { c -> seen.entries.sumOf { if (c in it.key) it.value else 0 } }) {
            found.remove(c); val all = words(c); val n = all.values.sum(); if (n < LEAST) continue
            val size = sizes[c] ?: continue; val small = size[1] / size[0] < .65f && size[2] / size[0] < .65f
            val some = all.entries.sortedByDescending { it.value }.take(MANY).associate { it.key to minOf(it.value, 6) }
            // a sign may be thrown away only where it stands inside the words: a quotation mark is at their ends
            val inside = all.entries.sumOf { (w, k) -> if (w.indexOf(c) in 1 until w.length - 1) k else 0 } / n.toFloat()
            val own = c.isLetter() || c.isISOControl() || Character.getType(c) == Character.PRIVATE_USE.toInt()
            val s = pick(c, some, plain, small && (own || inside > .6f), n, if (inside > .6f) 8 else 20) ?: continue
            val last = all.entries.sumOf { if (it.key.endsWith(c)) it.value else 0 }
            found[c] = if (s.isEmpty() && last > n * .9f) "،" else s
        }
        return found
    }

    /** The letters that make words of [words] in the place of [c]; "" when they are words without it; null when nothing does. */
    private fun pick(c: Char, words: Map<String, Int>, plain: Map<String, Int>, small: Boolean, n: Int, sure: Int): String? {
        val all = words.values.sum().toFloat()
        fun cost(s: String): Float { var x = 0f; for ((w, k) in words) { val r = w.replace(c.toString(), s)
            // a word that the book also writes without the code does not need it: no font has two codes for one thing
            x += (minOf(Lexicon.cost(r), Lexicon.NO_WORD + 2f) + (if (s.isNotEmpty() && r in plain) 4f else 0f)) * k }; return x / all }
        var best: String? = null; var least = Float.MAX_VALUE
        for (s in LETTERS) cost(s).let { if (it < least) { least = it; best = s } }
        if (small) cost("").let { if (it < least) { least = it; best = "" } }
        val s = best ?: return null
        fun known(s: String) = words.entries.sumOf { (w, k) -> if (Lexicon.known(w.replace(c.toString(), s))) k else 0 } / all
        // nearly every word takes a ك or a و before it: where the words are whole without the code, it is no letter
        if (s.isNotEmpty() && known("") > .85f) return null
        return if (known(s) >= (if (n < 20 && s.isNotEmpty()) .9f else .75f) && (s.isNotEmpty() || n >= sure)) s else null
    }

    /** The page with its codes read. A code that is part of a Latin word stays what it is: "IQ" is no comma. */
    fun read(given: List<Glyph>, codes: Map<Char, String>): List<Glyph> {
        val page = bare(given)
        if (codes.isEmpty() || page.none { it.c in codes }) return page
        val whole = codes.size > WHOLE
        val out = ArrayList<Glyph>(page.size + 16); var i = 0
        while (i < page.size) {
            if (!odd(page[i].c)) { out.add(page[i]); i++; continue }
            // "I.Q" is one word too
            var j = i; while (j < page.size && (odd(page[j].c) || page[j].c in ".'’-&" && page.getOrNull(j + 1)?.let { odd(it.c) } == true)) j++
            val run = page.subList(i, j)
            if (whole || run.all { it.c in codes || !odd(it.c) } && (near(page, i - 1, -1) || near(page, j, 1))) for (g in run) open(g, codes[g.c], out) else for ((k, g) in run.withIndex()) {
                // the comma of an Arabic sentence that touches a Latin word: "QJohn", but not "IQ" nor "Queen"
                val next = run.getOrNull(k + 1)?.c; val queen = next == 'u' || next == 'U' && run.getOrNull(k + 2)?.c?.isLowerCase() != true
                val comma = codes[g.c] == "،" && (run.size == 1 || k == 0 && !queen || k == run.size - 1 && run[k - 1].c.isLowerCase())
                open(g, if (comma) "،" else null, out)
            }
            i = j
        }
        return out
    }
    /** A sign that stands right over a letter is one of its marks, whatever it is called: what is read has a place of its own on the line. */
    private fun bare(page: List<Glyph>): List<Glyph> = if (page.none { sign(it.c) }) page else page.map { g ->
        if (sign(g.c) && page.any { o -> arabic(o.c) && g.l > o.l - 1f && g.r < o.r + 1f && g.bot > o.top - (o.top - o.bot) * .4f && g.bot < o.top + (o.top - o.bot) }) Glyph('\uFFFD', g.l, g.r, g.bot, g.top) else g }
    /** Is the next thing with a letter an Arabic one, on this side? */
    private fun near(page: List<Glyph>, from: Int, step: Int): Boolean { var k = from; while (k in page.indices && page[k].c.let { it != '\n' && it != '\r' && !it.isLetter() && it !in '\u0660'..'\u0669' && !odd(it) || it == '\u0640' }) k += step; return page.getOrNull(k)?.let { arabic(it.c) || it.c in '\u0660'..'\u0669' } == true }
    /** One shape that is several letters: each stands in nearly the whole of it, the first a little to the right. */
    private fun open(g: Glyph, s: String?, out: MutableList<Glyph>) {
        if (s == null) { out.add(g); return }
        if (s.isEmpty()) { out.add(Glyph('\uFFFD', g.l, g.r, g.bot, g.top)); return }
        val step = (g.r - g.l) * .06f; val n = s.length - 1
        for ((k, c) in s.withIndex()) out.add(Glyph(c, g.l + step * (n - k), g.r - step * k, g.bot, g.top))
    }

    /** A whole book in the Windows code page for Arabic that says it is Latin: "ÇáßÊÇÈ" is «الكتاب». */
    private fun shifted(pages: List<List<Glyph>>): Map<Char, String>? {
        val text = pages.joinToString("\n") { p -> p.joinToString("") { it.c.toString() } }
        val high = text.count { it in '\u00C0'..'\u00FF' }; if (high < 200 || high < text.count { it.isLetter() } * .6f) return null
        val page = runCatching { Charset.forName("windows-1256") }.getOrNull() ?: return null
        val map = HashMap<Char, String>(); for (b in 0x80..0xFF) { val a = String(byteArrayOf(b.toByte()), page)[0]; for (from in listOf(b.toChar(), String(byteArrayOf(b.toByte()), Charset.forName("windows-1252"))[0])) if (from != '\uFFFD' && a != '\uFFFD') map[from] = a.toString() }
        return map.takeIf { Lexicon.strange(listOf(text.map { c -> map[c] ?: c.toString() }.joinToString(""))) < .3 }
    }

    private fun put(w: String, found: Map<Char, String>, but: Char) = buildString { for (c in w) append(if (c == but) c.toString() else found[c]?.let { if (it == "،") "" else it } ?: c.toString()) }
    private fun arabic(c: Char) = c in '\u0621'..'\u064A' && c != '\u0640'
    /** What has no place inside an Arabic word: a Latin letter, a code for no character, a sign that is not one of a sentence's. */
    private fun odd(c: Char) = !c.isWhitespace() && c !in STOPS && !c.isDigit() && c !in '\u0600'..'\u06FF' && c !in '\uFB50'..'\uFEFF' && c !in '\u2000'..'\u206F' && c != '\uFFFD' && c != '\uFFFE' && c != '\uFFFF'
    private fun sign(c: Char) = odd(c) && !c.isLetter() && !c.isISOControl()
    private const val STOPS = ".,:;()«»!?-–—…'“”‘’*[]{}/\\%+=&•،؛؟|<>_"
    private const val ALPHABET = "ابتثجحخدذرزسشصضطظعغفقكلمنهويىةءآأإؤئ"
    private val LETTERS = ALPHABET.map { it.toString() } + ALPHABET.flatMap { a -> ALPHABET.map { b -> "$a$b" } } + listOf("الله", "لله", "لمح", "لمج", "لمخ", "محم")
    private const val LEAST = 6
    /** More codes than this are a whole alphabet. */
    private const val WHOLE = 60
    private const val MANY = 120
}
