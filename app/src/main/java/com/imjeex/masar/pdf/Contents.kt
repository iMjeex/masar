package com.imjeex.masar.pdf

import java.text.Normalizer
import kotlin.math.abs

/**
 * The contents page printed in the book: its titles, the page number beside each, and which page of the file that number
 * really is (a book's own numbers often begin after its first pages). Works on plain lines, so it is the same for a typeset
 * book and for a page read from its picture.
 */
object Contents {
    data class Entry(val title: String, val printed: Int)

    private val WORD = Regex("^\\W*(?:جدول\\s+)?(?:ال)?(?:محتويات|محتوى|فهرس|فهرست|فهارس|موضوعات|contents|table of contents|index)(?:\\s+(?:الكتاب|المحتويات|الموضوعات|العام|عام|الفصول))?\\W*$", RegexOption.IGNORE_CASE)
    private val COLUMN = Regex("^\\W*(?:ال)?(?:صفحة|موضوع|عنوان|رقم الصفحة|page)(?:\\s+(?:ال)?(?:صفحة|موضوع|عنوان|رقم الصفحة))?\\W*$", RegexOption.IGNORE_CASE)
    private const val GAP = "[\\s.…·•_|ـ\\-–—:،]"
    private val TAIL = Regex("^(.*?\\p{L}.*?)$GAP*?(?:(?<=[\\s.…·•_|ـ\\-–—:،])|(?<=\\p{L}))(\\d{1,4})$GAP*$")
    private val HEAD = Regex("^$GAP*(\\d{1,4})$GAP+(\\D*\\p{L}.*)$")
    private val ALONE = Regex("^$GAP*(\\d{1,4})$GAP*$")
    private val LEADERS = Regex("(?:[.…·•_ـ\\-–—]\\s?){3,}")
    private val INLINE = Regex("(\\p{L}.*?)$GAP+(\\d{1,4})(?=\\s+\\p{L}|\\s*$)")
    private val NUMBER = Regex("\\d+")
    private val CHAPTER = Regex("^(?:(?:ال)?(?:فصل|باب)|chapter)(?=[\\s:]|$)", RegexOption.IGNORE_CASE)
    private val PART = Regex("^(?:(?:ال)?(?:جزء|قسم|باب|فصل)|part|chapter|book)\\s+\\S+(?:\\s+عشر)?$", RegexOption.IGNORE_CASE)
    private val SLUG = Regex("\\.indd\\s+\\d+")

    /** A page of the preface, numbered "vii": its line ends there, and is not the start of the next title. */
    private val ROMAN = Regex("$GAP[ivxl]{1,7}$GAP*$")
    /** Converted text holds a whole paragraph in one line: only what may be an entry is tried, for these patterns are slow on long lines. */
    private fun tail(l: String) = if (l.length > 300 || !l.trimEnd { it.isWhitespace() || it in ".…·•_|ـ-–—:،" }.let { it.isNotEmpty() && it.last().isDigit() }) null else TAIL.find(l)

    fun digits(s: String) = buildString { for (ch in s) append(if (ch.isDigit()) '0' + Character.digit(ch, 10) else ch) }

