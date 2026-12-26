package com.imjeex.masar.reader

import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imjeex.masar.app
import com.imjeex.masar.audio.Ambient
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.Fonts
import com.imjeex.masar.data.Highlight
import com.imjeex.masar.data.Shelves
import com.imjeex.masar.data.Word
import com.imjeex.masar.data.Ids
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A place in the book: a page of the original, and a letter in that page's text. It means the same with any font. */
private data class Place(val page: Int, val offset: Int)

/** The look the screens were cut for. A page is always drawn with the look, and the text, it was cut with. */
private data class Look(val font: String, val size: Float, val spacing: Float, val width: Int, val height: Int)
private class Cut(val texts: List<String>, val look: Look, val face: Typeface, val chunks: List<Chunk>)

/** What the reader has open on the page. It outlives a new cut of the book (another font, new text). */
private class Desk {
    var controls by mutableStateOf(true)
    var marker by mutableStateOf(false)        // a finger over a line highlights it
    var nailing by mutableStateOf(false)       // the next touch drops the nail
    var open by mutableStateOf<Open?>(null)
    var editing by mutableStateOf<Highlight?>(null)
    var noting by mutableStateOf<Highlight?>(null)      // a note being written on words not highlighted yet
    var newWord by mutableStateOf<Word?>(null)
    /** Opened to look at a highlight or a chapter: the place he had read to stays his place until he turns a page here. */
    var moved by mutableStateOf(true)
    /** What he pressed on the original pages, to be done here. */
    var wish: Nav.Wish? = null
}

private enum class Open { CHAPTERS, DISPLAY, SOUNDS, SEARCH, JUMP, MORE, TOOLS }

@Composable
fun TextReader(s: Screen.Text, all: Shelves, nav: Nav, today: Long, tell: Say) {
    val ctx = LocalContext.current; val app = ctx.app; val lib = app.library
    val book = all.book(s.id)
    if (book == null) { if (all.ready) LaunchedEffect(Unit) { nav.back() }; return }
    val p = all.prefs
    LaunchedEffect(Unit) { app.shelve { opened(s.id, today) } }
    val density = LocalDensity.current

    var version by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf(if (s.offset < 0) Place(book.lastPage, book.lastOffset) else Place(s.page, s.offset)) }
    var texts by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(version, book.text) { texts = lib.texts(s.id) }

    val desk = remember { Desk().apply { moved = s.offset < 0 || !book.started; wish = nav.wish; nav.wish = null } }
    // once he has read on here, coming back from another screen means the place read last, not the one it was opened at
    LaunchedEffect(desk.moved) { val i = nav.stack.indexOf(s); if (desk.moved && i >= 0 && s.offset >= 0) nav.stack[i] = s.copy(offset = -1) }
    KeepScreenOn(place.page, Voice.state.collectAsState().value?.playing != true)
    ReaderAudio(s.id)
    val pageColor = Color(p.pageColor); val ink = Color(p.textColor)

    BoxWithConstraints(Modifier.fillMaxSize().background(pageColor).testTag("reader")) {
        val padH = with(density) { 26.dp.roundToPx() }
        val padTop = WindowInsets.statusBars.getTop(density) + with(density) { 52.dp.roundToPx() }
        val padBottom = WindowInsets.navigationBars.getBottom(density) + with(density) { 44.dp.roundToPx() }
        val look = Look(p.font, p.fontSize, p.spacing, with(density) { maxWidth.roundToPx() } - 2 * padH, with(density) { maxHeight.roundToPx() } - padTop - padBottom - 8)
        val cut by produceState<Cut?>(null, texts, look) {
            val tx = texts ?: return@produceState
            val face = Fonts.get(ctx, look.font)
            val chunks = cutBook(tx, {
                TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, look.size, ctx.resources.displayMetrics) }
            }, look.width, look.height, look.spacing)
            value = Cut(tx, look, face, chunks)
        }
        val now = cut
        if (now == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = ink.copy(alpha = 0.5f))
        else key(now) { Pages(book, all, now, nav, desk, place, { place = it }, padH, padTop, padBottom, { version++ }, today, tell) }
        // outside the pages: a new font makes the pages anew, and the panel that chose it must not move
        LookOverPage(desk.open == Open.DISPLAY, p) { desk.open = null }
    }
    VoiceProblem()
}

