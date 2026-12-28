package com.imjeex.masar.pdf

import android.content.Context
import android.os.ParcelFileDescriptor

import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import java.io.File
import kotlin.math.abs

/** Where a chapter begins: book page and, in a text book, the place in that page's text. An empty [title]: the file has no name for it that a reader can use, only its page. */
data class Chapter(val title: String, val page: Int, val offset: Int = 0, val about: String = "")

/** Where a book's chapters are read from in its file and its text. Nothing is made up. */
object Chapters {
    /** The PDF's own list of chapters, when it has a real one: not a list of page numbers or broken names. */
    fun outline(ctx: Context, pdf: File, pages: Int): List<Chapter> = runCatching {
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            val doc = PdfiumCore(ctx).newDocument(fd)
            try {
                var level: List<PdfDocument.Bookmark> = doc.getTableOfContents()
                // some books put everything under one entry named after the book
                while (level.size == 1 && level[0].children.isNotEmpty()) level = level[0].children
                level.mapNotNull { m ->
                    val p = m.pageIdx.toInt(); if (p !in 0 until pages) null else Chapter(name(m.title.orEmpty()), p)
                }.sortedBy { it.page }.takeIf { all -> val l = all.filter { it.title.isNotEmpty() }; l.size >= 2 && l.count { PAGE_NAME.matches(it.title) } * 2 <= l.size && l.distinctBy { it.page }.size >= 2 }.orEmpty()
            } finally { doc.close() }
        }
    }.getOrDefault(emptyList())
    /** An entry's name without what a machine left in it, or nothing when that was all there was: "Chapter-11.xhtml", "</p>". */
    fun name(t: String) = t.replace(TAG, " ").replace(Regex("\\s+"), " ").trim().let { if (named(it) && !PART.matches(it)) it else "" }
    private val TAG = Regex("</?[a-z][^<>]*>|^/?[a-z][a-z0-9]{0,9}>|&(?:[a-z]+|#\\d+);", RegexOption.IGNORE_CASE)
    private val PART = Regex("\\S*\\.(?:x?html?|xml|txt|jpe?g|png|svg|epub|css)(?:#\\S*)?|(?:split|index|part|text|section|chapter|page|id)?[_.-]?\\d*(?:[_-]split[_-]?\\d+)", RegexOption.IGNORE_CASE)
    /** The title that stands alone on top of a page, for an entry without a name. */
    fun titleOn(text: String): String = text.split('\n').map { it.trim() }.firstOrNull { it.isNotEmpty() }?.takeIf { it.length in 3..70 && it.count(Char::isLetter) >= 3 && it.last() !in ".،؛,;" && text.trim().length > it.length + 40 }.orEmpty()
    /** A name a reader can use. The file names of joined PDFs ("11111222333"), web addresses and broken letters are none. */
    fun named(t: String) = t.isNotEmpty() && !TextLayer.garbled(t) && !ADDRESS.containsMatchIn(t) && !(' ' !in t && FILE.containsMatchIn(t)) && (t.any { it.isLetter() } || t.count { it.isDigit() } in 1..3)
    private val ADDRESS = Regex("www\\.|https?:|\\.(?:pdf|docx?|indd)$", RegexOption.IGNORE_CASE)
    private val FILE = Regex("\\.(?:com|net|org)\\b", RegexOption.IGNORE_CASE)
    private val PAGE_NAME = Regex("^(?:page|p|صفحة|ص|blank page|cover)?[\\s._-]*[0-9٠-٩ivx]*$", RegexOption.IGNORE_CASE)

    /** The last resort, for a typeset book with no contents page: a short line in larger letters that opens a page. */
    fun large(pages: List<List<TextLayer.Line>>): List<Chapter> {
        val body = pages.flatten().filter { it.text.length > 30 }.map { it.size }.sorted().let { if (it.size < 50) return emptyList() else it[it.size / 2] }
        val out = ArrayList<Chapter>(); val times = HashMap<String, Int>()
        for ((p, page) in pages.withIndex()) {
            val i = page.take(4).indexOfFirst { it.size >= body * 1.25f && it.text.length in 3..60 && it.text.count(Char::isLetter) >= 3 && it.text.last() !in ".،؛" }
            if (i < 0 || page.size < 6) continue           // a title page or a part's name alone has no body under it
            // a heading that goes on to a second line
            val more = page.getOrNull(i + 1)?.takeIf { it.size >= body * 1.25f && it.text.length <= 60 && it.text.any(Char::isLetter) }
            val title = listOfNotNull(page[i].text, more?.text).joinToString(" ")
            if (times.merge(title, 1, Int::plus) == 1) out.add(Chapter(title, p))
        }
        val named = out.filter { times[it.title] == 1 }
        return if (named.size in 3..pages.size / 3) named else emptyList()
    }

    // ---------- the numbers of chapters, spelled out
    private val UNITS = listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر")
    /** "الأول" to "التاسع والتسعون": 1 is at place 0. */
    private val ORDINALS: List<String> = UNITS + (listOf("الحادي") + UNITS.subList(1, 9)).map { "$it عشر" } +
        listOf("العشرون", "الثلاثون", "الأربعون", "الخمسون", "الستون", "السبعون", "الثمانون", "التسعون").flatMap { ten -> listOf(ten) + (listOf("الحادي") + UNITS.subList(1, 9)).map { "$it و$ten" } }
    private val ORDINAL_KEYS = ORDINALS.map(Contents::norm)
    private val KIND = Regex("^(?:[\\d|اإأ.\\-]{1,2}\\s+)?(الفصل|الباب|القسم|الجزء|المبحث)\\s+(.+)$")

    /** Which chapter the words after "الفصل" say it is, when they say it plainly or with one letter lost or misread: its place in [ORDINALS] and how many words that took. */
    private fun ordinal(words: List<String>): Pair<Int, Int>? {
        for (n in minOf(4, words.size) downTo 1) { val exact = ORDINAL_KEYS.indexOf(Contents.norm(words.take(n).joinToString(" "))); if (exact >= 0) return exact to n }
        // one letter may be wrong, but only when nothing else follows (the next word may be the title's own: "الثاني عمر بن الخطاب"),
        // when no other number is as near, and when it is not another word
        val key = Contents.norm(words.joinToString(" ")); if (words.size > 4 || key.length < 5 || key in NOT_NUMBERS) return null
        return ORDINAL_KEYS.indices.filter { abs(ORDINAL_KEYS[it].length - key.length) <= 1 && Contents.distance(ORDINAL_KEYS[it], key) <= 1 }.singleOrNull()?.let { it to words.size }
    }
    private val NOT_NUMBERS = listOf("الثانوي", "الثانوية", "الأولي", "الأولية", "الأولى", "السابق", "السابقة", "الثالوث", "السادة", "الرابح", "الرابط", "الخاص", "العاشق", "الأصول", "الأدل", "التابع", "السامع", "السائل").map(Contents::norm).toSet()

    /**
     * "الفصل الا ني" is "الفصل الثاني", and a ruled line before a title is no "1". What cannot be read at all is settled by the
     * chapters on both sides. The words after the number are the book's own and stay as they are.
     */
    fun spelled(titles: List<String>): List<String> {
        class T(val kind: String, val no: Int?, val rest: String, val raw: String)
        val parts = titles.map { t -> KIND.find(t)?.let { m -> val w = m.groupValues[2].split(' ').filter { it.isNotEmpty() }
            // the number ends at a mark: "الأول: البداية"
            val end = w.indexOfFirst { it.last() in ":.-–—،" }.let { if (it < 0) w.size else it + 1 }
            val bare = w.take(end).map { it.trimEnd(':', '.', '-', '–', '—', '،') }.filter { it.isNotEmpty() }
            val o = ordinal(bare)
            T(m.groupValues[1], o?.first, if (o == null) "" else w.drop(o.second).joinToString(" ").let { r -> if (o.second <= bare.size && w.getOrNull(o.second - 1)?.last() == ':') ": $r" else if (r.isEmpty()) "" else " $r" }, t) } }
        return parts.mapIndexed { i, p ->
            if (p == null) return@mapIndexed titles[i]
            val of = parts.withIndex().filter { it.value?.kind == p.kind }
            val at = of.indexOfFirst { it.index == i }
            val no = p.no ?: of.getOrNull(at - 1)?.value?.no?.let { b -> of.getOrNull(at + 1)?.value?.no?.takeIf { it == b + 2 }?.let { b + 1 } }.takeIf { KIND.find(p.raw)!!.groupValues[2].let { r -> r.length <= 12 && r.none(Char::isDigit) } }
            if (no == null) p.raw else "${p.kind} ${ORDINALS[no]}${p.rest}".trimEnd(' ', ':')
        }
    }

    /**
     * A printed contents page can be wrong, or a few unnumbered pages may stand between: each chapter is moved to the page
     * near by that has its title on top, as far as the [texts] show it.
     */
    fun onTheirPages(list: List<Chapter>, texts: List<String>): List<Chapter> {
        val names = list.map { Contents.norm(it.title) }; val known = names.toSet()
        val tops = texts.map { t -> t.split('\n').asSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(12).map(Contents::norm).toList() }
            // a page with several of the titles is the contents itself
            .map { l -> if (l.count { it in known } >= 3) emptyList() else l.take(4) }
        var last = 0
        return list.mapIndexed { i, ch ->
            // a title may stand on two lines
            val here = tops.getOrNull(ch.page)?.joinToString("")?.contains(names[i]) == true
            val at = if (names[i].length < 8 || here) null else (0..10).flatMap { listOf(ch.page + it, ch.page - it) }.firstOrNull { it >= last && tops.getOrNull(it)?.contains(names[i]) == true }
            ch.copy(page = at ?: ch.page).also { last = maxOf(last, it.page) }
        }
    }

    /**
     * What each chapter is about, for a book whose chapters have a number and no name: the sentence that stands under the
     * number on the chapter's own page, before the first small heading. Told only when most of the chapters have both, so that the first
     * lines of a story are not taken for it.
     */
    fun about(list: List<Chapter>, texts: List<String>): List<Chapter> {
        fun bare(t: String) = KIND.find(t)?.let { m -> ordinal(m.groupValues[2].split(' '))?.second == m.groupValues[2].split(' ').size } == true
        val mine = list.indices.filter { bare(list[it].title) }
        val said = mine.associateWith { i ->
            val key = Contents.norm(list[i].title); val lines = texts.getOrElse(list[i].page) { "" }.lines().map { it.trim() }
            val at = lines.withIndex().filter { it.value.isNotEmpty() }.take(4).firstOrNull { Contents.norm(it.value) == key }?.index ?: return@associateWith null
            // a sentence may stand on several lines of its paragraph
            val rest = lines.drop(at + 1).dropWhile { it.isEmpty() }; val line = rest.takeWhile { it.isNotEmpty() }.joinToString(" ")
            val next = rest.dropWhile { it.isNotEmpty() }.firstOrNull { it.isNotEmpty() }.orEmpty()
            line.takeIf { it.length in 12..220 && next.length in 2..70 && next.last() !in ".،:" }
        }
        // pages not converted yet say nothing either way
        val seen = mine.count { texts.getOrElse(list[it].page) { "" }.isNotBlank() }; val have = said.values.count { it != null }
        if (have < 2 || have * 10 < seen * 8) return list
        return list.mapIndexed { i, ch -> said[i]?.let { ch.copy(about = it) } ?: ch }
    }

    /** Chapters that are only numbers (1, 2, 3 at the top of a page, as in many novels). [first]: the first line of each page. */
    fun numbered(first: List<String?>, english: Boolean): List<Chapter> {
        val at = first.map { l -> l?.let(Contents::digits)?.trim()?.trim('-', '–', '—', '.', '(', ')', ' ')?.takeIf { it.length in 1..3 }?.toIntOrNull() }
        val out = ArrayList<Chapter>(); var p = 0
        while (true) { val q = (p until at.size).firstOrNull { at[it] == out.size + 1 } ?: break; out.add(Chapter(if (english) "Chapter ${out.size + 1}" else "الفصل ${out.size + 1}", q)); p = q + 1 }
        // a page's own number climbs with every page; a chapter goes on for some
        return if (out.size >= 4 && (out.last().page - out.first().page) >= (out.size - 1) * 3 && at.count { it != null } <= out.size * 2) out else emptyList()
    }

    private const val ORD = "(?:ال)?(?:أول|اول|أولى|اولى|ثاني|ثانى|ثانية|ثالث|رابع|خامس|سادس|سابع|ثامن|تاسع|عاشر|حادي|حادى|حادية|عشرون|عشرين|ثلاثون|أربعون|خمسون|أخير)(?:ة)?|[0-9٠-٩]{1,3}|[IVXLC]{1,6}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"
    private val NUMBERED = Regex("^(الفصل|الباب|القسم|الجزء|المبحث|فصل|باب|chapter|part)\\s+((?:$ORD)(?:\\s+(?:عشر|عشرة|و(?:ال)?\\S+ون))?)(?=[\\s:.،\\-–—]|$)(.*)$", RegexOption.IGNORE_CASE)
    val NAMED = Regex("^(المقدمة|مقدمة|تمهيد|تقديم|توطئة|الخاتمة|خاتمة|introduction|preface|foreword|prologue|epilogue|conclusion)(\\s*[:\\-–—].{0,30})?[:.]?$", RegexOption.IGNORE_CASE)

    /** What follows the number is nothing, a name after a mark, or a few words that do not carry a sentence on. */
    private fun heading(rest: String): Boolean {
        val r = rest.trim()
        if (r.isEmpty() || r[0] in ":.-–—،") return true
        val first = r.substringBefore(' ')
        return r.split(' ').size <= 6 && r.last() !in ".،؛" && first !in setOf("من", "في", "هو", "هي", "كان", "كانت", "يبدأ", "يتحدث", "الذي", "التي", "على", "إلى", "بعد", "قبل", "و", "of", "is", "was", "in")
    }

    /** Short lines that say "chapter so-and-so". A page with three or more of them is the table of contents, not chapters. */
    fun headings(pages: List<String>): List<Chapter> {
        val out = ArrayList<Chapter>()
        val lastOf = HashMap<String, String>()     // a chapter's name repeated on top of its pages is not a new chapter
        for ((p, t) in pages.withIndex()) {
            val here = ArrayList<Triple<Chapter, String, String>>()
            var at = 0
            val lines = t.split('\n')
            for ((i, raw) in lines.withIndex()) {
                val line = raw.trim(); val start = at + raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0); at += raw.length + 1
                if (line.isEmpty() || line.length > 70) continue
                val m = NUMBERED.find(line)?.takeIf { heading(it.groupValues[3]) }
                if (m != null) {
                    var title = line
                    // "الفصل الأول" alone: the chapter's own name is the next short line
                    if (m.groupValues[3].none { it.isLetter() }) lines.drop(i + 1).firstOrNull { it.isNotBlank() }?.trim()
                        ?.takeIf { it.length <= 60 && !it.endsWith('.') && !it.endsWith('،') }?.let { title = line.trimEnd(':', '.', ' ') + ": " + it }
                    here.add(Triple(Chapter(title, p, start), m.groupValues[1].lowercase(), m.groupValues[2].lowercase()))
                } else if (NAMED.matches(line)) here.add(Triple(Chapter(line.trimEnd(':', '.'), p, start), line, line))
            }
            if (here.size >= 3) continue
            for ((c, kind, no) in here) if (lastOf.put(kind, no) != no) out.add(c)
        }
        return out
    }

    /** Each chapter's own line in the page's [texts], so that opening it lands on its title and not on the page's top. */
    fun settle(list: List<Chapter>, texts: List<String>): List<Chapter> = if (texts.isEmpty()) list else list.map { ch ->
        val name = Contents.norm(ch.title); var at = 0
        for (raw in texts.getOrElse(ch.page) { "" }.split('\n')) {
            val line = Contents.norm(raw)
            if (line.length >= 2 && raw.length <= 90 && (line == name || (name.length >= 6 && line.startsWith(name)) || (line.length >= 6 && name.startsWith(line)))) return@map ch.copy(offset = at + raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0))
            at += raw.length + 1
        }
        ch.copy(offset = 0)
    }.let { about(it, texts) }.distinctBy { it.page to it.title }.sortedWith(compareBy({ it.page }, { it.offset }))

    /** The chapter the reader is in, or -1 before the first. */
    fun current(list: List<Chapter>, page: Int, offset: Int) = list.indexOfLast { it.page < page || (it.page == page && it.offset <= offset) }

    /** How much of chapter [i] is behind the reader, 0..100. */
    fun percent(list: List<Chapter>, i: Int, page: Int, offset: Int, pageCount: Int): Int {
        val cur = current(list, page, offset)
        if (i < cur) return 100
        if (i > cur) return 0
        val s = list[i].page; val e = list.getOrNull(i + 1)?.page ?: pageCount
        return ((page + 1 - s) * 100 / maxOf(1, e - s)).coerceIn(0, 100)
    }
}
