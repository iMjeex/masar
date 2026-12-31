package com.imjeex.masar.epub

import java.io.Closeable
import java.io.File
import java.util.zip.ZipFile

/** How a run of letters is written. [size]: against the book's own letters. */
data class Style(val bold: Boolean = false, val italic: Boolean = false, val size: Float = 1f, /** 1 above the line, -1 below it. */ val lift: Int = 0)
/** A style from one letter of a block to another. */
class Span(val start: Int, val end: Int, val style: Style)
enum class Align { FULL, START, END, CENTER }

/** One paragraph, title or picture of a book. In [text], '\n' is a line he ended himself. [part]: the file of the book it stands in. */
class Block(val part: Int, val text: String, val spans: List<Span> = emptyList(), val align: Align = Align.FULL, /** 1..6 for a title */ val title: Int = 0, val inset: Float = 0f, val indent: Boolean = false, val image: String? = null, val rule: Boolean = false)
/** An entry of the book's own list of chapters: the block it leads to. */
class Entry(val title: String, val block: Int)

/** Said to him in words when a book cannot be opened. */
class EpubError(message: String) : Exception(message)

/**
 * An EPUB book: web pages in a zip, in an order the book itself gives. Read here without the web's machinery: what a reader needs is the words, what is a title, what is
 * bold, and the pictures. Pages made by hand or by a machine are often not clean, so nothing here asks for clean ones.
 */
class Epub(val file: File) : Closeable {
    private val zip = ZipFile(file)
    private val names = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList(); private val lower = names.associateBy { it.lowercase() }
    private class Item(val href: String, val type: String, val props: String)

    val title: String; val author: String; val language: String?
    private val cover: String?; private val toc: String?; private val parts: List<String>; private val base: String