@Composable
private fun BoxWithConstraintsScope.Pages(book: Book, all: Shelves, cut: Cut, nav: Nav, desk: Desk, place: Place, onPlace: (Place) -> Unit, padH: Int, padTop: Int, padBottom: Int, onTextChanged: () -> Unit, today: Long, tell: Say) {
    fun say(text: String) = tell(text, null) {}
    val ctx = LocalContext.current; val app = ctx.app; val lib = app.library
    val scope = rememberCoroutineScope()
    val p = all.prefs; val list = cut.chunks
    val live by rememberUpdatedState(all)
    val here by rememberUpdatedState(place)
    val clock = rememberReadingClock(book.id)
    val pager = remember { PagerState(currentPage = list.at(place.page, place.offset)) { list.size } }
    val curl = remember { CurlState() }
    val pageColor = Color(p.pageColor); val ink = Color(p.textColor)

    var controls by desk::controls; var marker by desk::marker; var nailing by desk::nailing
    var open by desk::open; var editing by desk::editing; var newWord by desk::newWord
    var slide by remember { mutableStateOf<Int?>(null) }
    val speaking by Voice.state.collectAsState()
    val sound by Ambient.playing.collectAsState()
    val chapters = rememberChapters(book)

    val cur = list[(slide ?: pager.currentPage).coerceIn(0, list.lastIndex)]
    val nailHere = book.nail?.let { it.inText && cur.holds(it.page, it.offset) } == true
    fun goTo(page: Int, offset: Int) { scope.launch { pager.scrollToPage(list.at(page, offset)) } }
    /** Far from where he reads: the way back is offered with it. */
    fun leap(page: Int, offset: Int) { val from = here; goTo(page, offset); if (page != from.page) tell("رحت لصفحة ${page + 1}", "ارجع") { goTo(from.page, from.offset) } }

    // ---------- where the reader is
    fun save() { if (!desk.moved) return; val at = here; app.shelve { dao.setPlace(book.id, com.imjeex.masar.logic.Clock.now(), at.page, at.offset, cut.texts.getOrElse(at.page) { "" }.drop(at.offset).take(90).replace('\n', ' ')) } }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { i ->
            val c = list[i.coerceIn(0, list.lastIndex)]
            clock.onPage(c.page)
            // a font change shows the same words on another screen: the place itself has not moved
            if (!c.holds(here.page, here.offset)) { desk.moved = true; onPlace(Place(c.page, c.start)) }
        }
    }
    LaunchedEffect(place) { delay(400); save() }           // a moment later, so writing never lands in the middle of a turn
    // closed: saved now. When the phone ends the app behind the screen, the voice may have read on since: its place stands.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && Voice.state.value == null) save() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) save() }
    }

    // ---------- the page follows the voice, also after the screen was off
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(speaking?.page, speaking?.start, speaking == null) {
        val v = speaking
        if (v == null) {
            if (heard) lib.dao.book(book.id)?.let { b -> if (b.lastPage != list[pager.currentPage].page) pager.scrollToPage(list.at(b.lastPage, b.lastOffset)) }
            heard = false
        } else if (v.bookId == book.id && v.end > v.start) {
            heard = true
            val i = list.at(v.page, v.start)
            if (i != pager.currentPage) pager.scrollToPage(i)
        }
    }

    /** Reads aloud from the page he is on: from the sentence the voice rested at when that is on it, else from its top. */
    fun listen() {
        val v = Voice.state.value
        if (v?.playing == true) Voice.pause() else if (v != null && v.bookId == book.id && v.page == cur.page && v.start < cur.end && v.end > cur.start) Voice.resume() else Voice.start(ctx, book.id, cur.page, cur.start)
    }
    LaunchedEffect(Unit) { val w = desk.wish; desk.wish = null; when (w) { Nav.Wish.MARK -> marker = true; Nav.Wish.LOOK -> open = Open.DISPLAY; null -> {} } }

    fun touch() { if (open == Open.DISPLAY) open = null else controls = !controls }
    fun setNail(page: Int, offset: Int) { nailing = false; app.shelve { nailText(book.id, page, offset, cut.texts[page].drop(offset).take(24)) }; say("ثبّت المسمار هنا") }
    fun pullNail() { val was = live.book(book.id)?.nail; app.shelve { setNail(book.id, null) }; tell("شلت المسمار", "تراجع") { app.shelve { setNail(book.id, was) } } }
    fun onSelection(c: Chunk, from: Int, to: Int, a: SelAction) {
        val text = cut.texts[c.page]; val st = (from + c.start).coerceIn(0, text.length); val en = (to + c.start).coerceIn(st, text.length)
        when (a) {
            SelAction.Mark -> app.shelve { highlight(book.id, c.page, st, en, words = text.substring(st, en)) }
            SelAction.Pin -> setNail(c.page, st)
            SelAction.Unpin -> pullNail()
            SelAction.DeleteHighlight -> { val hit = live.highlights.filter { it.bookId == book.id && it.page == c.page && it.start < maxOf(en, st + 1) && it.end > st }; app.shelve { hit.forEach { dao.deleteHighlight(it.id) } }; tell("انحذف التظليل", "تراجع") { app.shelve { dao.putHighlights(hit) } } }
            SelAction.Note -> if (en > st) {
                val had = live.highlights.firstOrNull { it.bookId == book.id && it.page == c.page && it.start < en && it.end > st }
                if (had != null) editing = had else desk.noting = Highlight(Ids.next(), book.id, c.page, st, en, text.substring(st, en))
            }
            SelAction.Vocab -> newWord = Word(Ids.next(), book.id, text.substring(st, en).trim(), sentenceAround(text, st, en), "", c.page)
        }
    }

    // ---------- the pages
    val ltr = book.language == "en"
    CompositionLocalProvider(LocalLayoutDirection provides if (ltr) LayoutDirection.Ltr else LayoutDirection.Rtl) {
        HorizontalPager(pager, Modifier.fillMaxSize().testTag("text_pager").curlGesture(curl, pager, list.size, ltr, p.fold && !marker && !nailing, scope),
            beyondViewportPageCount = 1, userScrollEnabled = !marker && !nailing && !p.fold) { i ->
            val c = list[i]
            val full = cut.texts[c.page]; val text = full.substring(c.start, c.end)
            fun marks() = live.highlights.filter { it.bookId == book.id && it.page == c.page && it.end > c.start && it.start < c.end }.map { it.copy(start = it.start - c.start, end = it.end - c.start) }
            fun nail() = live.book(book.id)?.nail?.takeIf { it.inText && it.page == c.page && it.offset >= c.start && (it.offset < c.end || c.end == full.length) }?.let { it.offset - c.start } ?: -1
            Box((if (p.fold) Modifier.curlPage(i, curl, pager, !ltr, ltr, pageColor) else Modifier).fillMaxSize().background(pageColor)) {
                if (text.isBlank()) {
                    // a picture page answers a touch as well: the nail drops on it when it is being placed
                    Box(Modifier.fillMaxSize().pointerInput(nailing) { detectTapGestures { if (nailing) setNail(c.page, 0) else touch() } })
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("هذي الصفحة ما فيها كلام", style = t.bodyLarge, color = ink.copy(alpha = 0.6f))
                        TextButton({ nav.go(Screen.Pdf(book.id, c.page)) }, Modifier.testTag("show_page_image")) { Text("اعرض الصفحة الأصلية", style = t.titleMedium, color = ink) }
                    }
                    if (nail() >= 0) Box(Modifier.align(Alignment.TopStart).padding(top = 72.dp).size(20.dp, 6.dp).background(Color(PageTextView.NAIL)))
                } else AndroidView({ PageTextView(it) }, Modifier.fillMaxSize().testTag("page_text_$i")) { v ->
                    v.setPadding(padH, padTop, padH, padBottom)
                    v.markerMode = marker && !nailing; v.pinMode = nailing
                    v.hasPin = live.book(book.id)?.nail != null
                    v.highlightsNow = ::marks
                    v.onPinAt = { off -> setNail(c.page, off + c.start) }
                    v.onSelection = { a, b, act -> onSelection(c, a, b, act) }
                    v.onTapAt = { off ->
                        val h = live.highlights.firstOrNull { it.bookId == book.id && it.page == c.page && off + c.start in it.start until it.end }
                        if (open == Open.DISPLAY) open = null else if (h != null) editing = h else if (!marker) controls = !controls
                    }
                    v.show(text, marks(), nail(), cut.face, cut.look.size, cut.look.spacing, p.textColor, p.justify, c.end in 1 until full.length && full[c.end - 1] != '\n', cut.look.width)
                    v.spoken = speaking?.takeIf { it.bookId == book.id && it.page == c.page && it.end > c.start && it.start < c.end }?.let { (it.start - c.start).coerceAtLeast(0) until (it.end - c.start).coerceAtMost(text.length) }
                }
                Text("${c.page + 1}", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp), style = t.bodySmall, color = ink.copy(alpha = 0.75f))
            }
        }
    }
    if (p.fold) Box(Modifier.fillMaxSize().bookEdges())
    BrightnessEdge()

    // ---------- the tools
    val hidden = p.hiddenTools
    val quiet = controls && !marker && !nailing && open != Open.DISPLAY
    SystemIcons((if (quiet) c.background else pageColor).luminance() < 0.4f)
    val at = chapters?.let { Chapters.current(it, cur.page, (cur.end - 1).coerceAtLeast(cur.start)) } ?: -1
    ReaderTop(quiet, book.title, chapters?.getOrNull(at)?.title, { nav.back() }) {
        if ("mode" !in hidden) ToolIcon(Icons.Image, "الصفحة الأصلية", false, "to_pdf") { app.shelve { prefs { it.copy(asPages = true) } }; nav.replace(Screen.Pdf(book.id, cur.page)) }
        if ("pin" !in hidden) ToolIcon(if (nailHere) Icons.PinOff else Icons.Pin, if (nailHere) "شيل المسمار" else "ثبّت المسمار", false, "pin_btn") { if (nailHere) pullNail() else nailing = true }
        if ("marker" !in hidden) ToolIcon(Icons.Highlighter, "قلم التظليل", false, "marker_btn") { marker = true }
        ToolIcon(Icons.EllipsisVertical, "المزيد", false, "reader_more") { open = Open.MORE }
    }
    ReaderBottom(quiet, cur.page, book.pages, slide ?: pager.currentPage, list.size, !ltr, { slide = it }, { slide?.let { i -> list[i.coerceIn(0, list.lastIndex)].let { x -> leap(x.page, x.start) }; slide = null } }, above = { ListenBar(p, chapters.orEmpty(), ::listen); if (cur.page >= book.pages - 1) FinishedIt(book, today, ::say) }) {
        if ("chapters" !in hidden) Tool(Icons.List, "الفصول", "tool_btn_chapters") { open = Open.CHAPTERS }
        if ("font" !in hidden) Tool(Icons.Palette, "العرض", "font_btn") { open = Open.DISPLAY }
        if ("listen" !in hidden) Tool(Icons.Headphones, "استماع", "tool_btn_listen", speaking?.playing == true) { listen() }
        if ("sounds" !in hidden) Tool(Icons.AudioLines, "أصوات", "tool_btn_sounds", sound != null) { open = Open.SOUNDS }
        if ("search" !in hidden) Tool(Icons.Search, "بحث", "search_btn") { open = Open.SEARCH }
    }
    ModeHint(if (nailing) "المس السطر اللي وقفت عنده" else null, "إلغاء", "nail_cancel") { nailing = false }
    ModeHint(if (marker) "مرّر إصبعك على السطر عشان تظلّله" else null, "خلصت", "marker_done") { marker = false }

    val close = { open = null }
    when (open) {
        Open.CHAPTERS -> ChaptersSheet(book, chapters, cur.page, (cur.end - 1).coerceAtLeast(cur.start), close) { ch -> close(); leap(ch.page, ch.offset) }
        Open.SOUNDS -> SoundsSheet(p, close)
        Open.SEARCH -> SearchSheet(book.id, cut.texts, close, { page, off -> close(); leap(page, off) }, onTextChanged)
        Open.JUMP -> JumpDialog(book.pages, close) { page -> close(); leap(page, 0) }
        Open.TOOLS -> ToolsSheet(p, close)
        Open.MORE -> Sheet(close, "more_sheet", book.title) { Column {
            book.nail?.let { n ->
                ActionRow(Icons.Pin, "روح للمسمار", Modifier.testTag("goto_pin"), sub = "صفحة ${n.page + 1}") { close(); leap(n.page, if (n.inText) n.offset else 0) }
                ActionRow(Icons.PinOff, "شيل المسمار", Modifier.testTag("remove_pin")) { close(); pullNail() }
            }
            if ("jump" !in hidden) ActionRow(Icons.Hash, "روح لصفحة", Modifier.testTag("jump_btn")) { open = Open.JUMP }
            if ("highlights" !in hidden) ActionRow(Icons.Highlighter, "محفوظات الكتاب", Modifier.testTag("to_marks")) { close(); nav.go(Screen.Kept(book.id)) }
            ActionRow(Icons.BookOpen, "صفحة الكتاب", Modifier.testTag("to_book")) { close(); nav.go(Screen.BookPage(book.id)) }
            ActionRow(Icons.Settings, "رتّب أزرار القارئ", Modifier.testTag("to_tools")) { open = Open.TOOLS }
        } }
        Open.DISPLAY, null -> Unit
    }
    editing?.let { h -> MarkSheet(h, { editing = null }, tell) }
    desk.noting?.let { h -> MarkSheet(h, { desk.noting = null }, tell) { note, tags ->
        app.shelve { highlight(h.bookId, h.page, h.start, h.end, note, h.text)?.let { made -> if (tags.isNotEmpty()) dao.putHighlights(listOf(made.copy(tags = (made.tags + tags).distinct()))) } }
    } }
    newWord?.let { w -> WordSheet(w, { newWord = null }, tell) }
}

/** On the last page: he says himself that the book is finished. */
@Composable
fun FinishedIt(b: Book, today: Long, say: (String) -> Unit) {
    val app = LocalContext.current.app; if (b.state == Book.DONE) return
    MainButton("خلصت الكتاب", Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("finished"), Icons.Check) { app.shelve { setState(b.id, Book.DONE, today) }; say("خلصت «${b.title}»، مبروك") }
}

/** The sentence around some words, for the vocabulary notebook. */
fun sentenceAround(t: String, st: Int, en: Int): String {
    val stops = ".!?؟\n"
    var a = st; while (a > 0 && t[a - 1] !in stops && st - a < 200) a--
    var b = en; while (b < t.length && t[b] !in stops && b - en < 200) b++
    return t.substring(a, minOf(t.length, b + 1)).trim()
}
