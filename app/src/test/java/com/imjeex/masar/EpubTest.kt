package com.imjeex.masar

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.imjeex.masar.epub.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A made-up EPUB, as untidy as real ones are: styles in classes, a title cut into words in its list of chapters, names in capitals, an entity here and an open tag there. */
object MadeEpub {
    val long = "كان الطريق إلى الجبل يصعد بين المدرجات، والضباب يمشي معه خطوة خطوة، حتى إذا وصل إلى البيت القديم جلس عند الباب وقرأ ما بقي من الرسالة. "
    private fun page(title: String, body: String) = "<?xml version='1.0' encoding='utf-8'?><html xmlns='http://www.w3.org/1999/xhtml'><head><title>$title</title><link rel=\"stylesheet\" href=\"../Style/main.css\"/></head><body class=\"calibre\">$body</body></html>"
    private fun picture(w: Int, h: Int, photo: Boolean): ByteArray { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(0xFF35523F.toInt()); drawCircle(w / 2f, h / 2.6f, w / 4f, Paint(1).apply { color = 0xFFE7C873.toInt() }); if (!photo) drawRect(0f, h * .7f, w.toFloat(), h.toFloat(), Paint().apply { color = 0xFF8FB08E.toInt() }) }; return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 90, it) }.toByteArray() }
    fun file(dir: File, name: String, extra: Map<String, String> = emptyMap(), parts: Int = 3, bare: Boolean = false): File { val f = File(dir, name); ZipOutputStream(f.outputStream()).use { z ->
        fun put(n: String, b: ByteArray) { if (bare && "cover" in n.lowercase()) return; z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }; fun put(n: String, s: String) = put(n, s.toByteArray())
        put("mimetype", "application/epub+zip"); put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"OEBPS/content.opf\"/></rootfiles></container>")
        put("OEBPS/content.opf", """<package><metadata><dc:title>طريق الجبل</dc:title><dc:creator>سالم المثال</dc:creator><dc:language>ar</dc:language><meta name="cover" content="c"/></metadata><manifest><item id="c" href="Images/cover.png" media-type="image/png"/><item id="t" href="Text/title.xhtml" media-type="application/xhtml+xml"/>${(1..parts).joinToString("") { "<item id='p$it' href='Text/part%20$it.xhtml' media-type='application/xhtml+xml'/>" }}<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/></manifest><spine toc="ncx"><itemref idref="t"/>${(1..parts).joinToString("") { "<itemref idref='p$it'/>" }}</spine></package>""")
        put("OEBPS/toc.ncx", "<ncx><navMap>" + listOf("الباب" to "1", "الأول" to "1", "بداية الطريق" to "2", "نهاية&amp;الطريق" to "3#end").joinToString("") { (t, p) -> "<navPoint><navLabel><text>$t</text></navLabel><content src=\"Text/part%20$p\"/></navPoint>".replace("%20$p", "%20" + p.substringBefore('#') + ".xhtml" + if ('#' in p) "#end" else "") } + "</navMap></ncx>")
        put("OEBPS/Style/main.css", "/* made by a machine */ .mid{text-align:center} p.b, .strong { font-weight: bold } .gone{display:none} @media x { .y {} }")
        put("OEBPS/IMAGES/COVER.PNG", picture(600, 900, true)); put("OEBPS/Images/hill.png", picture(800, 420, false))
        put("OEBPS/Text/title.xhtml", page("غلاف", if (bare) "<h1>كتاب بلا غلاف</h1>" else "<svg xmlns='http://www.w3.org/2000/svg'><image width='600' height='900' xlink:href='../Images/cover.png'/></svg>"))
        put("OEBPS/Text/part 1.xhtml", page("1", "<h1>الباب الأول</h1><p class=mid><i>كلمة قصيرة في الوسط</i></p><p class='gone'>ما يظهر</p><p>أول سطر&nbsp;فيه <b>كلمة سميكة</b> ورقم 1998 واسم مدينة Riyadh بين الكلام (وقوس).<sup>1</sup> <br/>وسطر جديد بعده. &laquo;قال: نعم&raquo; &#1608;انتهى</p>" + "<p>${long.repeat(3)}</p>".repeat(9) + "<ul><li>أول بند<li>ثاني بند</li></ul><!-- <p>تعليق</p> -->"))
        put("OEBPS/Text/part 2.xhtml", page("2", "<div><h2>بداية الطريق</h2><p>${long.repeat(2)}</p><img src='../Images/hill.png' alt='جبل'/><p>${long.repeat(4)}</p><hr/><blockquote><p>${long}</p></blockquote></div>"))
        if (parts > 2) put("OEBPS/Text/part 3.xhtml", page("3", "<p>${long.repeat(5)}</p><h2 id='end'>نهاية الطريق</h2><p>${long}</p><p>https://example.com/${"a".repeat(120)}</p>"))
        extra.forEach { (n, s) -> put(n, s) } }; return f }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class EpubTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>(); private fun made(name: String = "a.epub", extra: Map<String, String> = emptyMap()) = MadeEpub.file(File(ctx.cacheDir, "e${System.nanoTime()}").also { it.mkdirs() }, name, extra)

    @Test fun whatIsInIt() = Epub(made()).use { e ->
        assertEquals("طريق الجبل", e.title); assertEquals("سالم المثال", e.author); assertEquals("ar", e.language); assertNotNull("whatever case its name is written in", e.cover()); assertTrue(e.blocks[0].image!!.endsWith("COVER.PNG"))
        val t = e.blocks.map { it.text }; assertTrue("أول سطر فيه كلمة سميكة ورقم 1998 واسم مدينة Riyadh بين الكلام (وقوس).1\nوسطر جديد بعده. «قال: نعم» وانتهى" in t); assertFalse(t.any { "ما يظهر" in it || "تعليق" in it || "<" in it }); assertTrue("• أول بند" in t && "• ثاني بند" in t)
        val p = e.blocks.first { "كلمة سميكة" in it.text }; assertEquals("كلمة سميكة", p.spans.first { it.style.bold }.let { p.text.substring(it.start, it.end) }); assertEquals(1, p.spans.first { it.style.lift != 0 }.style.lift); assertEquals(Align.CENTER, e.blocks.first { "في الوسط" in it.text }.align); assertEquals(1, e.blocks.first { it.text == "الباب الأول" }.title)
        assertEquals("a title that a machine cut into words is one again", listOf("الباب الأول", "بداية الطريق", "نهاية&الطريق"), e.chapters.map { it.title }); assertEquals("نهاية الطريق", e.blocks[e.chapters.last().block].text)
    }
    @Test fun whatIsNoBook() { val locked = made(extra = mapOf("META-INF/encryption.xml" to "<encryption><EncryptedData><EncryptionMethod Algorithm='http://www.w3.org/2001/04/xmlenc#aes128-cbc'/></EncryptedData></encryption>")); assertTrue(runCatching { Epub(locked) }.exceptionOrNull() is EpubError)
        Epub(made(extra = mapOf("META-INF/encryption.xml" to "<encryption><EncryptedData><EncryptionMethod Algorithm='http://www.idpf.org/2008/embedding'/></EncryptedData></encryption>"))).close()
        val other = File(ctx.cacheDir, "x.zip"); ZipOutputStream(other.outputStream()).use { it.putNextEntry(ZipEntry("a.txt")); it.write(1); it.closeEntry() }; assertTrue(runCatching { Epub(other) }.exceptionOrNull() is EpubError) }

    /** Cut into pages, not a word is lost or said twice; every word has its place on the page; and the same file gives the same pages again. */
    @Test fun itsPages() = runBlocking { val f = made(); val first = EpubPages.open(ctx, f).use { e ->
        val all = e.book.blocks.filter { it.text.isNotEmpty() }.joinToString(" ") { it.text }.split(Regex("\\s+")); assertEquals(all, e.texts.flatMap { it.split(Regex("\\s+")) }.filter { it.isNotEmpty() }); assertTrue(e.count >= 5); assertEquals("", e.texts[0])
        e.texts.forEachIndexed { i, t -> if (t.isNotEmpty()) { val seen = e.page(i, t)!!; assertTrue("page $i", seen.words.all { w -> w.spot.left >= 0f && w.spot.right <= 1.001f && w.spot.top >= 0f && w.spot.bottom <= 1f && w.spot.left < w.spot.right }); val lines = seen.words.groupBy { it.line }.values.toList(); lines.forEach { l -> l.zipWithNext { a, b -> assertTrue("from right to left: ${a.text} ${b.text}", a.spot.left >= b.spot.right - .001f || !a.rtl || !b.rtl) } }; lines.zipWithNext { a, b -> assertTrue(a[0].base < b[0].base) }
            val at = t.indexOf("الضباب"); if (at >= 0) assertEquals("الضباب".length, seen.map.spots(at, at + 6).size.let { if (it == 1) 6 else 0 }) } }
        val ch = e.chapters(); assertEquals(3, ch.size); ch.drop(2).forEach { assertTrue(e.texts[it.page].drop(it.offset).startsWith("نهاية الطريق")) }; assertTrue("ink on the page", e.render(1, 540).bitmap.let { b -> (0 until b.height step 3).any { y -> (0 until b.width step 3).any { x -> Color.red(b.getPixel(x, y)) < 90 } } }); e.texts }
        assertTrue(EpubPages.beside(f).exists()); EpubPages.open(ctx, f).use { assertEquals(first, it.texts) }; EpubPages.beside(f).writeText("{"); EpubPages.open(ctx, f).use { assertEquals("made again when what was written is spoiled", first, it.texts) } }
}
