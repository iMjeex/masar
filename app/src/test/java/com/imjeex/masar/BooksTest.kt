package com.imjeex.masar

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.imjeex.masar.data.*
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.pdf.Contents
import com.imjeex.masar.ui.Turn
import com.imjeex.masar.ui.around
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the library does with books, without a screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BooksTest {
    private lateinit var db: MasarDb
    private lateinit var lib: Library
    private val text = "كان الضوء يسقط على الكتاب، وكان الرجل يقرأ في الضوء كل مساء"
    @Before fun open() = runBlocking { val ctx = ApplicationProvider.getApplicationContext<Application>(); db = MasarDb.open(ctx); lib = Library(db, ctx.filesDir); book(1, text, "صفحة بدون الكلمة المطلوبة", "") }
    @After fun close() = db.close()

    private suspend fun book(id: Long, vararg pages: String) { lib.dao.putBook(Book(id, "كتاب $id", "", pages.size, 0, 0, Book.WANT, hash = "h$id", text = Book.TEXT)); lib.dao.dropPages(id); lib.dao.putPages(pages.mapIndexed { i, s -> PageText(id, i, s) }) }
    private fun mark(id: Long, words: String) = text.indexOf(words).let { Highlight(id, 1, 0, it, it + words.length, words) }

    /** A word that its marks have broken in pieces on the paper is one word again, and two words stay two. */
    @Test fun aWordInPiecesIsOne() {
        fun w(t: String, line: Int, x: Float) = com.imjeex.masar.pdf.WordAt(t, line, com.imjeex.masar.pdf.Spot(x - .05f, 0f, x, .1f), listOf(com.imjeex.masar.pdf.Spot(x - .05f, 0f, x, .1f)), true)
        val l = com.imjeex.masar.pdf.whole(listOf(w("الأشعار،", 0, .9f), w("وقُ", 0, .8f), w("مْص", 0, .7f), w("الأوبار", 0, .6f), w("في", 1, .9f), w("ها", 1, .8f), w("شيء", 1, .7f)), "الأشعار، وقمص الأوبار في ها شيء")
        assertEquals(listOf("الأشعار،", "وقُمْص", "الأوبار", "في", "ها", "شيء"), l.map { it.text }); assertEquals(.65f, l[1].spot.left, .001f); assertEquals(.8f, l[1].spot.right, .001f); assertEquals(2, l[1].letters.size)
    }
    @Test fun changingAWordMovesEverythingOnThePage() = runBlocking {
        lib.dao.putHighlights(listOf(mark(1, "يقرأ في الضوء"), mark(2, "كل مساء"))); val nail = text.indexOf("الرجل"); val stop = text.indexOf("كل")
        lib.dao.setPlace(1, 5, 0, stop, "كل مساء"); lib.nailText(1, 0, nail); assertEquals(2, lib.replaceWord(1, "الضوء", "النور الخافت"))
        val new = lib.dao.pageText(1, 0)!!; assertEquals("كان النور الخافت يسقط على الكتاب، وكان الرجل يقرأ في النور الخافت كل مساء", new)
        val hs = lib.dao.highlightsOn(1, 0).associateBy { it.id }; assertEquals("يقرأ في النور الخافت", hs.getValue(1).text); hs.values.forEach { assertEquals(it.text, new.substring(it.start, it.end)) }
        val b = lib.dao.book(1)!!; assertTrue(new.startsWith("الرجل", b.nail!!.offset)); assertTrue(b.nail!!.snippet.startsWith("الرجل")); assertTrue(new.startsWith("كل", b.lastOffset)); assertEquals("صفحة بدون الكلمة المطلوبة", lib.dao.pageText(1, 1))
    }
    /** A backup brings marks that were made on a page as it was then: they go back to their own words. */
    @Test fun marksFindTheirWordsAgain() = runBlocking {
        val m = mark(7, text.split(' ')[3]); lib.dao.putHighlights(listOf(m.copy(start = m.start + 5, end = m.end + 5))); val at = text.indexOf(text.split(' ')[4])
        lib.updateBook(1) { it.copy(page = 1, lastOffset = 0, lastSnippet = text.drop(at).take(30), nail = Nail(0, true, 0, 0f, text.drop(at).take(20), 1)) }; lib.anchor(1)
        assertEquals(m, lib.dao.highlight(7)); lib.dao.book(1)!!.let { assertEquals(at, it.lastOffset); assertEquals(at, it.nail!!.offset) }
    }
    /** The page is read more truly than on the day he marked it: his marks, nail and place go along with the mended words. */
    @Test fun marksFollowWordsThatWereMended() = runBlocking {
        val old = "ولد في القرية ، وفي عام ،2017 نشر كتابه الأول ثم رجع إلى القراءة كل يوم"; val new = com.imjeex.masar.pdf.TextLayer.fixText(old); assertEquals("ولد في القرية، وفي عام 2017، نشر كتابه الأول ثم رجع إلى القراءة كل يوم", new); book(2, new)
        fun m(id: Long, w: String) = old.indexOf(w).let { Highlight(id, 2, 0, it, it + w.length, w) }
        lib.dao.putHighlights(listOf(m(21, "وفي عام ،2017 نشر"), m(22, "رجع إلى القراءة"))); val at = old.indexOf("القرية"); val stop = old.indexOf("عام"); lib.updateBook(2) { it.copy(page = 1, lastOffset = stop, lastSnippet = old.drop(stop).take(90), nail = Nail(0, true, at, 0f, old.drop(at).take(60), 1)) }; lib.anchor(2)
        assertEquals(listOf("وفي عام 2017، نشر", "رجع إلى القراءة"), listOf(21L, 22).map { lib.dao.highlight(it)!!.let { h -> assertEquals(h.text, new.substring(h.start, h.end)); h.text } })
        lib.dao.book(2)!!.let { assertEquals(new.indexOf("القرية"), it.nail!!.offset); assertEquals(new.indexOf("عام"), it.lastOffset) }
    }
    @Test fun aHighlightThatLostItsPlaceKeepsItsWords() = runBlocking {
        lib.dao.putHighlights(listOf(Highlight(1, 1, 0, 4, 9, "كلام قديم"), Highlight(2, 1, 0, 900, 950, "كلام بعد آخر الصفحة"))); lib.replaceWord(1, "الرجل", "الشيخ")
        val hs = lib.dao.highlightsOn(1, 0).associateBy { it.id }; assertEquals("كلام قديم", hs.getValue(1).text); assertEquals("كلام بعد آخر الصفحة", hs.getValue(2).text); assertTrue(hs.getValue(2).end <= lib.dao.pageText(1, 0)!!.length)
    }
    @Test fun highlightsJoinInsteadOfStacking() = runBlocking {
        book(2, "واحد اثنين ثلاثة أربعة خمسة"); lib.highlight(2, 0, 0, 10, "أول"); lib.highlight(2, 0, 5, 16)
        val h = lib.dao.highlightsOn(2, 0).single(); assertEquals("واحد اثنين ثلاثة", h.text); assertEquals("أول", h.note); assertNull("spaces are nothing to highlight", lib.highlight(2, 0, 16, 17)); lib.highlight(2, 0, 17, 22); assertEquals(2, lib.dao.highlightsOn(2, 0).size)
    }
    @Test fun wordsMarkedWhileThePageChangesAreStillTheWordsTouched() = runBlocking {
        val seen = "كان الكتاب على الرف القديم"; book(2, "مقدمة جديدة. $seen"); val at = seen.indexOf("الرف")
        assertEquals("الرف", lib.highlight(2, 0, at, at + 4, words = "الرف")!!.text); assertNull(lib.highlight(2, 0, 0, 5, words = "راحت")); lib.nailText(2, 0, at, "الرف القديم"); assertTrue(lib.dao.book(2)!!.nail!!.snippet.startsWith("الرف"))
        assertEquals("deleting a word everywhere", 1, lib.replaceWord(2, "القديم", "")); assertTrue(lib.dao.pageText(2, 0)!!.endsWith("الرف "))
    }
    @Test fun deletingABookTakesItsMarksButKeepsTheDaysRead() = runBlocking {
        lib.dao.putHighlights(listOf(mark(1, "الكتاب"))); lib.dao.putWords(listOf(Word(1, 1, "الضوء", "", "", 0))); lib.folder(1).mkdirs(); lib.file(1).writeText("x"); lib.addReading(1, 60, 2, 20800); lib.addReading(1, 30, 1, 20800); lib.deleteBook(1)
        assertNull(lib.dao.book(1)); assertNull(lib.dao.pageText(1, 0)); assertEquals(0, lib.dao.highlightList().size + lib.dao.wordList().size); assertFalse(lib.folder(1).exists()); assertEquals(listOf(90L to 3), db.dao().readingList().map { it.seconds to it.pages })
    }
    @Test fun shelves() = runBlocking {
        listOf("أ", "ب", "ج", "أ").forEach { lib.addShelf(it) }; val (a, b, c) = lib.dao.shelfList(); assertEquals("a name is a shelf once", 3, lib.dao.shelfList().size)
        lib.orderShelves(listOf(c.id, a.id)); assertEquals("those he moved, in the places they held", listOf("ج", "ب", "أ"), lib.dao.shelfList().map { it.name })
        lib.updateBook(1) { it.copy(shelfId = a.id) }; lib.dropShelf(a.id); assertEquals("the book stays, without a shelf", 0L, lib.dao.book(1)!!.shelfId)
    }
    /** Books in his own order: those out of sight keep their places, a new one comes first, and one step brings the old order back. */
    @Test fun booksInHisOwnOrder() = runBlocking {
        val n = lib.dao.book(1)!!.copy(text = Book.TEXT); (11L..15L).forEach { lib.dao.putBook(n.copy(id = it, hash = "h$it")) }; lib.deleteBook(1); suspend fun now() = Shelves(books = db.dao().bookList(), prefs = ReadPrefs(order = Order.MINE)).ordered(db.dao().bookList()).map { it.id }
        lib.orderBooks(listOf(15, 14, 13, 12, 11), listOf(11, 15, 13)); assertEquals(listOf(11L, 14L, 15L, 12L, 13L), now()); assertEquals(Order.MINE, ReadPrefs.of(db.dao().settingList()).order)
        lib.dao.putBook(n.copy(id = 16, position = lib.front())); assertEquals(16L, now().first()); lib.orderBack(Order.NAME, mapOf(11L to 9)); assertEquals(11L, now().last()); assertEquals(Order.NAME, ReadPrefs.of(db.dao().settingList()).order)
    }
    @Test fun aBookGoesFromWantToDone() = runBlocking {
        lib.opened(1, 20800); lib.dao.setPlace(1, 5, 1, 14, "كلمات"); lib.dao.book(1)!!.let { assertEquals(Book.READING, it.state); assertEquals(20800L, it.startedDay); assertEquals(2, it.page); assertEquals(1, it.lastPage); assertEquals(66, it.percent) }
        lib.setState(1, Book.DONE, 20805); lib.dao.book(1)!!.let { assertEquals(20805L, it.doneDay); assertEquals(100, it.percent); assertEquals("and he is where he was", 1, it.lastPage) }
        lib.opened(1, 20900); assertEquals("looking into a finished book does not begin it again", Book.DONE, lib.dao.book(1)!!.state); lib.setState(1, Book.READING, 20900); lib.dao.book(1)!!.let { assertEquals(0L, it.doneDay); assertEquals(20800L, it.startedDay); assertEquals(66, it.percent) }
    }
    /** A backup has no files in it: the books come back and say that they wait for them; and a file whose words are gone is read again. */
    @Test fun afterABackupTheFilesDecide() = runBlocking {
        lib.settle(db.dao().bookList()); assertEquals("no file", Book.NOT_LOOKED, lib.dao.book(1)!!.text); lib.folder(1).mkdirs(); lib.file(1).writeText("x"); lib.updateBook(1) { it.copy(text = Book.TEXT) }; lib.settle(db.dao().bookList()); assertEquals(Book.TEXT, lib.dao.book(1)!!.text)
        lib.dao.dropPages(1); lib.settle(db.dao().bookList()); assertEquals("its words are taken again", Book.NOT_LOOKED, lib.dao.book(1)!!.text)
    }
    @Test fun choicesAndMinutes() = runBlocking {
        val p = ReadPrefs(Look.SPINES, Order.NAME, "ar", "Literata", 1.5f, 1.2f, fold = false, hiddenTools = setOf("a", "b"), voiceSpeed = 1.25f, voice = ""); assertEquals(p, ReadPrefs.of(p.rows())); assertEquals(ReadPrefs(), ReadPrefs.of(emptyList())); assertEquals("beside the app's own", Prefs(), Prefs.of(p.rows()))
        lib.prefs { p }; assertEquals(p, ReadPrefs.of(db.dao().settingList()))
        val b = Book(3, "أ", "ب", 90, 12, 2, Book.READING, 5, 0, "en", 7, listOf("س", "ص"), "h", 9, true, 8, 11, 4, "كلمة", Book.TEXT, Nail(3, true, 5, .25f, "هنا", 6), -4); val l = Life(books = listOf(b, b.copy(id = 4, nail = null)), readings = listOf(Reading(1, 3, 20800, 4, 300)), shelves = listOf(Shelf(7, "رف", 0)), marks = listOf(Highlight(1, 3, 2, 4, 9, "كلام", listOf("م"), "ملاحظة", 7)), words = listOf(Word(1, 3, "ك", "جملة", "معنى", 2, 9)))
        assertEquals(l, Backup.read(Backup.write(BackupData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), life = l)))!!.life)
        assertEquals("DOC WA0003", BookImporter.cleanName("DOC-WA0003.pdf")); assertNull(BookImporter.languageOf("DOC-WA0003")); assertEquals("ar", BookImporter.languageOf("النظرات pdf")); val tx = "واحد اثنين ثلاثة أربعة"; assertEquals("اثنين ثلاثة أربعة", around(tx, 11, 16, 7)); assertEquals("ثلاثة", around(tx, 11, 16, 4))
        val day = 20800L; val short = Life(readings = listOf(Reading(1, 1, day, 0, 20))); assertTrue("a glance is not a day of reading", short.activeDays(0).isEmpty()); assertEquals(setOf(day), short.copy(readings = listOf(Reading(1, 1, day, 0, 60))).activeDays(0))
    }
    /** The near side of the book goes with the finger, whichever way it goes; and it comes back to where it stood. */
    @Test fun theBookTurnsEveryWay() {
        fun near(q: Turn) = q.matrix().let { Triple(it[2], it[5], it[8]) }
        near(Turn.drag(20f, 0f)).let { (x, y, _) -> assertTrue("right", x > .3f); assertEquals(0f, y, .01f) }; near(Turn.drag(0f, 20f)).let { (x, y, _) -> assertTrue("down", y > .3f); assertEquals(0f, x, .01f) }
        var q = Turn.rest(true); repeat(9) { q = Turn.drag(20f, 0f) * q }; assertTrue("half round, its back is seen", q.matrix()[8] < 0); q = Turn.rest(true); repeat(9) { q = Turn.drag(0f, 20f) * q }; assertTrue("over its head too", q.matrix()[8] < 0)
        val back = q.toward(Turn.rest(true), 1f).matrix(); Turn.rest(true).matrix().forEachIndexed { i, v -> assertEquals(v, back[i], .01f) }
    }

    @Test fun gluedWordsArePartedOnlyWhenBothAreWordsOfTheBook() {
        val words = com.imjeex.masar.pdf.TextLayer.wordsOf(listOf("نعلم أننا الغش أثناء بال أمس الم أوى"))
        fun fix(s: String) = com.imjeex.masar.pdf.TextLayer.splitGlued(s, words)
        assertEquals("ونعلم أننا في الغش أثناء ذلك", fix("ونعلمأننا في الغشأثناء ذلك")); assertEquals("ولا أدري، لا أعرف", fix("ولاأدري، لاأعرف"))
        for (right in listOf("بالأمس", "المأوى", "والتأليف", "سألأ")) assertEquals(right, fix(right))
    }

    /** What a typesetter's Arabic loses on its way out of the file, found in a real book of his; the lines here are made up. */
    @Test fun signsAndForeignWordsStandWhereTheyBelong() {
        fun f(s: String) = com.imjeex.masar.pdf.TextLayer.fixText(s)
        assertEquals("في عام 2019، زادت بنسبة 40%، ثم وقفت.", f("في عام ،2019 زادت بنسبة ،%40 ثم وقفت .")); assertEquals("الفصل 3: البداية", f("الفصل :3 البداية")); assertEquals("كتاب The Long Way جميل", f("كتاب Way Long The جميل"))
        assertEquals("a number is never cut in its middle", listOf("الساعة 10:30، ثم", "بلغت 1,500، ثم", "بين 2010-2015، ثم", "يوم 15/3/2020، ثم", "الساعة 10:30: نام"), listOf("الساعة ،10:30 ثم", "بلغت ،1,500 ثم", "بين ،2010-2015 ثم", "يوم ،15/3/2020 ثم", "الساعة :10:30 نام").map(::f))
        assertEquals("كان شخصًا هادئًا، ومهلًا؟", f("كان شخص ًا هادئًا ، ومهلًا ؟")); assertEquals("إن كلًّا منا", f("إن لكًّا ًّ منا")); assertEquals("a line of its own stays", "The Long Way", f("The Long Way")); assertEquals("ينتهي ....... 12", f("ينتهي ....... 12"))
    }
    @Test fun chapterHeadings() {
        val list = Chapters.headings(listOf("المحتويات\nالفصل الأول\nالفصل الثاني\nالفصل الثالث", "الفصل الأول\n\nفلورندا والملك\n\nكان يا مكان في قديم الزمان رجل يقرأ كل يوم.", "كلام عادي يذكر الفصل الأول من الكتاب في وسط السطر.", "الفصل الثاني\n\nكلام كثير"))
        assertEquals(listOf(1, 3), list.map { it.page })
    }

    /** Lines as they come out of real books: dots, titles on two lines, a chapter's number after its colon, small titles between. */
    @Test fun theContentsPageGivesTheChapters() {
        val toc = listOf("المحتويات", "الفصل :1 أثر العقل على المادة ........................... 1", "5 عقبات ذهنية قد تحول دون تحقيق الانضباط", "الذاتي .............. 7", "التوجه الزمني ........ 24", "الفصل :2 افهم الدوامة ....... 41",
            "دوامة الكسل ...... 43", "شعور بعدم الارتياح", "51 ..............", "الفصل :3 نعم أم لا؟ ........ 87", "خاتمة ..... 95")
        val e = Contents.entries(toc)
        assertEquals(listOf(1, 7, 24, 41, 43, 51, 87, 95), e.map { it.printed }); assertEquals("5 عقبات ذهنية قد تحول دون تحقيق الانضباط الذاتي", e[1].title); assertEquals("الفصل 1: أثر العقل على المادة", e[0].title)
        // the book's page 1 is the file's page 10
        val pages = List(110) { p -> if (p == 7) toc else listOf("كلام في وسط الصفحة لا يدل على شيء") + if (p >= 9) listOf("${p - 8}") else emptyList() }
        val f = Contents.find(110) { pages[it] }!!; assertEquals(listOf(7), f.pages)
        val ch = Contents.place(f, 110, pages.indices.mapNotNull { p -> if (p == 7) null else Contents.footer(pages[p])?.let { p to it } }.toMap()) { p -> pages[p].map(Contents::norm) }
        assertEquals(listOf("الفصل 1: أثر العقل على المادة" to 9, "الفصل 2: افهم الدوامة" to 49, "الفصل 3: نعم أم لا؟" to 95, "خاتمة" to 103), ch.map { it.title to it.page })
    }

    @Test fun contentsInOtherShapes() {
        // the number first, in Arabic digits; all the numbers and then all the titles; two entries on a line
        assertEquals(listOf(9 to "مقدمة الطبعة الجديدة", 13 to "كلمة تحذيرية", 15 to "الفصل الأول"), Contents.entries(listOf("المحتويات", "٩ مقدمة الطبعة الجديدة", "١٣ | كلمة تحذيرية", "١٥ الفصل الأول")).map { it.printed to it.title })
        assertEquals(listOf(9 to "مقدمة", 13 to "الغد", 15 to "الكأس الأولى"), Contents.entries(listOf("9", "13", "15", "مقدمة", "الغد", "الكأس الأولى")).map { it.printed to it.title })
        assertEquals(listOf(11, 13, 37), Contents.entries(listOf("المقدمة .... 11 الغد ..... 13 الكأس الأولى ..... 37")).map { it.printed })
        // a list of names at the back is not the contents, nor is a page of a story with a year in it
        assertNull(Contents.find(40) { p -> if (p == 38) listOf("فهرس الأعلام", "أحمد 212", "بدر 14", "جمال 90", "حسن 3", "خالد 77", "داود 5") else if (p == 5) listOf("ولد في عام 1934", "ومات في عام 1986", "ثم جاء 3 رجال") else listOf("كلام") })
        // a ruled line read as a digit is put right by the order of the page
        assertEquals(listOf(165, 193, 207), Contents.inOrder(listOf(Contents.Entry("أ", 165), Contents.Entry("ب", 1193), Contents.Entry("ج", 207)), 275).map { it.printed })
        assertEquals(listOf(5, 8, 14), Contents.settle(listOf(listOf(5 to 0.9f), listOf(3 to 0.8f, 8 to 0.7f), listOf(14 to 0.9f))))
    }

    /** Sources, numbered lists and figures are lists too; and converted text holds a paragraph in one line. */
    @Test fun otherListsAreNotTheContents() {
        val toc = listOf("Contents", "Preface ix") + (1..9).map { "Chapter name ${'a' + it} ........ ${it * 18}" }; val figures = listOf("List of Figures") + (1..30).map { "Figure of thing ${'a' + it % 26} ........ ${it * 5}" }
        val sources = (1..24).map { "$it. أحمد أمين، فجر الإسلام، مكتبة النهضة" }; val prose = listOf("كلمة أخرى في هذا الكتاب ".repeat(90) + "سنة 1934 (12)")
        fun book(contents: Boolean) = { p: Int -> if (p == 4 && contents) toc else if (p == 5 && contents) figures else if (p in 190..192) sources else prose }
        val t = System.nanoTime()
        assertEquals("Chapter name b" to 9, Contents.find(200, book(true))!!.entries.let { it.first().title to it.size }); assertNull(Contents.find(200, book(false)))
        assertTrue("slow", System.nanoTime() - t < 3_000_000_000)
    }

    @Test fun aChapterOpensAtItsOwnLine() {
        val texts = listOf("آخر الفصل السابق.\n\nمناجاة القمر\n\nأيها الكوكب المطل من علياء سمائه", "كلام")
        assertEquals(texts[0].indexOf("مناجاة"), Chapters.settle(listOf(com.imjeex.masar.pdf.Chapter("مُناجاة القَمر", 0)), texts).single().offset)
    }

    @Test fun theVoiceRestsWhereTheTextDoes() {
        val p = com.imjeex.masar.audio.Pieces(listOf("الفصل الأول\n\nهل سمعت هذا؟ لم يجبه أحد! ثم مضى.", "", "نهاية"), 0, 0); val all = generateSequence { p.next() }.toList()
        assertEquals(listOf("الفصل الأول.", "هل سمعت هذا؟", "لم يجبه أحد!", "ثم مضى.", "نهاية."), all.map { it.text }); assertTrue(all[0].pause > all[1].pause); assertEquals(listOf(false, false, false, false, true), all.map { it.last }); assertEquals(2, all.last().page)
        // a sentence that goes on, over the page or because it is long, is not closed
        val long = "وكان الرجل يمشي في الطريق الطويل بين البيوت القديمة ".repeat(4) + "ثم وقف، " + "ونظر إلى الكتب التي لم يقرأها بعد ".repeat(4)
        val q = com.imjeex.masar.audio.Pieces(listOf("قال شيئاً. ثم مشى وهو يفكر في", "كل ما مضى.", long), 0, 0); val on = generateSequence { q.next() }.toList()
        assertEquals("ثم مشى وهو يفكر في،", on[1].text); assertTrue(on[1].pause < 100); assertTrue(on[3].text, on[3].text.endsWith("ثم وقف،")); assertTrue(on.last().text.endsWith("بعد."))
    }

    /** The voice passes over the notes at the foot of a page; they are known by their mark, and not by small letters or by a number alone. */
    @Test fun notesAreNotRead() {
        val body = "والقدرة على حفز النفس، وهذه المهارات كما سنرى فيما بعد يمكن تعليمها لأطفالنا(*) لنوفر لهم فرصا أفضل، فنحن نمر اليوم بأوقات تبدو فيها بنية المجتمع وقد أخذت في التفكك بصورة متسارعة"; val note = "رقم يمثل ذكاء الفرد كما تحدده قسمة سنة العقل على عمره الزمني (المراجع)."
        fun cut(t: String) = com.imjeex.masar.audio.Notes.without(t)
        assertEquals("joined to the line before it", "$body ", cut("$body (*) $note")); assertEquals("$body\n\n", cut("$body\n\n(*) $note")); val n = body.replace("(*)", "(1)"); assertEquals("$n\n\n", cut("$n\n\n(1) $note\n\n(2) $note")); val small = body.replace("(*)", "1"); assertEquals("a small figure", "$small\n\n", cut("$small\n\n1- $note"))
        val bare = body.replace("(*)", ""); assertEquals("its mark above was lost", "$bare\n\n", cut("$bare\n\n(*) $note")); for (t in listOf(body, bare, "$bare\n\n1- الأول\n\n2- الثاني $note", "$bare\n\n(1) الأول $note\n\n(2) الثاني $note", "$bare عام 1910\n\n1910 كان عاما طويلا $note", "", "(*) $note")) assertEquals("nothing is taken from it", t, cut(t))
    }
    /** Every line here was given to the app's own voice, and it said the first form wrongly: the star as a word, "ق.م" as a name, "(1)" as "one". */
    @Test fun theVoiceIsGivenWordsOnly() {
        fun say(t: String, page: String = t) = com.imjeex.masar.audio.Spoken.of(t, page)
        listOf("في الصباح ، وبعد أن أكمل ، خرج ." to "في الصباح، وبعد أن أكمل، خرج.", "سنة 300 ق.م وسنة 1250 هـ" to "سنة 300 قبل الميلاد وسنة 1250 هجرية", "عام 1990م، ثم" to "عام 1990 ميلادية، ثم", "بين ١٩٣٩ - ١٩٤٥ وقع" to "بين ١٩٣٩-١٩٤٥ وقع",
            "النقطة ■ الثانية ◆ هنا • ثم" to "النقطة الثانية هنا ثم", "الكـــتاب مفيـــد" to "الكتاب مفيد", "هذا\\ أمر | غريب _ جدا / نعم" to "هذا أمر غريب جدا نعم", "ص.ب 1234" to "صندوق بريد 1234", "انظر ص 45" to "انظر صفحة 45", "وهكذا، إلخ" to "وهكذا، إلى آخره",
            "قال النبي ﷺ خيرا" to "قال النبي صلى الله عليه وسلم خيرا", "ﻻ يعرف" to "لا يعرف", "بلغت %25 منها" to "بلغت 25% منها", "لماذا؟! حقا!!!" to "لماذا؟ حقا!", "هل فهمت? نعم, فهمت" to "هل فهمت؟ نعم، فهمت", "القرن ال19 كان" to "القرن الـ19 كان", "الكاتب2 يقول" to "الكاتب يقول", "الذكاء(*) مهم [12]" to "الذكاء مهم",
            "كلمة inter- national هنا" to "كلمة international هنا", "صباحاQ وبعد" to "صباحا وبعد", "الذكاء IQ مهم" to "الذكاء IQ مهم", "دفع 1,500 ريال و 2.5 دولار" to "دفع 1,500 ريال و 2.5 دولار", "التاريخ 15/3/2001 هنا" to "التاريخ 15/3/2001 هنا").forEach { (from, to) -> assertEquals(from, to, say(from)) }
        assertEquals("a note's number is silent", "إن العلم نور عظيم", say("إن العلم (1) نور عظيم", "إن العلم (1) نور عظيم\n(1) هامش المترجم")); assertEquals("a quantity is said", "شارك (12) رجلا هنا", say("شارك (12) رجلا هنا"))
        val p = com.imjeex.masar.audio.Pieces(listOf("قال د. أحمد هذا. ثم مضى.\n\n* * *\n\n1"), 0, 0); val all = generateSequence { p.next() }.toList(); assertEquals(listOf("قال د. أحمد هذا.", "ثم مضى."), all.take(2).map { it.text }); assertEquals("the place on the page is that of the page's own words", 0 to 16, all[0].start to all[0].end)
    }

    /** From his book: a letter lost, a ruled line read as 1, a hamza left out. A number that says something else stays. */
    @Test fun chapterNumbersAreSpelledRight() {
        assertEquals(listOf("كلمة تحذيرية", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الفصل الرابع", "الفصل الخامس", "الفصل الحادي عشر"),
            Chapters.spelled(listOf("كلمة تحذيرية", "الفصل الاول", "الفصل الا ني", "الفصل خخ", "1 الفصل الرابع", "الفصل الخامس", "الفصل الحادى عشر")))
        for (right in listOf("الفصل الأخير", "القسم العملي", "الفصل 3: كلام", "الفصل الثاني: ثاني اثنين", "الجزء الأول", "الباب الحادي والعشرون", "الفصل الثاني عمر بن الخطاب", "الفصل الثالث عصر الخلفاء", "الفصل الرابع عشق", "القسم الثانوي", "الفصل السابق")) assertEquals(right, Chapters.spelled(listOf(right)).single())
    }

    @Test fun chaptersWithoutNamesTellWhatTheyAreAbout() {
        val body = "كلام طويل ".repeat(60); val texts = MutableList(60) { body }; fun ch(t: String, p: Int) = com.imjeex.masar.pdf.Chapter(t, p)
        texts[3] = "المحتويات\nالفصل الأول\nالفصل الثاني\nالفصل الثالث"; texts[8] = "الفصل الأول\n\nأبين فيه ما أعنيه بهذا الكتاب.\n\nقراءة العقل!؟\n\n$body"; texts[24] = "الفصل الثاني\n\nنبحث فيه ركوب\nالدراجات.\n\nالعلاقة\n\n$body"; texts[40] = ""
        // the printed contents was a few pages off: the title on top of a page near by decides
        val list = Chapters.settle(Chapters.onTheirPages(listOf(ch("مقدمة", 4), ch("الفصل الأول", 8), ch("الفصل الثاني", 20), ch("الفصل الثالث", 40)), texts), texts)
        assertEquals(listOf(4, 8, 24, 40), list.map { it.page }); assertEquals(listOf("", "أبين فيه ما أعنيه بهذا الكتاب.", "نبحث فيه ركوب الدراجات.", ""), list.map { it.about })
        // a title on two lines, and whole on top of the pages after it: the chapter stays
        val two = MutableList(12) { body }; two[4] = "الفصل الثاني\nنشأة الدولة العثمانية\n\n$body"; two[6] = "الفصل الثاني نشأة الدولة العثمانية\n\n$body"
        assertEquals(4, Chapters.onTheirPages(listOf(ch("الفصل الثاني نشأة الدولة العثمانية", 4)), two).single().page)
        // a novel that begins one chapter with a short line has no such sentences
        assertTrue(Chapters.about(listOf(ch("الفصل الأول", 0), ch("الفصل الثاني", 1), ch("الفصل الثالث", 2)), listOf("الفصل الأول\n\nوداعاً يا صديقي القديم.\n\n$body", "الفصل الثاني\n\n$body", "الفصل الثالث\n\n$body")).all { it.about.isEmpty() })
    }

    /** What a program left in a book's list is no name: the page is kept, and its own title is taken. */
    @Test fun namesOfFilesAreNoChapterNames() {
        listOf("Chapter-11.xhtml", "/p>", "</p>", "<h1></h1>", "text/part0007_split_001.html", "index_split_004", "&nbsp;", "OEBPS/Text/ch01.xhtml#id3", "cover.jpg").forEach { assertEquals(it, "", Chapters.name(it)) }
        assertEquals("متعة الملاحظة", Chapters.name("<b>متعة الملاحظة</b>")); assertEquals("قِفْ", Chapters.name("قِفْ")); assertEquals("Part 2: The Road", Chapters.name("Part 2: The Road")); assertEquals("مقطوعة (٤دقائق و ٣٣ ثانية)", Chapters.name("مقطوعة (٤دقائق و ٣٣ ثانية)"))
        val body = "كلام طويل ".repeat(20); assertEquals("انظر كمؤرخ", Chapters.titleOn("انظر كمؤرخ\n\n$body")); assertEquals("", Chapters.titleOn(body)); assertEquals("", Chapters.titleOn("")); assertEquals("a line that goes on is no title", "", Chapters.titleOn("كان يوماً طويلاً،\n$body"))
    }

    @Test fun chaptersThatAreOnlyNumbers() {
        assertEquals(listOf(false, false, false, false, true, true, true), listOf("11111222333", "www.alexandra.com", "alexandra.com", "part.pdf", "12", "البداية", "Chapter 2: ASP.NET Basics").map(Chapters::named))
        assertEquals(listOf("الفصل 1" to 5, "الفصل 2" to 17), Chapters.numbered(List(60) { p -> if (p % 12 == 5) "${p / 12 + 1}" else "كلام" }, false).take(2).map { it.title to it.page })
        assertTrue("page numbers are no chapters", Chapters.numbered(List(60) { "${it + 1}" }, false).isEmpty())
    }

    // ---------- words from where their letters stand
    /** The letters of a page as a file gives them, with their boxes: made from a text of our own by a browser ("turned") and by an office program ("stretched"). */
    private fun glyphs(name: String): List<List<com.imjeex.masar.pdf.Glyph>> = java.io.DataInputStream(java.util.zip.GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("$name.bin.gz")!!).buffered()).use { d ->
        List(d.readInt()) { val n = d.readInt(); val text = CharArray(d.readInt()) { d.readUnsignedShort().toChar() }; List(n) { i -> val l = d.readFloat(); val a = d.readFloat(); val r = d.readFloat(); val b = d.readFloat(); com.imjeex.masar.pdf.Glyph(text[i], minOf(l, r), maxOf(l, r), minOf(a, b), maxOf(a, b)) } }
    }
    private val truth get() = javaClass.classLoader!!.getResource("truth.txt")!!.readText().split("\n\n")
    private fun page(l: List<com.imjeex.masar.pdf.PlacedText.Row>) = com.imjeex.masar.pdf.TextLayer.pageText(l.map { com.imjeex.masar.pdf.TextLayer.Line(it.text, it.left, it.right, it.y, it.rtl, it.size) }, emptySet(), indents = true)
    @Test fun wordsAreReadFromWhereTheirLettersStand() = listOf("turned", "stretched", "dots", "office").forEach { name ->
        val raw = glyphs(name)[0]; val file = raw.joinToString("") { it.c.toString() }; val got = page(com.imjeex.masar.pdf.PlacedText.rows(raw))
        assertTrue("the file itself has them wrong", com.imjeex.masar.pdf.PlacedText.broken(listOf(file)) > .05); assertEquals(name, truth.take(3), got.split("\n\n").take(3)); assertTrue(com.imjeex.masar.pdf.PlacedText.broken(listOf(got)) < .01)
    }
    /** A page laid out here: each word's letters side by side, two that join drawn as one shape that is cut in two halves, a tanween over its letter. */
    private fun laid(text: String, across: Boolean, turned: Boolean, wide: Float = 4f): List<com.imjeex.masar.pdf.Glyph> {
        val out = ArrayList<com.imjeex.masar.pdf.Glyph>(); val joins = setOf("في", "لم", "ير", "بر", "لح", "ما", "ين", "مح", "نج"); var y = 700f
        for (line in text.split("\n")) { var x = 500f; val shapes = ArrayList<List<com.imjeex.masar.pdf.Glyph>>()
            for (w in line.split(" ")) { var i = 0; fun box(c: Char, l: Float, r: Float, lo: Float = 0f, hi: Float = 10f) = com.imjeex.masar.pdf.Glyph(c, l, r, y + lo, y + hi)
                while (i < w.length) { val two = w.substring(i, minOf(i + 2, w.length))
                    if (two in joins) { val h = listOf(box(two[if (turned) 1 else 0], x - 8, x - 4), box(two[if (turned) 0 else 1], x - 4, x)); shapes.add(h); x -= 8; i += 2 }
                    else if (two.length == 2 && two[1] in "\u064B\u064C\u064D") { val at = if (two[1] == '\u064D') -4f else 11f; shapes.add(listOf(box(two[0], x - 4.5f, x - 3, at, at + 3), box(two[1], x - 3, x - 1.5f, at, at + 3))); x -= 6; i += 2 }
                    else { shapes.add(listOf(box(w[i], x - 6, x))); x -= 6.1f; i++ } }
                shapes.add(listOf(com.imjeex.masar.pdf.Glyph(' ', x, x, y, y))); x -= wide }
            (if (across) shapes.reversed() else shapes).forEach { out.addAll(it) }; out.add(com.imjeex.masar.pdf.Glyph('\n', 0f, 0f, 0f, 0f)); y -= 20 }
        return out
    }
    /** The programs that make books differ in the order they give, and one book has them both ways: the words tell. */
    @Test fun lettersDrawnAsOneAreReadInTheirOrder() {
        val text = "بدأت الحكاية في المعرض الكبير\nوكان الجميع في انتظار الخبر\nلم يكن المجال كبيرًا ولكن المحبين كثير\nخير جليس في الزمان كتاب"
        for (across in listOf(true, false)) for (turned in listOf(true, false)) { val raw = laid(text, across, turned)
            assertEquals("$across $turned", text, com.imjeex.masar.pdf.PlacedText.rows(raw, com.imjeex.masar.pdf.PlacedText.habit(listOf(raw))).joinToString("\n") { it.text }) }
    }
    /** An old font keeps «،» under Q, «لم» under H and «ين» under a code for nothing: the book's own words tell which is which. */
    @Test fun lettersHiddenUnderOtherCodesAreRead() {
        val text = ("لم يكن الرجل حزينا، ولم يكن سعيدا، ثم جلس، وقرأ كلمة من الكتاب، ثم نام حين غاب النور\nوفي المدينة رجل مسكين، يسأل أين الطريق، ومن أين يأتي الناس، وبين يديه ثمن ثمين، ودين قديم\n" +
            "كان المجلس كبيرا، والعالم واسعا، والسلم طويلا، والقلم جميلا، والمعلم حاضرا، والحلم بعيدا\nوقال المسلمون إن العلم نور، وإن الظلم ظلام، وإن الألم يمضي، وإن الدين يسر، بين حين وحين").split("\n").let { it + it + it }.joinToString("\n")
        val coded = text.replace("،", "Q").replace("لم", "H").replace(Regex("ين(?=Q|\\s|$)"), "\u0080") + "\nاختبار IQ معروف «الكتاب» و \"القلم\" هنا"
        val page = laid(coded, false, false).map { if (it.c == 'Q') com.imjeex.masar.pdf.Glyph(it.c, it.l + 3, it.r, it.bot, it.bot + 3) else it }.toMutableList()
        page.indexOfFirst { it.c == 'I' }.let { i -> val a = page[i]; val b = page[i + 1]; page[i] = com.imjeex.masar.pdf.Glyph(a.c, b.l, b.r, a.bot, a.top); page[i + 1] = com.imjeex.masar.pdf.Glyph(b.c, a.l, a.r, b.bot, b.top) }      // Latin runs from left to right
        val d = com.imjeex.masar.pdf.Decipher; assertTrue(d.needed(listOf(page))); val codes = d.learn(listOf(page)); assertEquals(mapOf('Q' to "،", 'H' to "لم", '\u0080' to "ين"), codes)
        assertEquals(text + "\nاختبار IQ معروف «الكتاب» و \"القلم\" هنا", com.imjeex.masar.pdf.PlacedText.rows(d.read(page, codes)).joinToString("\n") { it.text })
        val plain = laid(text + "\nاختبار IQ معروف «الكتاب» و \"القلم\" هنا", false, false); assertFalse("a book with nothing hidden is left alone", d.needed(listOf(plain)))
        // a whole book whose letters were taken for Latin ones
        val latin = String(text.repeat(2).toByteArray(java.nio.charset.Charset.forName("windows-1256")), Charsets.ISO_8859_1); val all = d.learn(listOf(laid(latin, false, false))); assertEquals("ا", all['\u00C7'])
    }
    /** A note beside the text is not read into its lines, a bracket faces what it holds in the whole book, and an Arabic question has an Arabic mark. */
    @Test fun whatStandsBesideTheTextIsReadByItself() {
        val body = laid("كان الرجل يقرأ في الكتاب كل يوم\nوكان الولد يلعب في البيت مع أخيه\nثم جاء الليل ونام الجميع في هدوء", false, false); val left = body.filter { it.r > it.l }.minOf { it.l }
        val note = laid("الصبر جميل\nوالجهل ظلام\nفاقرأ كثيرا", false, false).map { com.imjeex.masar.pdf.Glyph(it.c, it.l - 500 + left - 10, it.r - 500 + left - 10, it.bot + 3, it.top + 3) }
        assertEquals(listOf("كان الرجل يقرأ في الكتاب كل يوم", "وكان الولد يلعب في البيت مع أخيه", "ثم جاء الليل ونام الجميع في هدوء", "الصبر جميل", "والجهل ظلام", "فاقرأ كثيرا"), com.imjeex.masar.pdf.PlacedText.rows(body + note).map { it.text })
        assertEquals("هل جاء الرجل؟ نعم، جاء", com.imjeex.masar.pdf.PlacedText.rows(laid("هل جاء الرجل? نعم, جاء", false, false)).single().text)
    }
    /** The name of a chapter that stands at the top of its pages is no part of their text; where it is the title it stays. */
    @Test fun theNameAtTheTopOfAPageIsNotItsText() {
        val t = com.imjeex.masar.pdf.TextLayer; val first = List(40) { if (it in 10..18 && it % 2 == 0) "حديث المساء" else "سطر رقم $it من الكتاب" }; assertEquals(setOf("حديث المساء"), t.findHeaders(first))
        fun l(s: String, y: Float, size: Float) = com.imjeex.masar.pdf.TextLayer.Line(s, 0f, 300f, y, true, size)
        val small = mapOf("حديث المساء" to 6f)
        assertEquals("وكان اليوم هادئا", t.pageText(listOf(l("حديث المساء", 500f, 6f), l("وكان اليوم هادئا", 480f, 9f)), small.keys, sizes = small)); assertTrue(t.pageText(listOf(l("حديث المساء", 500f, 14f), l("وكان اليوم هادئا", 480f, 9f)), small.keys, sizes = small).startsWith("حديث المساء"))
    }
    @Test fun aNameThatIsNoWordIsLeftAsItStands() = assertEquals("قال كاتشادوريان إن بريلينجر هنا", com.imjeex.masar.pdf.PlacedText.rows(laid("قال كاتشادوريان إن بريلينجر هنا", false, false)).single().text)
    @Test fun theWordsOfArabicAreKnown() {
        val l = com.imjeex.masar.pdf.Lexicon; listOf("في", "الحكاية", "المعرض", "وبالكتاب", "كتابها", "مبكرًا").forEach { assertTrue(it, l.known(it)) }; listOf("املعرض", "هبذه", "ريبكلل", "اهلادي", "ة").forEach { assertFalse(it, l.known(it)) }
        assertTrue(l.better(listOf("كان في المعرض"), listOf("كان يف املعرض")))
    }
    @Test fun aLabelThatSlippedIsTakenOff() {
        val c = "BT\n/Span<</ActualText <FEFF0641> >> BDC\n/F4 20 Tf\n<0133> Tj\nEMC\n/Span<</ActualText (a\\)b) >> BDC\n<148E> Tj\nEMC\nET"; val plain = "BT\n/Span BMC\n/F4 20 Tf\n<0133> Tj\nEMC\n/Span BMC\n<148E> Tj\nEMC\nET"
        assertEquals(plain, String(com.imjeex.masar.pdf.PlainCopy.strip(c.toByteArray())!!)); assertNull(com.imjeex.masar.pdf.PlainCopy.strip(plain.toByteArray()))
        val z = java.io.ByteArrayOutputStream().also { o -> java.util.zip.DeflaterOutputStream(o).use { it.write(c.toByteArray()) } }.toByteArray(); val from = java.io.File.createTempFile("from", ".pdf"); val to = java.io.File.createTempFile("into", ".pdf")
        from.writeBytes("%PDF-1.4\n4 0 obj\n<</Filter /FlateDecode /Length ${z.size}>> stream\n".toByteArray() + z + "\nendstream\nendobj\n%%EOF".toByteArray()); assertTrue(com.imjeex.masar.pdf.PlainCopy.make(from, to)); assertEquals("nothing in the file moves", from.length(), to.length())
        val b = to.readBytes(); val at = String(b, Charsets.ISO_8859_1).indexOf("stream\n") + 7; assertEquals(plain, String(java.util.zip.InflaterInputStream(b.inputStream(at, b.size - at)).readBytes())); from.delete(); to.delete()
    }
    @Test fun theVoiceAndTheMarkerKnowTheirPlaceOnThePage() {
        fun at(x: Float, y: Float) = com.imjeex.masar.pdf.Spot(x, y, x + .1f, y + .04f)
        val text = "كان الضوء خافتا.\n\nثم غاب"; val map = com.imjeex.masar.pdf.PageMap(text, listOf(Triple("كان", 0, at(.8f, .1f)), Triple("الضوء", 0, at(.6f, .1f)), Triple("خافتا.", 0, at(.4f, .1f)), Triple("ثم", 1, at(.8f, .2f)), Triple("غاب", 1, at(.6f, .2f)), Triple("7", 2, at(.5f, .9f))))
        val s = map.spots(0, text.length); assertEquals("a piece for each line", 2, s.size); assertEquals(.4f, s[0].left, 1e-4f); assertEquals(.9f, s[0].right, 1e-4f)
        assertEquals("the stroke is whole words", "الضوء خافتا.", map.stroke(.65f, .11f, .45f, .13f)!!.let { text.substring(it) }); assertEquals("and goes down with the finger", "خافتا.\n\nثم", map.stroke(.45f, .11f, .85f, .21f)!!.let { text.substring(it) }); assertEquals(text.indexOf("غاب"), map.at(.65f, .22f)); assertEquals(-1, map.at(.05f, .5f))
    }
}
