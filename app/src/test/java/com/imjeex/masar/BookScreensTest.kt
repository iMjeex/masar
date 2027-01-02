package com.imjeex.masar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.imjeex.masar.audio.Speaking
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.scene.Art
import com.imjeex.masar.ui.Live
import com.imjeex.masar.ui.oneLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone

/** His books, used as he would use them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class BookScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scene: ActivityScenario<MainActivity>
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var now = 0L
    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app); val paper = PaperBook(pages); com.imjeex.masar.pdf.Opening.pages = { c, f -> if (com.imjeex.masar.epub.Epub.isOne(f)) com.imjeex.masar.epub.EpubPages.open(c, f) else paper }; com.imjeex.masar.pdf.Opening.words = { c, f -> if (com.imjeex.masar.epub.Epub.isOne(f)) com.imjeex.masar.epub.EpubPages.open(c, f) else paper } }
    @After fun after() { Voice.stop(); if (::scene.isInitialized) scene.close(); app.end() }
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png"); rule.oneLine(name) }
    private fun see(tag: String) { try { rule.waitUntil(12_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { shot("fail_$tag"); throw AssertionError("not seen: $tag", e) } }
    private fun gone(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun tapDown(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    /** What one does who cannot drag. */
    private fun act(tag: String, what: String) { see(tag); val n = rule.onNodeWithTag(tag, true).fetchSemanticsNode(); val a = generateSequence(n) { it.parent }.firstNotNullOf { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.CustomActions)?.firstOrNull { x -> x.label == what } }; rule.runOnUiThread { a.action() }; rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performTextReplacement(s); rule.waitForIdle() }
    private fun down(tag: String) { rule.onNodeWithTag("books").performScrollToNode(hasTestTag(tag)); rule.waitForIdle() }
    private fun back() { scene.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    /** The phone's back button closes a sheet by itself. */
    private fun close(tag: String) { scene.onActivity { (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; gone(tag) }
    private fun until(what: String, f: (All) -> Boolean) { try { rule.waitUntil(10_000) { f(app.all.value) } } catch (e: Throwable) { shot("fail_until"); throw AssertionError("$what: ${app.all.value.life.books}", e) }; rule.waitForIdle() }
    private fun book(id: Long) = app.all.value.library.book(id)!!

    /** A made-up library: nothing in it is his. */
    private val pages = List(40) { p -> if (p == 3) "" else (if (p % 8 == 0) "الفصل ${listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس")[p / 8]}\n" else "") +
        "كان الكتاب على الرف القديم في صفحة ${p + 1}، وكان الضوء يسقط عليه كل مساء كأنه يناديه. مدّ يده وفتحه بهدوء، فوجد على الورقة الأولى اسم جده بخط صغير.\n" +
        "SMART هي طريقة لكتابة الأهداف، وكل حرف منها يذكّرك بشرط: أن يكون الهدف محدداً، وأن تقدر تقيسه، وأن يكون له موعد تعرفه من البداية.\n" +
        "ومن يقرأ كل يوم يجد في الكتب أصدقاء لا يتعبون من الحديث، ولا يملّون من السؤال نفسه إذا تكرر. ثم جلس قرب النافذة وقرأ حتى غاب الضوء.\n" +
        "وفي الصباح عاد إلى المكان نفسه، فوجد الصفحة مفتوحة حيث تركها، والقهوة باردة على الطاولة، والبيت ساكناً كأن الليل لم ينته بعد." }
    private fun cover(id: Long, a: Long, z: Long) {
        val b = Bitmap.createBitmap(360, 520, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawRect(0f, 0f, 360f, 520f, Paint().apply { shader = LinearGradient(0f, 0f, 200f, 520f, z.toInt(), a.toInt(), Shader.TileMode.CLAMP) }); drawCircle(180f, 210f, 80f, Paint(1).apply { color = 0x55FFFFFF }) }
        app.library.folder(id).mkdirs(); // the large one too: this machine cannot draw from a PDF
        listOf(app.library.cover(id), java.io.File(app.library.folder(id), "cover-big.png")).forEach { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; app.library.file(id).writeText("x")
        // nor look for chapters in one: they are found already
        java.io.File(app.library.folder(id), "chapters.json").writeText("""{"v":3,"for":"${id == 1L}:ar","chapters":[["الفصل الأول",0],["الفصل الثاني",8],["الفصل الثالث",16],["",20],["الفصل الرابع",24],["الفصل الخامس",32]]}""")
    }
    private fun open(night: Boolean = false, full: Boolean = true) {
        now = LocalDateTime.parse(if (night) "2027-01-05T22:00:00" else "2027-01-05T15:00:00").atZone(Clock.zone).toInstant().toEpochMilli(); val t = LocalDate.parse("2027-01-05").toEpochDay(); val hour = 3_600_000L; val lib = app.library
        runBlocking {
            app.dao.putSettings(Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 9, medals = setOf("book:1")).rows())
            if (full) {
                val at = pages[17].indexOf("ومن يقرأ"); lib.dao.putShelves(listOf(Shelf(1, "تطوير الذات", 0), Shelf(2, "أدب", 1), Shelf(3, "تاريخ", 2)))
                app.dao.putBooks(listOf(
                    Book(1, "ضوء على الرف", "سالم المهدي", 40, 18, 0, Book.READING, t - 9, 0, "ar", 2, listOf("مقالات"), "a", now - 99 * hour, false, 1, now - hour, at, "ومن يقرأ كل يوم يجد في الكتب أصدقاء", Book.TEXT, Nail(17, true, at, 0f, "ومن يقرأ كل يوم يجد في الكتب أصدقاء", now)),
                    Book(2, "عادات صغيرة تكبر مع الأيام والسنين", "نورة العتيبي", 212, 81, 1, Book.READING, t - 20, 0, "ar", 1, hash = "b", addedAt = now - 90 * hour, coverAt = 1, lastOpenedAt = now - 48 * hour, text = Book.PICTURES),
                    Book(3, "رسائل إلى مدينة بعيدة", "هند الشمري", 150, 0, 2, Book.WANT, shelfId = 2, hash = "c", addedAt = now - 20 * hour, coverAt = 1, text = Book.PICTURES),
                    Book(4, "دفتر المسافر", "", 96, 96, 3, Book.DONE, t - 40, t - 3, shelfId = 2, hash = "d", addedAt = now - 80 * hour, lastOpenedAt = now - 70 * hour, text = Book.PICTURES),
                    Book(5, "A Quiet Shelf", "Rami Noor", 688, 0, 4, Book.WANT, language = "en", shelfId = 1, hash = "e", addedAt = now - 70 * hour, text = Book.PICTURES),
                    Book(6, "كتاب كتبته بيدي", "بدون ملف", 320, 118, 5, Book.READING, t - 30)))
                lib.dao.putPages(pages.mapIndexed { i, s -> PageText(1, i, s) }); cover(1, 0xFF6B4A2F, 0xFFB98A56); cover(2, 0xFF35523F, 0xFF8FB08E); cover(3, 0xFF274060, 0xFF7FA3C7); listOf(4L, 5L).forEach { app.library.folder(it).mkdirs(); app.library.file(it).writeText("x") }
                lib.highlight(1, 17, at, at + 48); val m = pages[5].indexOf("مدّ يده"); lib.dao.putHighlights(listOf(lib.highlight(1, 5, m, m + 20)!!.copy(note = "أرجع لها بعدين", tags = listOf("مهم")))); lib.dao.putWords(listOf(Word(1, 1, "ساكناً", "والبيت ساكناً كأن الليل لم ينته بعد", "هادئ", 5)))
                app.dao.putReadings(listOf(Reading(1, 1, t - 1, 12, 1500), Reading(2, 2, t - 2, 20, 2400), Reading(3, 6, t, 13)))
            }
            kotlinx.coroutines.withTimeout(20_000) { app.all.first { it.ready && it.prefs.onboarded && (!full || (it.life.books.size == 6 && it.life.readings.size == 3 && it.life.marks.size == 2)) } }
        }
        println("MARK launch"); scene = ActivityScenario.launch(MainActivity::class.java); println("MARK launched"); tap("tab_BOOKS"); see("books")
    }

    private fun walk(night: Boolean) { val n = if (night) "night" else "day"
        open(night); see("now_ضوء على الرف"); Thread.sleep(600); shot("b01_shelves_$n"); down("shelf_أدب"); shot("b02_shelves_$n"); rule.onNodeWithTag("books").performScrollToIndex(0)
        tap("look"); see("look_sheet"); shot("b03_look_$n"); tap("view_SPINES"); close("look_sheet"); until("spines") { it.read.look == Look.SPINES }; down("shelf_أدب"); shot("b04_spines_$n"); rule.onNodeWithTag("books").performScrollToIndex(0); tap("look"); tap("view_LIST"); close("look_sheet"); until("list") { it.read.look == Look.LIST }; down("shelf_أدب"); shot("b05_list_$n"); rule.onNodeWithTag("books").performScrollToIndex(0)
        tap("kept_open"); see("kept"); shot("b06_marks_$n"); tap("kept_WORDS"); shot("b07_words_$n"); tap("kept_NAILS"); shot("b08_nails_$n"); back(); see("books")
        tap("now_ضوء على الرف"); see("book_page"); Thread.sleep(900); shot("b09_book_$n"); tap("edit_book"); see("edit_sheet"); shot("b10_edit_$n"); close("edit_sheet"); tapDown("chapters"); see("chapters_sheet"); see("chapter_2"); see("chapter_picture_3"); shot("b11_chapters_$n"); close("chapters_sheet")
        tapDown("read"); see("pdf_pager"); see("page_label"); shot("b12_reader_$n"); rule.onNodeWithTag("page_label").assertTextContains("صفحة 18 من 40"); assertTrue("the whole screen is the book's", rule.onAllNodesWithTag("tab_BOOKS").fetchSemanticsNodes().isEmpty())
        tap("font_btn"); see("display_sheet"); shot("b13_font_$n"); tap("display_tab_COLOURS"); shot("b14_paper_$n"); tap("display_tab_PAGE"); shot("b15_page_$n"); tap("display_close"); gone("display_sheet")
        tap("tool_btn_sounds"); see("sounds_sheet"); shot("b16_sounds_$n"); close("sounds_sheet"); tap("search_btn"); see("search_sheet"); rule.onNodeWithTag("find_field").performTextInput("النافذة"); rule.waitUntil(5000) { rule.onAllNodesWithText("النتائج: 39").fetchSemanticsNodes().isNotEmpty() }; shot("b17_search_$n"); close("search_sheet")
        tap("reader_more"); see("more_sheet"); shot("b18_more_$n"); tap("to_tools"); see("tools_sheet"); shot("b19_tools_$n"); close("tools_sheet"); tap("marker_btn"); see("marker_done"); shot("b20_marker_$n"); tap("marker_done"); tap("pin_btn"); until("no nail") { it.library.book(1)!!.nail == null }; tap("pin_btn"); see("nail_cancel"); shot("b21_nailing_$n"); tap("nail_cancel")
    }
    /** What he takes off the page waits in the menu: nothing is ever lost, in a book of either kind. */
    @Test fun aButtonPutAwayIsInTheMenu() {
        open(); tap("now_ضوء على الرف"); tapDown("read"); see("page_label"); val three = listOf("chapters" to "tool_btn_chapters", "font" to "font_btn", "search" to "search_btn"); three.forEach { see(it.second) }; tap("reader_more"); tap("to_tools"); see("tools_sheet"); three.forEach { tap("show_${it.first}") }; close("tools_sheet")
        three.forEach { gone(it.second) }; tap("reader_more"); see("more_sheet"); three.forEach { see("more_${it.first}") }; shot("b19b_menu"); tap("more_font"); see("display_sheet")
    }
    @Test fun byDay() = walk(false)
    @Test fun atNight() = walk(true)

    @Test fun shelvesOfHisOwn() {
        open(); tap("state_${Book.DONE}"); see("book_دفتر المسافر"); assertTrue(rule.onAllNodesWithTag("book_رسائل إلى مدينة بعيدة", true).fetchSemanticsNodes().isEmpty()); tap("state_-1")
        tap("search"); type("search_field", "مقالات"); see("book_ضوء على الرف"); assertTrue("a tag is found", rule.onAllNodesWithTag("shelf_تطوير الذات", true).fetchSemanticsNodes().isEmpty()); back(); see("shelf_تطوير الذات")
        down("new_shelf"); tap("new_shelf"); type("line_field", "روايات"); shot("b30_new_shelf"); tapDown("line_save"); gone("line_sheet"); until("a shelf") { a -> a.life.shelves.map { it.name } == listOf("تطوير الذات", "أدب", "تاريخ", "روايات") }
        down("head_أدب"); tap("head_أدب"); see("shelf_sheet"); shot("b31_shelf"); close("shelf_sheet"); act("head_أدب", "قدّمه"); until("first") { it.life.shelves.first().name == "أدب" }
        rule.onNodeWithTag("books").performScrollToIndex(0); tap("now_ضوء على الرف"); tap("edit_book"); type("edit_title", "ضوء على الرف القديم"); tapDown("edit_shelf_روايات"); tapDown("edit_color_6"); tapDown("edit_save"); gone("edit_sheet"); until("changed") { a -> a.library.book(1)!!.let { b -> b.title == "ضوء على الرف القديم" && b.color == 6 && a.life.shelves.first { it.id == b.shelfId }.name == "روايات" && b.nail != null } }
        back(); down("head_أدب"); tap("head_أدب"); tap("shelf_remove"); tap("yes"); until("the books stay") { a -> a.life.shelves.size == 3 && a.life.books.size == 6 && a.life.books.none { it.shelfId == 2L } }
        down("add_book"); shot("b32_foot"); rule.onNodeWithTag("books").performScrollToIndex(0); tap("look"); tapDown("credits"); see("credits_sheet"); shot("b33_credits")
    }

    /** Held for a moment and drawn over the others: that is their order from now on, in each way of showing them, and one touch takes it back. */
    @Test fun booksInOrderByTheFinger() {
        open(); val shelf = "تطوير الذات"; fun row() = app.all.value.library.let { l -> l.ordered(l.books.filter { b -> b.shelfId == l.shelves.first { it.name == shelf }.id }).map { it.title } }
        val was = row(); assertTrue(was.size >= 2); down("shelf_$shelf"); see("book_${was[0]}"); val a = rule.onNodeWithTag("book_${was[0]}", true).fetchSemanticsNode().boundsInRoot; val b = rule.onNodeWithTag("book_${was[1]}", true).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("book_${was[0]}", true).performTouchInput { down(center); advanceEventTime(900); repeat(12) { moveBy(Offset((b.center.x - a.center.x) * 1.15f / 12, 0f), 40) } }; rule.waitForIdle(); shot("b34_held"); rule.onNodeWithTag("book_${was[0]}", true).performTouchInput { advanceEventTime(200); up() }
        until("his own order") { it.read.order == Order.MINE }; assertEquals(listOf(was[1], was[0]), row().take(2)); shot("b35_mine"); rule.onNodeWithText("تراجع").performClick(); until("as it was") { it.read.order != Order.MINE }; assertEquals(was, row())
        listOf(Look.SPINES, Look.LIST).forEach { look -> app.shelve { prefs { it.copy(look = look, order = Order.READ) } }; until("$look") { it.read.look == look && it.read.order == Order.READ }; val old = row(); down("shelf_$shelf"); act("book_${old[1]}", "قدّمه"); until("moved in $look") { it.read.order == Order.MINE }; assertEquals(old[1], row()[0]) }
        rule.onNodeWithTag("books").performScrollToIndex(0); tap("look"); see("order_MINE"); shot("b36_order"); close("look_sheet")
    }

    // ---------------------------------------------------------------- EPUB
    private fun send(f: java.io.File, type: String = "application/epub+zip") = android.content.Intent(android.content.Intent.ACTION_VIEW, null, app, MainActivity::class.java).setDataAndType(android.net.Uri.fromFile(f), type)
    /** A book touched in another app: he looks into it, and it is nowhere among his. He leaves, and nothing of it is left. */
    @Test fun aBookLookedInto() {
        open(); tap("tab_TODAY"); val n = app.all.value.life.books.size; val f = MadeEpub.file(app.cacheDir, "كتاب_تجربة.epub"); scene.onActivity { it.onNewIntentForTest(send(f)) }
        see("keep_guest"); assertEquals(n, app.all.value.life.books.size); until("its words") { it.library.guests.singleOrNull()?.hasText == true }; Thread.sleep(500); shot("e01_cover"); tap("reader_more"); assertTrue(rule.onAllNodesWithTag("to_book").fetchSemanticsNodes().isEmpty()); tap("jump_row"); type("jump_field", "3"); tapDown("jump_go"); Thread.sleep(700); shot("e02_page"); tap("tool_btn_chapters"); see("chapters_sheet"); see("chapter_1"); shot("e03_chapters"); close("chapters_sheet")
        val id = app.all.value.library.guests.single().id; back(); until("gone") { it.library.guests.isEmpty() }; assertFalse(app.library.folder(id).exists()); assertEquals(n, app.all.value.life.books.size); assertTrue(runBlocking { app.library.dao.pages(id).isEmpty() })
    }
    /** What he marked in it asks before it is lost; put on a shelf, the book is his with all of it. */
    @Test fun aBookLookedIntoAndKept() {
        open(); val f = MadeEpub.file(app.cacheDir, "كتاب_تجربة.epub"); scene.onActivity { it.onNewIntentForTest(send(f, "application/octet-stream")) }; see("keep_guest"); until("its words") { it.library.guests.singleOrNull()?.hasText == true }; val id = app.all.value.library.guests.single().id
        runBlocking { app.library.highlight(id, 2, 0, 12); app.library.addReading(id, 90, 2, 20824) }; until("marked") { a -> a.library.highlights.any { it.bookId == id } && a.life.marks.none { it.bookId == id } && a.life.readings.none { it.book == id } }
        back(); see("leave_keep"); shot("e04_leaving"); tap("leave_keep"); see("keep_sheet"); shot("e05_which_shelf"); tap("keep_أدب"); until("his") { a -> a.life.books.any { it.id == -id && it.shelfId == 2L } && a.library.guests.isEmpty() && a.life.marks.any { it.bookId == -id } && a.life.readings.any { it.book == -id } }
        see("page_label"); assertTrue(rule.onAllNodesWithTag("keep_guest").fetchSemanticsNodes().isEmpty()); shot("e06_kept"); back(); see("book_page"); Thread.sleep(700); shot("e07_book"); assertTrue(app.library.file(-id).name.endsWith(".epub")); assertFalse(app.library.folder(id).exists())
        // touched again, it is his own that opens
        scene.onActivity { it.onNewIntentForTest(send(f)) }; see("page_label"); assertTrue(app.all.value.library.guests.isEmpty())
    }
    /** Without a cover of its own its first page is its cover, on the shelf and in the hand. */
    @Test fun anEpubWithoutACover() {
        open(); val f = MadeEpub.file(app.cacheDir, "بلا غلاف.epub", bare = true); val b = runBlocking { (app.importer.add(android.net.Uri.fromFile(f)) as Added.New).book }; assertTrue(app.library.cover(b.id).exists())
        assertNotNull(com.imjeex.masar.ui.bookSkin(app, b, com.imjeex.masar.ui.BackCover(0, "", listOf("كلام")))); until("there") { it.library.book(b.id) != null }; scene.onActivity { it.onNewIntentForTest(send(f)) }; see("page_label"); back(); see("book_page"); Thread.sleep(1500); shot("e11_no_cover")
    }
    /** All that is done with words, on a page of an EPUB: larger letters, another font, a dark page, marking and searching. */
    @Test fun readingAnEpub() {
        open(); val f = MadeEpub.file(app.cacheDir, "كتاب_تجربة.epub"); val b = runBlocking { (app.importer.add(android.net.Uri.fromFile(f)) as Added.New).book }; app.takeTexts(); until("its words") { it.library.book(b.id)?.hasText == true }; assertEquals("طريق الجبل", b.title); assertEquals("سالم المثال", b.author)
        scene.onActivity { it.onNewIntentForTest(send(f)) }; see("page_label"); tap("reader_more"); tap("jump_row"); type("jump_field", "3"); tapDown("jump_go"); Thread.sleep(700)
        rule.onNodeWithTag("pdf_page_2").performTouchInput { longClick(Offset(width * .5f, height * .4f)) }; see("held_bar"); tap("held_mark"); until("marked") { a -> a.library.highlights.any { it.bookId == b.id } }; shot("e08_marked")
        tap("search_btn"); see("find_field"); rule.onNodeWithTag("find_field").performTextInput("Riyadh"); rule.waitUntil(5000) { rule.onAllNodesWithText("النتائج: 1").fetchSemanticsNodes().isNotEmpty() }; close("search_sheet")
        app.shelve { prefs { it.copy(size = 1.25f) } }; see("laid_page_2"); Thread.sleep(700); shot("e09_larger"); app.shelve { prefs { it.copy(size = 1f, letter = "Scheherazade", pageColor = Mode.NIGHT.page, textColor = Mode.NIGHT.ink) } }; Thread.sleep(900); shot("e10_font_night")
    }

    /** The book in the hand: turned to its spine, its back, its head and its foot, and opened by a touch. */
    @Test fun theBookIsTurnedAndOpened() {
        open(); tap("now_ضوء على الرف"); see("book_page"); Thread.sleep(900); rule.waitForIdle(); rule.mainClock.autoAdvance = false
        listOf("side" to Offset(.32f, 0f), "back" to Offset(.42f, 0f), "top" to Offset(0f, .30f), "under" to Offset(0f, -.62f)).forEach { (name, d) ->
            rule.onNodeWithTag("book3d").performTouchInput { down(center); repeat(12) { moveBy(Offset(width * d.x / 12, height * d.y / 12)) }; repeat(8) { advanceEventTime(40); move() }; up() }; rule.mainClock.advanceTimeBy(300); shot("b40_$name")
        }
        rule.mainClock.advanceTimeBy(6000); shot("b41_stands_again"); rule.mainClock.autoAdvance = true; assertEquals("turning it opens nothing", 1, rule.onAllNodesWithTag("book_page").fetchSemanticsNodes().size); tap("book3d"); see("pdf_pager")
    }

    @Test fun pagesTurnAndThePlaceIsKept() {
        open(); tap("read_now"); see("pdf_pager"); see("page_label")
        repeat(4) { rule.onNodeWithTag("pdf_pager").performTouchInput { swipeRight(startX = width * .15f, endX = width * .9f) }; rule.waitForIdle(); Thread.sleep(400); rule.waitForIdle(); see("page_label") }; shot("b50_turned")
        rule.onNodeWithTag("pdf_pager").performTouchInput { click(center.copy(y = height * .4f)) }; gone("page_label"); back(); see("books"); Thread.sleep(600); val b = runBlocking { app.library.dao.book(1)!! }
        assertTrue("went on from page 18, now ${b.page}", b.lastPage > 17); assertEquals(oneLine(pages[b.lastPage].drop(b.lastOffset).take(90)), oneLine(b.lastSnippet)); assertTrue("today's reading is written down", app.all.value.life.readings.any { it.book == 1L && it.day == LocalDate.parse("2027-01-05").toEpochDay() })
        shot("b50b_back"); see("page_ضوء على الرف"); rule.onNodeWithTag("page_ضوء على الرف", true).assertTextContains("صفحة ${b.page} من 40")
    }

    /** Letter, size and spacing are done on the book's own page, and the words he was at stay his place. */
    @Test fun aFontChangeKeepsTheWords() {
        open(); tap("read_now"); see("pdf_page_17"); Thread.sleep(700); shot("b90_own"); val before = runBlocking { app.library.dao.book(1)!!.let { it.lastPage to it.lastOffset } }
        app.shelve { prefs { it.copy(size = 1.6f) } }; see("laid_page_17"); Thread.sleep(700); rule.waitForIdle(); shot("b91_larger"); for (size in listOf(2.4f, 1.2f, 1.6f)) { app.shelve { prefs { it.copy(size = size) } }; Thread.sleep(900); rule.waitForIdle() }; Thread.sleep(600)
        assertEquals(before.first, runBlocking { app.library.dao.book(1)!!.lastPage })
        tap("font_btn"); see("display_sheet"); tap("font_Vazirmatn"); Thread.sleep(1500); rule.waitForIdle(); see("display_sheet"); assertEquals("Vazirmatn", app.all.value.read.letter); shot("b92_other_letter")
        tap("font_reset"); until("as the book has it") { !it.read.relaid }; see("pdf_page_17"); tap("display_close"); gone("display_sheet")
    }
    private fun hold(x: Float, y: Float) { rule.onNodeWithTag("pdf_page_17").performTouchInput { longClick(Offset(width * x, height * y)) }; see("held_bar") }
    /** A long press takes a word: it is marked, noted, kept as a word, and the voice can go on from it. All on the page itself. */
    @Test fun wordsAreHeldOnTheOwnPage() {
        open(); runBlocking { app.library.dao.dropHighlights(1); app.library.setNail(1, null) }; until("clean") { it.library.highlights.isEmpty() }; tap("read_now"); see("pdf_page_17"); Thread.sleep(900); rule.waitForIdle(); hold(.6f, .22f); shot("b93_held")
        tap("held_mark"); gone("held_bar"); until("marked") { it.library.highlights.size == 1 }; val h = app.all.value.library.highlights.single(); assertEquals(pages[17].substring(h.start, h.end), h.text); assertTrue(h.text.isNotBlank() && !h.text.contains(' '))
        hold(.6f, .22f); see("held_unmark"); tap("held_unmark"); until("unmarked") { it.library.highlights.isEmpty() }; rule.onNodeWithText("تراجع").performClick(); until("back again") { it.library.highlights.size == 1 }
        hold(.6f, .22f); tap("held_word"); see("word_sheet"); scene.onActivity { (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        // the phone's back lets go of the words first, and only then leaves the book
        hold(.6f, .35f); back(); gone("held_bar"); see("pdf_pager")
        tap("pin_btn"); see("nail_cancel"); rule.onNodeWithTag("pdf_page_17").performTouchInput { click(Offset(width * .5f, height * .35f)) }; until("on a word") { it.library.book(1)!!.nail?.inText == true }
    }
    /** A touch on a sentence while the voice reads does nothing by itself; after the button it goes on from there. */
    @Test fun theVoiceGoesFromSentenceToSentence() {
        open(); tap("read_now"); see("pdf_page_17"); Thread.sleep(900); Voice.state.value = Speaking(1, 17, 0, 40, false, "ammar"); see("say_pick"); shot("b94_listen")
        val touch = { rule.onNodeWithTag("pdf_page_17").performTouchInput { click(Offset(width * .5f, height * .3f)) }; rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle() }
        touch(); assertEquals("an accidental touch moves nothing", 0, Voice.state.value!!.start); gone("say_pick"); touch(); see("say_pick")
        tap("say_pick"); see("pick_cancel"); rule.onNodeWithTag("pdf_page_17").performTouchInput { click(Offset(width * .5f, height * .3f)) }; gone("pick_cancel"); rule.waitUntil(5000) { (Voice.state.value?.start ?: 0) > 0 }
        Voice.stop(); rule.waitForIdle(); Thread.sleep(400)
    }
    /** What only a book with words can do is not shown over a book of pictures, and it says so. */
    @Test fun aBookOfPicturesSaysWhatItCannotDo() {
        open(); tap("now_ضوء على الرف"); back(); down("shelf_تطوير الذات"); tap("book_عادات صغيرة تكبر مع الأيام والسنين"); tapDown("read"); see("only_pictures"); Thread.sleep(600); shot("b95_pictures")
        listOf("tool_btn_listen", "search_btn", "marker_btn").forEach { assertTrue(it, rule.onAllNodesWithTag(it, true).fetchSemanticsNodes().isEmpty()) }; tap("font_btn"); see("display_sheet"); assertTrue(rule.onAllNodesWithTag("display_tab_FONT", true).fetchSemanticsNodes().isEmpty())
    }

    /** The last page asks whether the book is finished, and he says so himself. */
    @Test fun theLastPageEndsTheBook() {
        open(); runBlocking { app.library.dao.setPlace(1, now, 39, 0, "كلمة"); app.library.setNail(1, null) }; until("near its end") { it.library.book(1)!!.page == 40 }; tap("read_now"); see("finished"); shot("b51_last"); tap("finished"); until("done") { a -> a.library.book(1)!!.let { it.state == Book.DONE && it.doneDay == LocalDate.parse("2027-01-05").toEpochDay() } }; gone("finished"); back(); see("books"); shot("b52_done")
    }

    private fun top(tag: String) = rule.onAllNodesWithTag(tag, true).onFirst().fetchSemanticsNode().positionInRoot.y
    /** The way of his film: from the middle of Today to the book, into it, and back. Each step back is the step he came by, and Today is where he left it. */
    @Test fun backIsTheWayHeCame() {
        open(); tap("tab_TODAY"); see("today"); tapDown("today_book"); see("book_page"); back(); see("today"); val high = top("today_book"); rule.onNodeWithTag("today").performTouchInput { swipeUp(startY = height * .6f, endY = height * .45f) }; rule.waitForIdle(); val was = top("today_book"); assertTrue("scrolled down: $high, $was", was < high - 20)
        tap("today_book"); see("book_page"); tapDown("read"); see("page_label"); back(); see("book_page"); back(); see("today"); gone("book_page"); assertTrue("not the shelves", rule.onAllNodesWithTag("books").fetchSemanticsNodes().isEmpty()); assertEquals("where he was", was, top("today_book"), 1f)
        // the arrow on the page is the same step
        tap("today_book"); see("book_page"); tap("back"); see("today"); assertEquals(was, top("today_book"), 1f)
        // from the shelves, scrolled, the way back is to the same shelf
        tap("tab_BOOKS"); see("books"); down("add_book"); val shelf = top("add_book"); down("shelf_none"); val at = top("shelf_none"); tap("book_كتاب كتبته بيدي"); see("book_page"); back(); see("books"); assertEquals(at, top("shelf_none"), 1f); assertTrue(shelf > 0)
        back(); see("today"); assertEquals("and from the shelves to the day", was, top("today_book"), 1f)
    }

    @Test fun marksOpenAtTheirWords() {
        open(); tap("kept_open"); rule.onAllNodesWithText("مدّ يده", substring = true).onFirst().performClick(); see("pdf_pager"); see("page_label"); rule.onNodeWithTag("page_label").assertTextContains("صفحة 6 من 40"); back(); see("kept"); tap("quote"); see("quote_sheet"); shot("b53_quote"); close("quote_sheet"); assertEquals("a look at page 6 does not move him from page 18", 18, book(1).page)
        // from the moment he turns a page there, it is where he reads
        rule.onAllNodesWithText("مدّ يده", substring = true).onFirst().performClick(); see("page_label"); rule.onNodeWithTag("pdf_pager").performTouchInput { swipeRight(startX = width * .15f, endX = width * .9f) }; Thread.sleep(400); rule.waitForIdle(); until("he reads on from there") { it.library.book(1)!!.page in 6..7 }
    }

    /** The nail stands on page 18 and he read on to page 31: both are named, and looking at the nail loses nothing. */
    @Test fun theNailAndTheLastPageAreTwoPlaces() {
        open(); runBlocking { app.library.dao.setPlace(1, now, 30, 0, "كلمة") }; until("read on") { it.library.book(1)!!.page == 31 }; rule.onNodeWithText("أكمل من المسمار، صفحة 18").assertExists(); shot("b57_apart_shelves"); tap("now_ضوء على الرف"); see("read_last"); Thread.sleep(900); shot("b58_apart")
        tapDown("read"); see("page_label"); rule.onNodeWithTag("page_label").assertTextContains("صفحة 18 من 40"); Thread.sleep(700); back(); see("book_page"); assertEquals(31, book(1).page)
        // a visit to another screen brings him back to the page he was looking at, and a leap inside the book offers the way back
        tapDown("read"); see("page_label"); tap("reader_more"); tap("to_marks"); see("kept"); back(); see("page_label"); rule.onNodeWithTag("page_label").assertTextContains("صفحة 18 من 40"); tap("reader_more"); tap("jump_row"); type("jump_field", "7"); tapDown("jump_go"); rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة 7 من 40").fetchSemanticsNodes().isNotEmpty() }; shot("b59b_leap"); rule.onNodeWithText("ارجع").performClick(); rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة 18 من 40").fetchSemanticsNodes().isNotEmpty() }
        runBlocking { app.library.dao.setPlace(1, now, 30, 0, "كلمة") }; back(); see("book_page"); runBlocking { Thread.sleep(500); app.library.dao.setPlace(1, now, 30, 0, "كلمة") }; until("page 31") { it.library.book(1)!!.page == 31 }; tapDown("read_last"); see("page_label"); rule.onNodeWithTag("page_label").assertTextContains("صفحة 31 من 40")
        // the nail is taken out by a wrong touch, and comes back
        back(); see("book_page"); tapDown("read"); see("page_label"); tap("pin_btn"); until("out") { it.library.book(1)!!.nail == null }; shot("b59_undo"); rule.onNodeWithText("تراجع").performClick(); until("back") { it.library.book(1)!!.nail != null }
    }

    /** Deleted from a page that was opened inside the reader: nothing of the book is left to come back to. */
    @Test fun deletedFromInsideTheReader() {
        open(); tap("now_ضوء على الرف"); see("book_page"); tapDown("to_shelf"); see("place_sheet"); shot("b64_place"); tap("place_shelf_تاريخ"); gone("place_sheet"); until("moved") { it.library.book(1)!!.shelfId == 3L }
        tapDown("read"); see("page_label"); tap("reader_more"); tap("to_book"); see("book_page"); tapDown("delete_book"); tap("yes"); until("gone") { it.library.book(1) == null }; see("books"); see("shelf_أدب")
    }

    /** After a backup on another phone: the book is there, its file is not. */
    @Test fun aBookWithoutItsFile() {
        app.library.file(1); open(); app.library.file(1).delete(); scene.close(); scene = ActivityScenario.launch(MainActivity::class.java); tap("tab_BOOKS"); tap("now_ضوء على الرف"); see("no_file"); see("choose_file"); Thread.sleep(900); shot("b65_no_file"); assertEquals(18, book(1).page)
    }

    @Test fun theSleepTimer() {
        open(); tap("read_now"); see("page_label"); Voice.state.value = Speaking(1, 17, 0, 40, true, "ammar"); see("listen_bar"); shot("b54_listening"); tap("listen_sleep"); see("sleep_sheet"); shot("b55_sleep"); tap("sleep_60"); gone("sleep_sheet"); assertTrue(Voice.sleep.value!!.at > 0)
        rule.waitUntil(5000) { rule.onAllNodesWithText("يوقف بعد ساعة", substring = true).fetchSemanticsNodes().isNotEmpty() }; tap("listen_sleep"); type("sleep_minutes", "٤٥"); tapDown("sleep_own"); gone("sleep_sheet"); rule.waitUntil(5000) { rule.onAllNodesWithText("45 د", substring = true).fetchSemanticsNodes().isNotEmpty() }; shot("b56_sleeping")
        // the end of the chapter: page 18 is in the third one, the next begins on page 21
        tap("listen_sleep"); tap("sleep_chapter"); gone("sleep_sheet"); assertEquals(20, Voice.sleep.value!!.page); tap("listen_sleep"); tap("sleep_off"); gone("sleep_sheet"); assertNull(Voice.sleep.value)
    }

    /** The voice begins where he reads now, not where it was heard last. */
    @Test fun theVoiceBeginsWhereHeReads() {
        open(); tap("read_now"); see("page_label")
        fun at() = Voice.state.value!!.page + 1
        fun page(n: Int) = rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة $n من 40").fetchSemanticsNodes().isNotEmpty() }
        fun go(n: Int) { tap("reader_more"); tap("jump_row"); type("jump_field", "$n"); tapDown("jump_go"); page(n) }
        Voice.state.value = Speaking(1, 17, 0, 40, false, "ammar"); see("listen_bar"); go(20); tap("listen_toggle"); rule.waitUntil(5000) { Voice.state.value != null }; assertEquals("he read on to page 20", 20, at())
        Voice.stop(); rule.waitForIdle(); Thread.sleep(400)     // what the voice had asked of the data is answered before the data closes
    }
    /** He turns to another page while it reads: he is left there, the voice's place stays the book's place, and one touch brings him back to it. */
    @Test fun thePageIsHisWhileTheVoiceReads() {
        open(); tap("read_now"); see("page_label")
        fun page(n: Int) = try { rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة $n من 40").fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { shot("fail_page"); throw AssertionError("page $n", e) }
        fun go(n: Int) { tap("reader_more"); tap("jump_row"); type("jump_field", "$n"); tapDown("jump_go"); page(n) }
        fun says(p: Int, playing: Boolean = true) { Voice.state.value = Speaking(1, p, 0, 40, playing, "ammar"); rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle() }
        says(17); says(18); page(19); gone("to_voice"); go(30); see("to_voice"); shot("b95_away"); says(19); page(30); says(20); page(30); Thread.sleep(700); assertEquals("only looked at", 17, book(1).lastPage)
        rule.onNodeWithTag("pdf_page_29").performTouchInput { click(Offset(width * .5f, height * .3f)) }; gone("reader_more"); see("to_voice"); shot("b96_away_full"); tap("to_voice"); gone("to_voice"); rule.onNodeWithTag("pdf_page_20").performTouchInput { click(Offset(width * .5f, height * .3f)) }; page(21); says(21); page(22)
        // resting, and he has gone on: a step begins where he is, as «استماع» does
        says(21, false); go(25); tap("say_next"); rule.waitUntil(5000) { Voice.state.value?.page == 24 }; Voice.stop(); rule.waitForIdle(); Thread.sleep(400)
    }
    /** A page without words: it says so and asks, and never jumps by itself in silence. */
    @Test fun aPageWithoutWords() {
        open(); tap("read_now"); see("page_label"); tap("reader_more"); tap("jump_row"); type("jump_field", "4"); tapDown("jump_go"); rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة 4 من 40").fetchSemanticsNodes().isNotEmpty() }
        tap("tool_btn_listen"); rule.waitUntil(5000) { rule.onAllNodesWithText("هالصفحة ما فيها كلام ينقرأ").fetchSemanticsNodes().isNotEmpty() }; assertNull(Voice.state.value); shot("b97_no_words")
        rule.onNodeWithText("اسمع من صفحة 5").performClick(); rule.waitUntil(5000) { Voice.state.value?.page == 4 }; Voice.stop(); rule.waitForIdle(); Thread.sleep(400)
        tap("reader_more"); tap("jump_row"); type("jump_field", "3"); tapDown("jump_go"); rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة 3 من 40").fetchSemanticsNodes().isNotEmpty() }
        Voice.state.value = Speaking(1, 2, 0, 40, true, "ammar"); rule.waitForIdle(); Thread.sleep(300); Voice.state.value = Speaking(1, 4, 0, 40, true, "ammar"); rule.waitUntil(5000) { rule.onAllNodesWithText("صفحة 4 ما فيها كلام ينقرأ، كمّلت من 5").fetchSemanticsNodes().isNotEmpty() }; Voice.stop(); rule.waitForIdle(); Thread.sleep(400)
    }
    /** Size and space by buttons with the number between them; two looks that are ready, each with its own brightness. */
    @Test fun theLookByButtons() {
        open(); tap("read_now"); see("page_label"); tap("font_btn"); see("display_sheet"); rule.onNodeWithTag("size_says").assertTextContains("100%", substring = true); tap("size_less"); tap("size_more"); tap("size_more"); until("two steps") { it.read.size == 1.1f }; tap("spacing_more"); until("a step") { it.read.spacing == 1.05f }; shot("b98_steps"); tap("size_less"); until("one back") { it.read.size == 1.05f }
        tap("display_tab_COLOURS"); shot("b99_modes"); tap("mode_NIGHT"); until("night") { it.read.mode == Mode.NIGHT }; app.shelve { prefs { it.lit(.2f) } }; until("kept") { it.read.nightLight == .2f }; shot("b99_night"); tap("mode_EYE"); until("paper") { it.read.mode == Mode.EYE && it.read.light == null }; tap("mode_NIGHT"); until("as he left it") { it.read.light == .2f }; tap("display_close")
    }
    /** The list of the reader's tools calls each by the name its button has. */
    @Test fun oneNameForEachTool() {
        open(); tap("read_now"); see("page_label"); val names = READER_TOOLS.toMap()
        listOf("chapters" to "tool_btn_chapters", "font" to "font_btn", "listen" to "tool_btn_listen", "sounds" to "tool_btn_sounds", "search" to "search_btn").forEach { (id, tag) -> rule.onNode(hasTestTag(tag).and(hasText(names.getValue(id)).or(hasAnyDescendant(hasText(names.getValue(id))))), true).assertExists("$id is «${names[id]}»") }
        tap("reader_more"); listOf("jump", "highlights").forEach { rule.onNodeWithText(names.getValue(it)).assertExists() }
    }
    /** The first minutes after the update: his books are open to be read as they were. */
    @Test fun theUpdateDoesNotCloseHisBooks() {
        open(); val was = runBlocking { app.library.dao.pages(1) }; runBlocking { app.prefs { it.copy(ver = 5) } }; app.back(); until("updated") { it.prefs.ver == 11 }; Thread.sleep(1500); assertEquals(Book.TEXT, book(1).text); assertEquals(was, runBlocking { app.library.dao.pages(1) }); tap("read_now"); see("page_label")
    }
    /** A look that failed once was the end of it: the book stayed "pictures" for good. It is looked at again, and a file that cannot be read is not said to have no text. */
    @Test fun aBookTakenForPicturesIsLookedAtAgain() {
        open(); val lib = app.library; assertTrue("it has its file", lib.file(2).exists()); assertFalse(lib.gaveUp(2).exists()); runBlocking { app.prefs { it.copy(ver = 6) } }; app.back(); until("updated") { it.prefs.ver == 11 }
        rule.waitUntil(8000) { book(2).text != Book.PICTURES || lib.gaveUp(2).exists() }      // there is no reader of files here: what counts is that it is looked at
    }
    /** A book he has finished says so, and nothing on its page says that he stopped in the middle. */
    @Test fun finishedMeansFinished() {
        open(); tap("now_ضوء على الرف"); see("book_page"); tapDown("set_${Book.DONE}"); until("done") { it.library.book(1)!!.state == Book.DONE }; rule.onNodeWithTag("book_where").assertTextEquals("قريته كامل"); listOf("book_stop", "book_nail", "read_last").forEach { assertTrue(it, rule.onAllNodesWithTag(it, true).fetchSemanticsNodes().isEmpty()) }
        assertTrue(rule.onAllNodes(hasText("باقي", substring = true), true).fetchSemanticsNodes().isEmpty()); shot("b68_finished"); rule.onNodeWithText("اقراه من جديد").assertExists()
    }
    /** A book of pictures, one that waits for its file, and one that goes. */
    @Test fun otherBooks() {
        open(); down("shelf_none"); tap("book_كتاب كتبته بيدي"); see("choose_file"); Thread.sleep(900); shot("b60_waits"); back(); rule.onNodeWithTag("books").performScrollToIndex(0); down("shelf_تطوير الذات"); tap("book_عادات صغيرة تكبر مع الأيام والسنين"); see("pictures"); Thread.sleep(900); shot("b61_pictures");  assertEquals(38, book(2).percent)
        tapDown("set_${Book.DONE}"); until("done") { it.library.book(2)!!.state == Book.DONE }; tapDown("done_day"); shot("b62_day"); scene.onActivity { (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); tapDown("delete_book"); shot("b63_delete"); tap("yes"); until("gone") { it.library.book(2) == null }; see("books"); assertTrue("its days stay", app.all.value.life.readings.any { it.book == 2L })
    }

    @Test fun nothingYet() { open(full = false); shot("b70_empty") }
    @Test @Config(fontScale = 1.5f) fun bigLetters() { open(); Thread.sleep(600); shot("b80_shelves"); down("shelf_أدب"); shot("b81_shelves"); rule.onNodeWithTag("books").performScrollToIndex(0); tap("now_ضوء على الرف"); see("book_page"); Thread.sleep(900); shot("b82_book"); tapDown("read"); see("page_label"); shot("b83_reader"); tap("font_btn"); shot("b84_font") }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun smallPhone() { open(); Thread.sleep(600); shot("b85_shelves"); down("shelf_أدب"); shot("b86_shelves"); rule.onNodeWithTag("books").performScrollToIndex(0); tap("now_ضوء على الرف"); see("book_page"); Thread.sleep(900); shot("b87_book"); tapDown("read"); see("page_label"); shot("b88_reader"); tap("font_btn"); shot("b89_font") }
}