    /** Letters and digits only, one form for each letter: how two writings of the same title are compared. */
    fun norm(s: String): String = Normalizer.normalize(digits(s), Normalizer.Form.NFKC).lowercase().mapNotNull { ch ->
        when (ch) { 'أ', 'إ', 'آ', 'ٱ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; 'ـ' -> null; else -> if (ch.isLetterOrDigit()) ch else null }
    }.joinToString("")

    private fun tidy(s: String): String = s.replace(LEADERS, " ").replace(Regex("^[\\s.…·•_|\\-–—:،]+|[\\s.…·•_|\\-–—:،]+$"), "")
        .replace(Regex("^((?:ال)?(?:فصل|باب|قسم|جزء))\\s*[:.]\\s*(\\d+)\\s*"), "$1 $2: ")          // "الفصل :1" as the file stores it
        .replace(Regex("^القصل(?=\\s)"), "الفصل")
        .replace(Regex("\\s+"), " ").trim().trimEnd(':')

    /** The entries on one page, in order. */
    fun entries(page: List<String>): List<Entry> {
        val lines = page.map { digits(it).replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "").trim() }
            .filter { it.isNotEmpty() && !SLUG.containsMatchIn(it) && !word(it) && !COLUMN.matches(it) }.flatMap(::apart)
        val tail = lines.count { tail(it) != null }; val head = lines.count { HEAD.matches(it) }
        val out = ArrayList<Entry>()
        val alone = lines.mapNotNull { ALONE.find(it)?.groupValues?.get(1)?.toInt() }
        val titles = lines.filter { l -> l.any { it.isLetter() } }
        // read as two columns: all the numbers, then all the titles
        if (alone.size >= 3 && tail + head <= alone.size / 3) {
            val numbers = if (alone.size == titles.size + 1) alone.dropLast(1) else alone      // the page's own number is the last
            return if (numbers.size == titles.size) titles.mapIndexed { i, s -> Entry(tidy(s), numbers[i]) } else emptyList()
        }
        if (head > tail) {
            for (l in lines) {
                val m = HEAD.find(l)
                if (m != null) out.add(Entry(tidy(m.groupValues[2]), m.groupValues[1].toInt()))
                else if (out.isNotEmpty() && l.any { it.isLetter() } && l.length < 60) out[out.lastIndex] = out.last().let { it.copy(title = "${it.title} ${tidy(l)}") }
            }
            return out
        }
        val wait = ArrayList<String>()          // a title that goes on to the next line, where its number is
        fun add(rest: String, n: Int) {
            // "الجزء الأول" with no number of its own opens where the entry after it does
            while (wait.isNotEmpty() && PART.matches(tidy(wait.first()))) out.add(Entry(tidy(wait.removeAt(0)), n))
            val title = tidy((wait.takeLast(2) + rest).joinToString(" ")); wait.clear()
            if (title.any { it.isLetter() }) out.add(Entry(title, n))
        }
        for (l in lines) {
            val m = tail(l); val n = ALONE.find(l)
            if (m != null) add(m.groupValues[1], m.groupValues[2].toInt())
            else if (n != null) { if (wait.isNotEmpty()) add("", n.groupValues[1].toInt()) }
            else if (ROMAN.containsMatchIn(l)) wait.clear()
            else wait.add(l)
        }
        return out
    }

    /** Several entries run together on one line are parted. */
    private fun apart(l: String): List<String> {
        val dotted = LEADERS.findAll(l).count(); val numbers = NUMBER.findAll(l).count()
        if (l.length > 4000 || numbers < 2 || (dotted < 2 && numbers < 4)) return listOf(l)
        val m = INLINE.findAll(l).toList()
        if (m.size < 2 || (dotted < 2 && m.size < 4)) return listOf(l)
        val n = m.map { it.groupValues[2].toInt() }
        return if (n.zipWithNext().all { (a, b) -> a <= b }) m.map { it.value } else listOf(l)
    }

    /**
     * Page numbers only go up. A number misread so that it breaks the order is repaired when leaving out a stray first or
     * last digit (a ruled line read as 1) puts it back in order; an entry that cannot be placed is left out.
     */
    fun inOrder(list: List<Entry>, pageCount: Int): List<Entry> {
        val n = list.size; if (n == 0) return list
        val best = IntArray(n) { 1 }; val from = IntArray(n) { -1 }
        fun ok(i: Int) = list[i].printed in 1..pageCount + 60
        for (i in 0 until n) { if (!ok(i)) { best[i] = 0; continue }; for (j in 0 until i) if (ok(j) && list[j].printed <= list[i].printed && best[j] + 1 > best[i]) { best[i] = best[j] + 1; from[i] = j } }
        var at = best.indices.maxByOrNull { best[it] } ?: return emptyList()
        val keep = HashSet<Int>(); while (at >= 0) { if (best[at] == 0) break; keep.add(at); at = from[at] }
        return list.mapIndexedNotNull { i, e ->
            if (i in keep) return@mapIndexedNotNull e
            val low = (i - 1 downTo 0).firstOrNull { it in keep }?.let { list[it].printed } ?: 1
            val high = (i + 1 until n).firstOrNull { it in keep }?.let { list[it].printed } ?: (pageCount + 60)
            val s = e.printed.toString()
            listOf(s.drop(1), s.dropLast(1), s.drop(1).dropLast(1)).mapNotNull { it.toIntOrNull() }.firstOrNull { it in low..high }?.let { e.copy(printed = it) }
        }
    }