    init { try {
        val box = read("META-INF/container.xml")?.let { Markup.tags(it).firstOrNull { t -> t.name == "rootfile" }?.at("full-path") } ?: names.firstOrNull { it.endsWith(".opf", true) } ?: throw EpubError("الملف مو (EPUB) سليم")
        val opf = read(box) ?: throw EpubError("الملف مو (EPUB) سليم"); base = box.substringBeforeLast('/', "")
        // fonts that are only mixed up are no lock
        if (read("META-INF/encryption.xml")?.let { x -> Markup.tags(x).any { it.name == "encryptionmethod" && it.at("algorithm").let { a -> a != null && "2008/embedding" !in a && "enc#RC" !in a } } } == true || find("META-INF/rights.xml") != null) throw EpubError("الكتاب مقفول من الناشر، وما ينفتح إلا في تطبيقه")
        val all = Markup.tags(opf); val items = LinkedHashMap<String, Item>()
        for (t in all) if (t.name == "item") items[t.at("id") ?: continue] = Item(join(base, t.at("href") ?: continue), t.at("media-type").orEmpty(), t.at("properties").orEmpty())
        parts = all.filter { it.name == "itemref" }.mapNotNull { r -> items[r.at("idref")]?.href?.let(::find) }.filter { !it.endsWith(".svg", true) }.distinct().ifEmpty { throw EpubError("الكتاب فاضي") }
        fun word(tag: String) = Markup.inside(opf, "dc:$tag").ifEmpty { Markup.inside(opf, tag) }.map { Markup.plain(it) }.firstOrNull { it.isNotEmpty() }.orEmpty()
        fun real(s: String) = s.takeIf { it.lowercase().trim('[', ']', ' ') !in NOTHING }.orEmpty()
        title = real(word("title")); author = real(Markup.inside(opf, "dc:creator").map { real(Markup.plain(it)) }.filter { it.isNotEmpty() }.distinct().take(3).joinToString("، ")); language = word("language").take(2).lowercase().takeIf { it.length == 2 }
        val meta = all.firstOrNull { it.name == "meta" && it.at("name") == "cover" }?.at("content")
        cover = (items.values.firstOrNull { "cover-image" in it.props } ?: items[meta] ?: items.entries.firstOrNull { (k, v) -> v.type.startsWith("image/") && "cover" in (k + v.href).lowercase() }?.value)?.takeIf { it.type.startsWith("image/") || it.href.matches(PICTURE) }?.href?.let(::find)
        toc = (items.values.firstOrNull { "nav" in it.props.split(' ') } ?: items[all.firstOrNull { it.name == "spine" }?.at("toc")] ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" })?.href?.let(::find)
    } catch (e: Throwable) { zip.close(); throw e } }

    private fun find(path: String): String? = if (zip.getEntry(path) != null) path else lower[path.lowercase()]
    fun bytes(path: String): ByteArray? = find(path)?.let { zip.getEntry(it) }?.takeIf { it.size <= MOST }?.let { e -> zip.getInputStream(e).use { s -> val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(1 shl 14); while (true) { val n = s.read(buf); if (n < 0 || out.size() > MOST) break; out.write(buf, 0, n) }; out.toByteArray() } }
    private fun read(path: String): String? = bytes(path)?.let(::decode)
    fun cover(): ByteArray? = (cover ?: blocks.firstOrNull()?.image)?.let(::bytes)

    /** Everything in the book, from first to last. */
    val blocks: List<Block> by lazy { val css = HashMap<String, Css>(); parts.flatMapIndexed { i, p -> val at = p.substringBeforeLast('/', ""); val text = read(p) ?: return@flatMapIndexed emptyList()
        Body(i, at, { href -> val f = find(join(at, href)); if (f == null) Css.NONE else css.getOrPut(f) { Css(read(f).orEmpty()) } }, { src -> find(join(at, src)) }).read(text).also { b -> marks[i] = b.second }.first } }
    /** Where the named places of each part are: how many blocks of that part come before them. */
    private val marks = HashMap<Int, Map<String, Int>>()

    /** The book's own list of chapters; when a machine broke it up, or there is none, its titles. */
    val chapters: List<Entry> by lazy {
        val l = blocks; val first = IntArray(parts.size + 1); for (b in l) first[b.part + 1]++; for (i in 1..parts.size) first[i] += first[i - 1]
        val text = toc?.let(::read).orEmpty(); val at = toc?.substringBeforeLast('/', "").orEmpty()
        val raw = if (toc?.endsWith(".ncx", true) == true || "<navMap" in text) Markup.inside(text, "navPoint", true).mapNotNull { p -> val t = Markup.inside(p, "text").firstOrNull()?.let(Markup::plain); val s = Markup.tags(p).firstOrNull { it.name == "content" }?.at("src"); if (t == null || s == null) null else t to s }
            else { val nav = Markup.inside(text, "nav"); val own = nav.firstOrNull { "<li" in it }.orEmpty(); Markup.links(own) }
        val placed = raw.mapNotNull { (t, src) -> val part = parts.indexOf(find(join(at, src.substringBefore('#')))); if (part < 0) null else (first[part] + (marks[part]?.get(Markup.unescape(src.substringAfter('#', ""))) ?: 0)).takeIf { it < l.size }?.let { t to it } }
        // a list that has a title cut into its words, each a chapter of its own at the same place: the title itself is what it was
        val list = placed.groupBy { it.second }.map { (b, e) -> val names = e.map { it.first }.filter { it.isNotEmpty() }.distinct()
            val near = l.subList(b, minOf(l.size, b + 3)).filter { it.text.length in 1..160 }; val said = near.firstOrNull { x -> names.all { it in x.text } } ?: near.firstOrNull { it.title > 0 }
            Entry((if (names.size == 1) names[0] else said?.text?.replace('\n', ' ') ?: names.joinToString(" ").take(90)).trim().removeSuffix("."), b) }.filter { it.title.isNotBlank() }.sortedBy { it.block }
        if (list.size >= 2) return@lazy list
        val level = (1..6).firstOrNull { n -> l.count { it.title == n } >= 2 }; if (level == null) list else l.mapIndexedNotNull { i, b -> if (b.title in 1..level) Entry(b.text.replace('\n', ' '), i) else null }
    }
    override fun close() = zip.close()

    companion object {
        private const val MOST = 40L shl 20
        private val NOTHING = setOf("", "unknown", "untitled", "no title", "غير معروف", "مجهول", "بدون عنوان", "null")
        private val PICTURE = Regex("(?i).*\\.(?:jpe?g|png|gif|webp|bmp)")
        /** A zip: an EPUB, and never a PDF. */
        fun isOne(f: File): Boolean = runCatching { f.inputStream().use { s -> s.read() == 'P'.code && s.read() == 'K'.code } }.getOrDefault(false)
        fun decode(b: ByteArray): String {
            if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
            if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
            val named = Regex("(?:encoding|charset)=[\"']?([\\w-]+)").find(String(b, 0, minOf(b.size, 600), Charsets.ISO_8859_1))?.groupValues?.get(1)
            return String(b, runCatching { charset(named ?: "UTF-8") }.getOrDefault(Charsets.UTF_8)).removePrefix("\uFEFF")
        }
        /** [href] as it is meant from inside the folder [dir]. */
        fun join(dir: String, href: String): String { val clean = Markup.unescape(href.substringBefore('#').substringBefore('?')); val out = ArrayList<String>(); if (!clean.startsWith("/")) dir.split('/').filterTo(out) { it.isNotEmpty() }
            for (p in clean.split('/')) when (p) { "", "." -> Unit; ".." -> out.removeLastOrNull(); else -> out.add(p) }; return out.joinToString("/") }
    }
}

/** Tags and their words, read as they come. */
internal object Markup {
    class Tag(val name: String, val close: Boolean, val alone: Boolean, private val raw: String) {
        private val list by lazy { AT.findAll(raw).associate { m -> m.groupValues[1].lowercase() to plainAt(m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }) } }
        fun at(name: String): String? = list[name] ?: list.entries.firstOrNull { it.key.substringAfter(':') == name }?.value
    }
    private val AT = Regex("([\\w:.-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")

