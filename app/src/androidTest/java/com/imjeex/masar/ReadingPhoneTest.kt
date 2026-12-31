package com.imjeex.masar

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.imjeex.masar.audio.Ambient
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** What only a real Android shows of the books: files, fingers and the voice. Folding a page brings this emulator itself down, so here the pages slide. */
@RunWith(AndroidJUnit4::class)
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class ReadingPhoneTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation(); private val ui = UiDevice.getInstance(ins); private val ctx = ins.targetContext; private val app get() = ctx.app; private val lib get() = app.library
    private fun shot(name: String) { val d = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }; ins.uiAutomation.takeScreenshot()?.let { b -> File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } } }
    private fun asset(name: String) = File(ctx.cacheDir, name).also { f -> ins.context.assets.open(name).use { i -> f.outputStream().use { i.copyTo(it) } } }
    /** Real time and the test's own clock together: gestures that settle and delays go by the second. */
    private fun rest(ms: Long) { runCatching { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }; Thread.sleep(ms) }
    private fun until(what: String, seconds: Int = 20, ok: () -> Boolean) { val end = System.currentTimeMillis() + seconds * 1000; while (!ok()) { if (System.currentTimeMillis() > end) { shot("books_failed_${what.filter { it.isLetter() || it == '_' }}"); throw AssertionError("waited $seconds s for: $what") }; rest(150) } }
    private fun see(tag: String, seconds: Int = 20) = until("«$tag» on the screen", seconds) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun book(id: Long) = runBlocking { lib.dao.book(id)!! }
    private fun add(f: File) = runBlocking { (app.importer.add(Uri.fromFile(f)) as? Added.New)?.book ?: error("import of ${f.name}") }.also { app.takeTexts() }
    private fun page(id: Long, then: (ActivityScenario<MainActivity>) -> Unit) = ActivityScenario.launch(MainActivity::class.java).use { sc ->
        tap("tab_BOOKS"); see("books"); val t = book(id).title; until("the book on its shelf") { runCatching { rule.onNodeWithTag("books").performScrollToNode(hasTestTag("book_$t")) }.isSuccess }; tap("book_$t"); see("book_page"); then(sc)
    }
    @Before fun before() {
        com.imjeex.masar.ui.Live.moving = false      // the village never rests, and this kind of test waits until everything does
        ui.executeShellCommand("settings put secure immersive_mode_confirmations confirmed")      // Android's own hint, shown once in its life
        ins.uiAutomation.grantRuntimePermission(ctx.packageName, "android.permission.POST_NOTIFICATIONS"); ui.findObject(By.text("Wait"))?.click()
        runBlocking { app.prefs { Prefs(true, "مجيد", kinds = 2, medals = setOf("book:1")) }; app.dao.wipeBooks(); lib.prefs { ReadPrefs(fold = false) } }
    }

    /** A book with real text: its name, cover, pages and words come from the file, letter for letter like the checked reference. */
    @Test fun a_aBookFromAFile() {
        val b = add(asset("sample_ar.pdf")); assertEquals("sample ar", b.title); assertEquals(11, b.pages); assertEquals("ar", b.language); assertTrue(lib.cover(b.id).exists()); assertTrue("the same file twice", runBlocking { app.importer.add(Uri.fromFile(asset("sample_ar.pdf"))) } is Added.Already)
        until("its words", 90) { book(b.id).text == Book.TEXT }; for (i in 0 until 11) assertEquals("page $i", ins.context.assets.open("golden/$i.txt").bufferedReader().readText(), runBlocking { lib.dao.pageText(b.id, i) })
        page(b.id) {
            rest(1500); shot("20_book"); rule.onNodeWithTag("book3d").performTouchInput { swipe(center, center + Offset(width * .3f, height * .12f), 300) }; rest(500); shot("21_turned"); rest(4000)
            tap("chapters"); see("chapters_sheet"); rest(1200); shot("22_chapters"); ui.pressBack(); rest(600); tap("read"); see("pdf_pager"); see("page_label"); rest(900); shot("23_reader"); assertEquals(Book.READING, book(b.id).state)
            repeat(3) { rule.onNodeWithTag("pdf_pager").performTouchInput { swipe(Offset(width * .15f, height * .6f), Offset(width * .9f, height * .6f), 250) }; rest(700) }; until("its place") { book(b.id).page > 1 }
            // the marker: a finger over a line, and the line is highlighted
            tap("reader_more"); tap("jump_row"); see("jump_field"); rule.onNodeWithTag("jump_field").performTextInput("7"); rest(1200); tap("jump_go"); rest(1500); until("page 7") { book(b.id).page == 7 }
            tap("marker_btn"); see("marker_done"); val w = ui.displayWidth; val y = ui.displayHeight * 2 / 5; for (down in 0..3) if (runBlocking { lib.dao.highlightList() }.isEmpty()) { ui.swipe(w * 9 / 10, y + down * 60, w / 4, y + down * 60, 40); rest(700) }; until("a highlight") { runBlocking { lib.dao.highlightList() }.isNotEmpty() }; tap("marker_done"); rest(700); shot("24_marked")
            // a long press takes a word, and the finger goes on to take more
            rule.onNodeWithTag("pdf_page_6").performTouchInput { longClick(Offset(width * .5f, height * .5f)) }; rest(1200); see("held_bar"); shot("25_held"); tap("held_close"); rest(500)
            tap("pin_btn"); see("nail_cancel"); ui.click(w / 2, y + 260); until("the nail, on a word") { book(b.id).nail?.inText == true }
            // the same page larger, its own words laid anew, and marked there too
            runBlocking { lib.prefs { it.copy(size = 1.5f) } }; see("laid_page_6"); rest(1500); shot("26_larger"); val had = runBlocking { lib.dao.highlightList() }.size; tap("marker_btn"); see("marker_done"); for (down in 0..3) if (runBlocking { lib.dao.highlightList() }.size == had) { ui.swipe(w * 8 / 10, y + 300 + down * 70, w / 4, y + 300 + down * 70, 40); rest(700) }; shot("26b_marked_larger"); tap("marker_done"); until("marked on the larger page") { runBlocking { lib.dao.highlightList() }.size > had }
            rule.onNodeWithTag("laid_page_6").performTouchInput { swipe(Offset(width * .5f, height * .7f), Offset(width * .5f, height * .3f), 300) }; rest(900); shot("26c_lower"); runBlocking { lib.prefs { it.copy(size = 1f) } }; see("pdf_page_6"); rest(700)
            // the keyboard comes up over the book: what is written in the sheet stays
            tap("search_btn"); see("find_field"); rule.onNodeWithTag("find_field").performClick(); rest(1500); rule.onNodeWithTag("find_field").performTextInput("كتاب"); rest(2000); shot("27_search"); rule.onNodeWithTag("find_field").assertTextContains("كتاب"); ui.pressBack(); rest(800); if (rule.onAllNodesWithTag("search_sheet").fetchSemanticsNodes().isNotEmpty()) ui.pressBack(); rest(800)
        }
        // a word corrected in the whole book is still so when the text is taken out of the file again
        val word = runBlocking { lib.dao.pageText(b.id, 5)!! }.split(' ', '\n').first { w -> w.length > 4 && w.all { it.isLetter() } }; val n = runBlocking { lib.replaceWord(b.id, word, "كلمةجديدة") }; assertTrue(n > 0)
        val mine = runBlocking { lib.dao.pages(b.id) }; val marks = runBlocking { lib.dao.highlightList() }; runBlocking { lib.takeText(ctx, b.id) }; assertEquals(mine, runBlocking { lib.dao.pages(b.id) }); assertEquals(marks, runBlocking { lib.dao.highlightList() })
        // taken anew after an update, from a file that gives none any more: he keeps the words he has
        lib.anew(b.id).createNewFile(); val file = lib.file(b.id).readBytes(); lib.file(b.id).writeText("x"); runBlocking { lib.takeText(ctx, b.id) }; assertEquals(Book.TEXT, book(b.id).text); assertEquals(mine, runBlocking { lib.dao.pages(b.id) }); assertFalse(lib.anew(b.id).exists()); lib.file(b.id).writeBytes(file)
        assertTrue("the reading is written down", runBlocking { app.dao.readingList() }.any { it.book == b.id })
    }

    /** A book of pictures opens as its own pages: it is zoomed, turned and nailed. */
    @Test fun b_aBookOfPictures() {
        // a typeset book that was once taken for pictures gets its words with the update; a scanned one stays as it is
        val x = add(asset("sample_ar.pdf")); until("its words", 90) { book(x.id).text == Book.TEXT }; runBlocking { lib.dao.dropPages(x.id); lib.updateBook(x.id) { it.copy(text = Book.PICTURES) }; app.prefs { it.copy(ver = 6) }; app.back().join() }; until("found again", 90) { book(x.id).text == Book.TEXT && runBlocking { lib.dao.pagesOf(x.id) } > 0 }
        val b = add(asset("scan_ar.pdf")); until("looked at", 60) { book(b.id).text == Book.PICTURES }
        page(b.id) {
            see("pictures"); tap("book3d"); see("pdf_page_0"); rest(900); shot("30_pictures"); listOf("marker_btn", "tool_btn_listen", "search_btn").forEach { assertTrue(it, rule.onAllNodesWithTag(it).fetchSemanticsNodes().isEmpty()) }; tap("pin_btn"); see("nail_cancel"); rule.onNodeWithTag("pdf_pager").performTouchInput { click(Offset(width / 2f, height * .4f)) }; until("a nail") { book(b.id).nail != null }; assertTrue("at ${book(b.id).nail}", book(b.id).nail!!.fraction in .15f..(.5f))
            rule.onNodeWithTag("pdf_pager").performTouchInput { doubleClick(Offset(width / 2f, height * .4f)) }; rest(1200); shot("31_zoomed"); rule.onNodeWithTag("pdf_pager").performTouchInput { doubleClick(Offset(width / 2f, height * .4f)) }; rest(900)
            rule.onNodeWithTag("pdf_pager").performTouchInput { swipe(Offset(width * .15f, height * .6f), Offset(width * .9f, height * .6f), 250) }; until("page 2") { book(b.id).page == 2 }; see("finished"); shot("32_last"); tap("finished"); until("done") { book(b.id).state == Book.DONE }; ui.pressBack(); see("book_page"); rest(6000); /* the message goes */ rule.onNodeWithTag("delete_book").performScrollTo(); rest(600); tap("delete_book"); see("yes"); rest(800); shot("33_ask")
        }
    }

    /** Everything works on the book's own page: the voice, the marker, the colours and the margins, and the words are right though the file names its letters turned round. */
    @Test fun d_onThePageItself() {
        runBlocking { lib.prefs { ReadPrefs(fold = false) } }
        val b = add(asset("turned_ar.pdf")); until("its words", 90) { book(b.id).text == Book.TEXT }; val said = runBlocking { lib.dao.pageText(b.id, 0)!! }; val truth = ins.context.assets.open("turned_ar.txt").bufferedReader().readText().split("\n\n"); assertEquals(truth.take(3), said.split("\n\n").take(3)); said.filter { it !in '\u064B'..'\u0652' }.let { x -> assertTrue("a bracket closes what began on the line before: ${x.substringAfter("سهلة").take(16)}", "جدا!» ثم" in x) }
        page(b.id) {
            tap("read"); see("pdf_page_0"); rest(1500); shot("50_page"); tap("tool_btn_listen"); until("it speaks", 240) { Voice.state.value?.let { it.end > it.start } == true }; see("pdf_pager"); see("listen_bar"); rest(900); shot("51_listening"); tap("listen_stop"); rest(700)
            tap("marker_btn"); see("marker_done"); val w = ui.displayWidth; val y = ui.displayHeight * 2 / 5; for (down in 0..3) if (runBlocking { lib.dao.highlightList() }.none { it.bookId == b.id }) { ui.swipe(w * 9 / 10, y + down * 40, w / 4, y + down * 40, 40); rest(700) }
            until("a highlight") { runBlocking { lib.dao.highlightList() }.any { it.bookId == b.id } }; val h = runBlocking { lib.dao.highlightList() }.first { it.bookId == b.id }; assertEquals(said.substring(h.start, h.end), h.text); tap("marker_done"); rest(900); shot("52_marked")
            // drawn larger, one finger still marks and the page stays where it is
            val n = runBlocking { lib.dao.highlightList() }.count { it.bookId == b.id }; rule.onNodeWithTag("pdf_pager").performTouchInput { doubleClick(Offset(width / 2f, height * .4f)) }; rest(1500); tap("marker_btn"); see("marker_done")
            for (down in 0..5) if (runBlocking { lib.dao.highlightList() }.count { it.bookId == b.id } == n) { ui.swipe(w * 8 / 10, y + 120 + down * 60, w / 4, y + 120 + down * 60, 40); rest(700) }
            until("marked while large") { runBlocking { lib.dao.highlightList() }.count { it.bookId == b.id } > n }; tap("marker_done"); rest(700); shot("52b_marked_large"); rule.onNodeWithTag("pdf_pager").performTouchInput { doubleClick(Offset(width / 2f, height * .4f)) }; rest(1200)
            tap("font_btn"); see("display_sheet"); tap("display_tab_COLOURS"); tap("paper_ليلي"); rest(900); shot("53_night"); tap("paper_ورق"); rest(500); tap("display_tab_PAGE"); tap("crop_false"); rest(1500); shot("54_whole"); tap("crop_true"); rest(900)
            // another letter: the same page in it, and the panel stays
            tap("display_tab_FONT"); tap("font_Scheherazade"); see("laid_page_0"); see("display_sheet"); rest(1500); shot("55_letter"); tap("display_close"); rest(700); shot("56_text")
        }
    }

    /** Reading, the book has the whole screen: one touch takes the tools and the phone's bars away together, another brings them, and not a line moves. */
    @Test fun e_theWholeScreen() {
        runBlocking { lib.prefs { ReadPrefs(fold = false, size = 1.3f) } }; val b = add(asset("turned_ar.pdf")); until("its words", 90) { book(b.id).text == Book.TEXT }
        page(b.id) { sc ->
            fun bars(): Boolean { var on = false; sc.onActivity { a -> on = androidx.core.view.ViewCompat.getRootWindowInsets(a.window.decorView)!!.isVisible(androidx.core.view.WindowInsetsCompat.Type.navigationBars()) }; return on }
            tap("read"); see("laid_page_0"); rest(1500); assertTrue("with the tools", bars()); shot("60_with_tools")
            val w = ui.displayWidth; val h = ui.displayHeight; ui.swipe(w / 2, h * 55 / 100, w / 2, h * 35 / 100, 40); rest(1500); fun part(): Int { val s = ins.uiAutomation.takeScreenshot(); val c = Bitmap.createBitmap(s.copy(Bitmap.Config.ARGB_8888, false), 0, h * 35 / 100, w, h * 15 / 100); val px = IntArray(c.width * c.height); c.getPixels(px, 0, c.width, 0, 0, c.width, c.height); return px.contentHashCode() }
            val seen = part(); ui.click(w / 2, h * 45 / 100); until("the bars are away") { !bars() }; rest(1200); shot("61_whole"); assertEquals("nothing moved", seen, part()); ui.click(w / 2, h * 45 / 100); until("and back") { bars() }; rest(1200); assertEquals("nor back", seen, part())
            tap("font_btn"); see("display_sheet"); tap("display_tab_COLOURS"); tap("mode_NIGHT"); rest(1200); shot("62_night"); tap("mode_EYE"); rest(900); shot("63_eye"); tap("display_close"); rest(700); ui.click(w / 2, h * 45 / 100); until("away once more") { !bars() }; ui.pressBack(); see("book_page"); until("back outside the book") { bars() }
        }
        runBlocking { lib.prefs { ReadPrefs(fold = false) } }
    }

    /** An EPUB touched in another app: the phone offers this one for it; it is looked into, read aloud, kept, and put in its place by the finger. */
    @Test fun f_anEpubOfAnotherApp() {
        val pm = ctx.packageManager; listOf("application/epub+zip", "application/octet-stream", "application/pdf").forEach { type -> val i = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse("content://some.app/file/7"), type); assertTrue(type, pm.queryIntentActivities(i, 0).any { it.activityInfo.packageName == ctx.packageName }) }
        val line = "كان الطريق إلى الجبل يصعد بين المدرجات، والضباب يمشي معه خطوة خطوة، حتى وصل إلى البيت القديم. "; val f = java.io.File(ctx.cacheDir, "طريق.epub"); java.util.zip.ZipOutputStream(f.outputStream()).use { z -> fun put(n: String, s: String) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path='c.opf'/></rootfiles></container>"); put("c.opf", "<package><metadata><dc:title>طريق الجبل</dc:title><dc:language>ar</dc:language></metadata><manifest><item id='a' href='a.xhtml'/><item id='b' href='b.xhtml'/></manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>")
            put("a.xhtml", "<html><body><h1>الباب الأول</h1>" + "<p>${line.repeat(3)}</p>".repeat(6) + "</body></html>"); put("b.xhtml", "<html><body><h1>الباب الثاني</h1><p>${line.repeat(6)}</p></body></html>") }
        ActivityScenario.launch<MainActivity>(android.content.Intent(android.content.Intent.ACTION_VIEW, null, ctx, MainActivity::class.java).setDataAndType(android.net.Uri.fromFile(f), "application/octet-stream")).use {
            see("keep_guest"); rest(1500); shot("70_guest"); assertTrue(runBlocking { app.dao.bookList() }.none { it.title == "طريق الجبل" }); tap("tool_btn_listen"); until("it is read", 90) { Voice.state.value?.let { v -> v.end > v.start } == true }; rest(900); shot("71_read_aloud"); tap("keep_guest"); if (rule.onAllNodesWithTag("keep_sheet").fetchSemanticsNodes().isNotEmpty()) tap("keep_بدون رف")
            until("his") { runBlocking { app.dao.bookList() }.any { it.title == "طريق الجبل" && it.hasText } }; until("and the voice goes on", 60) { Voice.state.value?.let { v -> v.bookId > 0 && v.end > v.start } == true }; Voice.stop(); rest(800); ui.pressBack(); see("book_page"); rest(900); shot("72_kept")
        }
    }

    /** The voice that comes inside the app reads the book, its place follows, and the timer ends it with the sound behind it. */
    @Test fun c_theVoice() {
        val b = add(asset("sample_ar.pdf")); until("its words", 90) { book(b.id).text == Book.TEXT }; runBlocking { lib.dao.setPlace(b.id, 1, 4, 0, "") }
        page(b.id) {
            tap("read"); see("pdf_page_4"); rest(1200); Ambient.play(ctx, "rain"); tap("tool_btn_listen"); until("it speaks", 240) { Voice.state.value?.let { it.end > it.start } == true }; assertNull(Voice.problem.value); assertEquals("ammar", Voice.state.value!!.voice); see("pdf_pager"); rest(600); shot("40_voice")
            val first = Voice.state.value!!.start; until("the next sentence", 120) { Voice.state.value?.let { it.start > first || it.page > 4 } == true }; assertEquals("rain", Ambient.playing.value)
            // he looks at another page: the voice goes on to its next pages and leaves him there, until he asks for it
            rule.onNodeWithTag("pdf_pager").performTouchInput { swipe(Offset(width * .9f, height * .4f), Offset(width * .15f, height * .4f), 250) }; see("to_voice"); rest(800); shot("42_away"); val there = Voice.state.value!!.page; until("the voice goes over the page", 240) { val v = Voice.state.value!!; if (v.page == there && v.end > v.start) { Voice.step(true); rest(400) }; Voice.state.value!!.let { it.page > there + 1 && it.end > it.start } }; rest(1200); see("to_voice"); tap("to_voice"); until("back at the voice") { rule.onAllNodesWithTag("to_voice").fetchSemanticsNodes().isEmpty() }; shot("43_back_at_it")
            val before = runBlocking { app.dao.readingList() }.filter { it.book == b.id }.sumOf { it.seconds }; ui.pressHome(); until("counted while away", 120) { runBlocking { app.dao.readingList() }.filter { it.book == b.id }.sumOf { it.seconds } > before + 8 }; assertEquals("reads on", true, Voice.state.value?.playing)
            ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); rest(1500); see("listen_sleep")
            tap("listen_sleep"); see("sleep_sheet"); shot("41_sleep"); ui.pressBack(); rest(500); Voice.sleepAfter(0); until("the time is over") { Voice.state.value?.playing == false }; assertNull("the rain too", Ambient.playing.value); Voice.stop()
        }
    }
}