    /** How many of the numbers follow each other upwards, some left out. */
    fun climb(n: List<Int>): Int { val b = IntArray(n.size); for (i in n.indices) { b[i] = 1; for (j in 0 until i) if (n[j] <= n[i]) b[i] = maxOf(b[i], b[j] + 1) }; return b.maxOrNull() ?: 0 }

    /** "المحتويات", also when a letter or two of it was misread. */
    private fun word(l: String): Boolean = l.length < 60 && (WORD.matches(l) || norm(l).let { n -> n.length in 5..14 && WORDS.any { w -> abs(w.length - n.length) <= 1 && distance(w, n) <= if (w.length > 7) 2 else 1 } })
    private val WORDS = listOf("المحتويات", "الفهرس", "فهرس الموضوعات", "فهرس المحتويات", "محتويات الكتاب", "contents").map(::norm)
    fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) { val next = IntArray(b.length + 1); next[0] = i + 1; for (j in b.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (a[i] == b[j]) 0 else 1); row = next }
        return row[b.length]
    }

    /** The same title as it is written among [lines], when one of them is nearly it. */
    fun spell(title: String, lines: List<String>): String {
        val t = norm(title); if (t.length < 4) return title
        val one = lines.map { tidy(digits(it).replace(Regex("[\\s.…]*\\d+\\s*$"), "").replace(Regex("^\\s*\\d+[\\s.…|]+"), "")) }.filter { it.length in 3..90 }.minByOrNull { distance(norm(it), t) } ?: return title
        return if (distance(norm(one), t) * 4 <= t.length) one else title
    }

    fun titled(page: List<String>) = page.take(6).any { word(digits(it).trim()) }

    /**
     * One number for each row of a page read from its picture: where the likeliest readings break the order of the page, the
     * likeliest one that keeps it. Null where none does.
     */
    fun settle(rows: List<List<Pair<Int, Float>>?>): List<Int?> {
        val first = rows.map { it?.firstOrNull()?.takeIf { r -> r.second > 0.6f }?.first }
        val at = first.indices.filter { first[it] != null }; val best = HashMap<Int, Int>(); val from = HashMap<Int, Int>()
        for (i in at) { best[i] = 1; for (j in at) { if (j >= i) break; if (first[j]!! <= first[i]!! && best[j]!! + 1 > best[i]!!) { best[i] = best[j]!! + 1; from[i] = j } } }
        val keep = HashSet<Int>(); var k = at.maxByOrNull { best[it]!! }; while (k != null) { keep.add(k); k = from[k] }
        val out = first.mapIndexed { i, n -> if (i in keep) n else null }.toMutableList()
        for (i in rows.indices) if (out[i] == null && rows[i] != null) {
            val low = (i - 1 downTo 0).firstNotNullOfOrNull { out[it] } ?: 1; val high = (i + 1 until rows.size).firstNotNullOfOrNull { out[it] } ?: Int.MAX_VALUE
            // a stray stroke read as a digit is left out only when nothing else fits
            out[i] = rows[i]!!.firstOrNull { it.first in low..high && it.second > 0.35f }?.first
                ?: rows[i]!!.firstOrNull()?.first?.toString()?.let { s -> listOf(s.drop(1), s.dropLast(1)) }?.firstNotNullOfOrNull { s -> s.toIntOrNull()?.takeIf { it in low..high } }
        }
        return out
    }

    class Found(val pages: List<Int>, val entries: List<Entry>)

    /** Pages where the contents may be: the first ones, then the last ones (many Arabic books end with it). */
    fun places(count: Int): List<Int> = ((0 until minOf(30, count)) + (maxOf(30, count - 20) until count)).toList()

    /** The contents among [places], each page's lines given by [lines]. */
    fun find(count: Int, lines: (Int) -> List<String>): Found? {
        var best: Found? = null; var named = false          // a page that calls itself the contents comes before any other list
        val seen = HashSet<Int>()
        for (p in places(count)) {
            if (p in seen) continue
            val page = lines(p); val titled = titled(page)
            val first = entries(page)
            val full = page.count { l -> l.any { it.isLetter() } }
            // a page that does not call itself the contents must be nothing else but titles and numbers
            if (first.size < (if (titled) 2 else 8) || (!titled && first.size * 10 < full * 7)) continue
            val pages = arrayListOf(p); val all = ArrayList(first)
            var q = p + 1
            while (q < count && q - p < 12) {
                val more = entries(lines(q)); val letters = lines(q).count { l -> l.any { it.isLetter() } }
                val last = inOrder(all, count).lastOrNull()?.printed ?: 0
                // numbers that begin again are another list: a fuller contents after a short one, or the figures
                if (more.size < 2 || more.size * 10 < letters * 4 || more.count { it.printed < last } * 2 > more.size || (more.first().printed < last && titled(lines(q)))) break
                all.addAll(more); pages.add(q); q++
            }
            seen.addAll(pages)
            val good = inOrder(all, count)
            if (good.size < 3 || good.size * 10 < all.size * 7) continue
            // a numbered list or a list of sources only counts 1, 2, 3
            if (!titled && good.last().printed - good.first().printed < good.size * 1.3f) continue
            if (best == null || (titled && !named) || (titled == named && good.size > best.entries.size)) { best = Found(pages, good); named = titled }
        }
        return best
    }

    /** The printed number of a page: a first or last line that is a number and nothing else. */
    fun footer(page: List<String>): Int? = listOfNotNull(page.lastOrNull(), page.firstOrNull()).firstNotNullOfOrNull { ALONE.find(digits(it).trim())?.groupValues?.get(1)?.toInt() }

    private fun opens(title: String, top: List<String>): Boolean {
        if (title.length < 3) return false
        if (top.any { it == title }) return true
        return title.length >= 8 && top.joinToString("").contains(title)
    }

    /**
     * Puts each entry on its page of the file. [numbers]: page of the file to the number printed on it, as many as are known.
     * [top]: a page's first lines through [norm], empty when the page is not read. What most numbers and titles agree on is the
     * book's shift; a title seen at the top of a page close by settles its own entry.
     */
    fun place(found: Found, count: Int, numbers: Map<Int, Int>, top: (Int) -> List<String>): List<Chapter> {
        val votes = HashMap<Int, Int>()
        for ((p, n) in numbers) votes.merge(p - n, 1, Int::plus)
        val tops = List(count) { if (it in found.pages) emptyList() else top(it) }
        val names = found.entries.map { norm(it.title) }
        for ((i, e) in found.entries.withIndex()) tops.indexOfFirst { opens(names[i], it) }.takeIf { it >= 0 }?.let { votes.merge(it - e.printed, 2, Int::plus) }
        val shift = votes.maxWithOrNull(compareBy({ it.value }, { -abs(it.key + 1) }))?.takeIf { it.value >= 2 }?.key ?: -1
        var last = 0
        val placed = found.entries.mapIndexedNotNull { i, e ->
            val want = e.printed + shift
            val at = (listOf(0, 1, -1, 2, -2, 3, -3).map { want + it }.firstOrNull { it in 0 until count && it >= last && opens(names[i], tops[it]) } ?: want)
            if (at !in 0 until count) null else { last = maxOf(last, at); Chapter(e.title, at) }
        }
        return main(placed)
    }

    /** When the contents list numbered chapters with many small titles under them, the chapters are what the reader looks for. */
    private fun main(list: List<Chapter>): List<Chapter> {
        val big = list.count { CHAPTER.containsMatchIn(it.title) }
        return if (big >= 3 && list.size - big > big) list.filter { CHAPTER.containsMatchIn(it.title) || Chapters.NAMED.matches(it.title) } else list
    }
}