    /** Walks through [s]: every piece of text and every tag. */
    inline fun walk(s: String, text: (String) -> Unit, tag: (Tag) -> Unit) { var i = 0
        while (i < s.length) { val a = s.indexOf('<', i); if (a < 0) { text(s.substring(i)); break }; if (a > i) text(s.substring(i, a))
            if (s.startsWith("<!--", a)) { i = s.indexOf("-->", a + 4).let { if (it < 0) s.length else it + 3 }; continue }
            if (s.startsWith("<![CDATA[", a)) { val e = s.indexOf("]]>", a).let { if (it < 0) s.length else it }; text(s.substring(minOf(a + 9, e), e).replace("&", "&amp;")); i = minOf(s.length, e + 3); continue }
            val c = s.getOrNull(a + 1); if (c == null || !(c.isLetter() || c == '/' || c == '!' || c == '?')) { text("<"); i = a + 1; continue }
            val e = end(s, a); tagOf(s.substring(a + 1, e))?.let { tag(it) }; i = e + 1 } }
    /** Where a tag ends: a sign inside its quotes ends nothing. */
    fun end(s: String, from: Int): Int { var q = ' '; for (i in from until s.length) { val c = s[i]; if (q != ' ') { if (c == q) q = ' ' } else if (c == '>') return i else if ((c == '"' || c == '\'') && s[i - 1].let { it == '=' || it.isWhitespace() }) q = c }; return s.indexOf('>', from).let { if (it < 0) s.length else it } }
    fun tagOf(x: String): Tag? { if (x.startsWith("!") || x.startsWith("?")) return null; val close = x.startsWith("/"); val name = x.drop(if (close) 1 else 0).takeWhile { !it.isWhitespace() && it != '/' && it != '>' }.lowercase(); return if (name.isEmpty()) null else Tag(name, close, x.endsWith("/"), x) }
    fun tags(s: String): List<Tag> = ArrayList<Tag>().also { l -> walk(s, {}) { if (!it.close) l.add(it) } }
    /** What stands inside each <[name]>. [nested]: one inside another counts too, and the outer one ends where the inner begins. */
    fun inside(s: String, name: String, nested: Boolean = false): List<String> { val open = Regex("<$name(?=[\\s>])[^>]*>", RegexOption.IGNORE_CASE); val close = Regex("</$name\\s*>", RegexOption.IGNORE_CASE); val l = open.findAll(s).toList()
        return l.mapIndexed { i, m -> val e = close.find(s, m.range.last)?.range?.first ?: s.length; s.substring(m.range.last + 1, maxOf(m.range.last + 1, if (nested) minOf(e, l.getOrNull(i + 1)?.range?.first ?: e) else e)) } }
    fun links(s: String): List<Pair<String, String>> = Regex("<a\\b([^>]*)>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(s).mapNotNull { m -> tagOf("a " + m.groupValues[1])?.at("href")?.let { plain(m.groupValues[2]) to it } }.toList()
    fun plain(s: String): String { val b = StringBuilder(); walk(s, { b.append(it) }) { b.append(' ') }; return entities(b.toString()).replace(Regex("\\s+"), " ").trim() }
    fun plainAt(s: String) = entities(s).trim()
    fun unescape(s: String): String = if ('%' !in s) s else runCatching { java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|\\w+);")
    fun entities(s: String): String = if ('&' !in s) s else ENTITY.replace(s) { m -> val k = m.groupValues[1]
        val v = if (k[0] == '#') (if (k.getOrNull(1)?.lowercaseChar() == 'x') k.drop(2).toIntOrNull(16) else k.drop(1).toIntOrNull())?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } else NAMED[k]; Regex.escapeReplacement(v ?: m.value) }
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "laquo" to "«", "raquo" to "»", "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "ndash" to "–", "mdash" to "—", "hellip" to "…", "bull" to "•", "middot" to "·",
        "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°", "times" to "×", "shy" to "", "zwnj" to "\u200C", "zwj" to "\u200D", "rlm" to "", "lrm" to "", "ensp" to " ", "emsp" to " ", "thinsp" to " ", "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "agrave" to "à", "aacute" to "á", "acirc" to "â", "ccedil" to "ç", "ouml" to "ö", "uuml" to "ü", "auml" to "ä", "oacute" to "ó", "iacute" to "í", "uacute" to "ú", "ntilde" to "ñ", "ocirc" to "ô", "euro" to "€", "pound" to "£", "sect" to "§", "para" to "¶", "szlig" to "ß")
}

/** The few rules of a book's style sheet that say something about its words. */
internal class Css(source: String) {
    private val rules = HashMap<String, HashMap<String, String>>()
    init { for (m in RULE.findAll(source.replace(COMMENT, ""))) { val body = props(m.groupValues[2]); if (body.isNotEmpty()) for (s in m.groupValues[1].split(',')) { val k = s.trim().lowercase(); if (PLAIN.matches(k)) rules.getOrPut(k) { HashMap() }.putAll(body) } } }
    /** From the widest rule to the closest: the tag's, its class's, both together. */
    fun of(tag: String, classes: List<String>, out: HashMap<String, String>) { rules[tag]?.let(out::putAll); for (k in classes) rules[".$k"]?.let(out::putAll); for (k in classes) rules["$tag.$k"]?.let(out::putAll) }
    companion object { val NONE by lazy { Css("") }; private val COMMENT = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL); private val RULE = Regex("([^{}]+)\\{([^{}]*)\\}"); private val PLAIN = Regex("[\\w-]*(?:\\.[\\w-]+)?")
        private val USED = setOf("text-align", "font-weight", "font-style", "font-size", "display", "vertical-align", "visibility", "text-indent")
        fun props(s: String): Map<String, String> = s.split(';').mapNotNull { p -> val k = p.substringBefore(':', "").trim().lowercase(); if (k in USED) k to p.substringAfter(':').substringBefore('!').trim().lowercase() else null }.toMap() }
}

/** Turns one file of the book into its blocks. */
private class Body(val part: Int, val dir: String, val sheet: (String) -> Css, val image: (String) -> String?) {
    private class Open(val tag: String, val style: Style, val align: Align?, val title: Int, val inset: Float, val hidden: Boolean, val block: Boolean, val indent: Boolean?, val pre: Boolean)
    private val out = ArrayList<Block>(); private val marks = HashMap<String, Int>(); private val sb = StringBuilder(); private val spans = ArrayList<Span>(); private val styles = ArrayList<Css>(); private val stack = ArrayList<Open>(); private val lists = ArrayList<Int>()
    private val top get() = stack.lastOrNull(); private var bullet: String? = null

    fun read(s: String): Pair<List<Block>, Map<String, Int>> { var skip: String? = null
        Markup.tags(s).filter { it.name == "link" && it.at("rel")?.contains("stylesheet") == true }.forEach { styles.add(sheet(it.at("href").orEmpty())) }
        for (m in Regex("<style\\b[^>]*>(.*?)</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(s)) styles.add(Css(m.groupValues[1]))
        Markup.walk(s, { x -> if (skip == null && top?.hidden != true) text(Markup.entities(x)) }) { t ->
            if (skip != null) { if (t.close && t.name == skip) skip = null; return@walk }
            if (!t.close && !t.alone && t.name in SKIP) { skip = t.name; return@walk }
            tag(t)
        }
        flush(); return out to marks
    }

    private fun tag(t: Markup.Tag) {
        val block = t.name in BLOCKS
        if (t.close) { if (t.name == "br") return; val i = stack.indexOfLast { it.tag == t.name }; if (block) flush(); if (i >= 0) { if (stack.drop(i).any { it.block }) flush(); while (stack.size > i) stack.removeAt(stack.lastIndex) }; if (t.name == "ol" || t.name == "ul") lists.removeLastOrNull(); return }
        (t.at("id") ?: t.at("name"))?.let { if (block) flush(); marks[it] = out.size }
        when (t.name) {
            "br" -> { if (top?.hidden != true) { trimEnd(); sb.append('\n') }; return }
            "hr" -> { flush(); out.add(Block(part, "", rule = true)); return }
            "img", "image" -> { picture(t); return }
            "td", "th" -> if (sb.isNotEmpty() && !sb.endsWith("  ")) sb.append("  ")
            "ol" -> lists.add(t.at("start")?.toIntOrNull() ?: 1); "ul" -> lists.add(-1)
        }
        if (block) flush()
        if (t.name == "li" && lists.isNotEmpty()) bullet = lists.last().let { n -> if (n < 0) "• " else { lists[lists.lastIndex] = n + 1; "$n. " } }
        if (t.alone && t.name !in BLOCKS) return
        val up = top; val css = HashMap<String, String>(); val classes = t.at("class").orEmpty().lowercase().split(' ').filter { it.isNotEmpty() }; styles.forEach { it.of(t.name, classes, css) }; t.at("style")?.let { css.putAll(Css.props(it)) }
        val was = up?.style ?: Style(); val level = if (t.name.length == 2 && t.name[0] == 'h' && t.name[1] in '1'..'6') t.name[1] - '0' else 0
        val scale = css["font-size"]?.let(::size); val now = was.copy(
            bold = css["font-weight"]?.let { it.startsWith("bold") || (it.toIntOrNull() ?: 0) >= 600 } ?: (was.bold || t.name in BOLD || level > 0), italic = css["font-style"]?.let { it == "italic" || it == "oblique" } ?: (was.italic || t.name in SLANT),
            size = if (level > 0) 1f else if (t.name in SMALL) was.size * .7f else if (scale != null && !(up == null || t.name == "body" || t.name == "html")) (was.size * scale).coerceIn(.7f, 1.8f) else was.size, lift = if (t.name == "sup" || css["vertical-align"] == "super") 1 else if (t.name == "sub" || css["vertical-align"] == "sub") -1 else was.lift)
        val align = css["text-align"]?.let { when (it) { "center", "-webkit-center" -> Align.CENTER; "justify" -> Align.FULL; "end" -> Align.END; "left", "right", "start" -> Align.START; else -> null } } ?: (if (t.name == "center" || t.at("align") == "center") Align.CENTER else up?.align)
        stack.add(Open(t.name, now, align, if (level > 0) level else up?.title ?: 0, (up?.inset ?: 0f) + if (t.name == "blockquote" || t.name == "dd") 1.4f else if (t.name == "ul" || t.name == "ol") 1f else 0f, up?.hidden == true || css["display"] == "none" || css["visibility"] == "hidden" || t.at("hidden") != null, block, css["text-indent"]?.let { !it.startsWith("0") && !it.startsWith("-") } ?: up?.indent, up?.pre == true || t.name == "pre"))
    }

    private fun size(v: String): Float? = when { v.endsWith("em") -> v.removeSuffix("em").removeSuffix("r").toFloatOrNull(); v.endsWith("%") -> v.dropLast(1).toFloatOrNull()?.div(100); v == "smaller" || v == "small" -> .85f; v == "larger" || v == "large" -> 1.2f; v == "x-large" -> 1.5f; v == "xx-large" -> 1.8f; v == "x-small" -> .75f; else -> null }
    private fun trimEnd() { while (sb.isNotEmpty() && sb.last() == ' ') sb.setLength(sb.length - 1) }

    private fun text(x: String) { val style = top?.style ?: Style(); val from = sb.length; bullet?.let { if (x.isNotBlank()) { sb.append(it); bullet = null } }; val pre = top?.pre == true
        for (ch in x) when { ch in HIDDEN -> Unit; ch == '\n' && pre -> { trimEnd(); sb.append('\n') }; ch.isWhitespace() || ch == '\u00A0' -> if (sb.isNotEmpty() && sb.last() != ' ' && sb.last() != '\n') sb.append(' '); else -> sb.append(ch) }
        if (sb.length > from && style != Style()) { val last = spans.lastOrNull(); if (last != null && last.end == from && last.style == style) spans[spans.lastIndex] = Span(last.start, sb.length, style) else spans.add(Span(from, sb.length, style)) }
    }

    /** What was gathered becomes a block. */
    private fun flush() { val e = sb.length; var b = 0; var n = e; while (b < n && sb[b].isWhitespace()) b++; while (n > b && sb[n - 1].isWhitespace()) n--
        if (n > b) { val o = top; val text = sb.substring(b, n); val title = o?.title ?: 0
            out.add(Block(part, text, spans.mapNotNull { s -> val x = (s.start - b).coerceIn(0, n - b); val y = (s.end - b).coerceIn(0, n - b); if (y > x) Span(x, y, s.style) else null }, o?.align ?: if (title > 0) Align.CENTER else Align.FULL, title, o?.inset ?: 0f, o?.indent == true)) }
        sb.setLength(0); spans.clear()
    }

    private fun picture(t: Markup.Tag) { if (top?.hidden == true) return; val src = t.at("src") ?: t.at("href") ?: return; val alt = t.at("alt").orEmpty()
        // a sign as small as a letter is no picture: its words stand for it
        val side = listOfNotNull(t.at("width")?.removeSuffix("px")?.toFloatOrNull(), t.at("height")?.removeSuffix("px")?.toFloatOrNull()).maxOrNull()
        val f = image(src); if (f == null || f.endsWith(".svg", true) || side != null && side <= 24f) { if (sb.isNotEmpty() && alt.isNotBlank()) text(alt); return }
        flush(); out.add(Block(part, "", image = f, align = Align.CENTER)) }

    companion object {
        private val SKIP = setOf("head", "script", "style", "title", "noscript", "audio", "video", "iframe", "object", "math")
        private val BLOCKS = setOf("html", "body", "p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "dl", "dt", "dd", "blockquote", "section", "article", "aside", "header", "footer", "nav", "main", "figure", "figcaption", "table", "thead", "tbody", "tr", "caption", "pre", "center", "address", "svg", "hgroup", "details", "summary")
        private val BOLD = setOf("b", "strong", "th"); private val SLANT = setOf("i", "em", "cite", "dfn", "var"); private val SMALL = setOf("sup", "sub")
        private const val HIDDEN = "\u00AD\u200B\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069\uFEFF"
    }
}
