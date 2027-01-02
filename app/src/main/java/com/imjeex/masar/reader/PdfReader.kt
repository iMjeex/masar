package com.imjeex.masar.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.imjeex.masar.app
import com.imjeex.masar.audio.Ambient
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.Highlight
import com.imjeex.masar.data.Ids
import com.imjeex.masar.data.Nail
import com.imjeex.masar.data.Shelves
import com.imjeex.masar.data.toolName
import com.imjeex.masar.data.Word
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.pdf.PageImage
import com.imjeex.masar.pdf.PageMap
import com.imjeex.masar.pdf.PageSeen
import com.imjeex.masar.pdf.Opening
import com.imjeex.masar.pdf.BookPages
import com.imjeex.masar.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** The book, open: its own pages, and on them everything that is done with its words. A book of pictures has no words, and shows what is left. */
@Composable
fun PdfReader(s: Screen.Pdf, all: Shelves, nav: Nav, today: Long, tell: Say) {
    val app = LocalContext.current.app
    ReaderAudio(s.id)
    val pages by produceState<Result<BookPages>?>(null, s.id) { value = withContext(Dispatchers.IO) { runCatching { Opening.pages(app, app.library.file(s.id)) } } }
    DisposableEffect(pages) { val mine = pages?.getOrNull(); onDispose { mine?.close() } }
    val got = pages ?: return Box(Modifier.fillMaxSize().background(c.background))
    val pdf = got.getOrNull()
    if (pdf == null || pdf.count == 0) return Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("", { nav.back() })
        Empty(Icons.FileText, "ملف الكتاب مو موجود", "النسخة الاحتياطية ما فيها ملفات الكتب. أضف نفس الملف من صفحة الكتاب، ويرجع لك كل شي عليه.")
    }
    PdfPagesView(s, pdf, all, nav, today, tell)
    VoiceProblem()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PdfPagesView(s: Screen.Pdf, pdf: BookPages, all: Shelves, nav: Nav, today: Long, tell: Say) {
    val app = LocalContext.current.app
    fun say(text: String) = tell(text, null) {}
    val scope = rememberCoroutineScope()
    val book = all.book(s.id)
    var going by remember { mutableStateOf(false) }          // he leaves a book he only looked into, or keeps it
    if (book == null) { if (all.ready && !going) LaunchedEffect(Unit) { nav.back() }; return }
    val p = all.prefs; val hidden = p.hiddenTools
    LaunchedEffect(Unit) { app.shelve { opened(s.id, today) } }
    val start = remember { (if (s.page < 0) book.lastPage else s.page).coerceIn(0, pdf.count - 1) }
    val pager = remember { PagerState(currentPage = start) { pdf.count } }
    val curl = remember { CurlState() }
    val clock = rememberReadingClock(s.id)
    var controls by remember { mutableStateOf(true) }
    var nailing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }          // the next touch chooses the sentence the voice goes on from
    var open by remember { mutableStateOf<Open?>(null) }
    val sound by Ambient.playing.collectAsState()
    var slide by remember { mutableStateOf<Int?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    val cur = slide ?: pager.currentPage
    val paper = Color(p.pageColor); val tone = remember(p.pageColor, p.textColor) { Tone(p.pageColor, p.textColor) }
    // the text of the book, and where its words stand on these pages: with them everything he does with words is done on the page itself
    val ctx = LocalContext.current; 
    val texts by produceState<List<String>?>(null, book.text) { value = if (book.hasText) app.library.texts(s.id) else null }
    val words = remember { Opening.words(ctx.applicationContext, app.library.file(s.id)) }; DisposableEffect(words) { onDispose { words.close() } }
    val speaking by Voice.state.collectAsState()
    var marker by remember { mutableStateOf(false) }; var editing by remember { mutableStateOf<Highlight?>(null) }; var noting by remember { mutableStateOf<Highlight?>(null) }; var newWord by remember { mutableStateOf<Word?>(null) }
    /** The words he holds: a page and a part of its text. */
    var held by remember { mutableStateOf<Pair<Int, IntRange>?>(null) }
    val chapters = rememberChapters(book)
    val ltr = book.language == "en"
    val nail = book.nail

    KeepScreenOn(pager.currentPage, speaking?.playing != true)
    // opened to look at one page: the place he had read to stays his place until he turns a page here
    var moved by remember { mutableStateOf(s.page < 0 || !book.started) }
    LaunchedEffect(moved) { val i = nav.stack.indexOf(s); if (moved && i >= 0 && s.page >= 0) nav.stack[i] = s.copy(page = -1, flash = 0) }
    var place by remember { mutableIntStateOf(start) }; var at by remember { mutableIntStateOf(if (s.page < 0) book.lastOffset else s.offset) }
    var focus by remember { mutableStateOf(Focus(start, at, s.flash)) }
    val latest by rememberUpdatedState(book); val said by rememberUpdatedState(texts)
    /** The page goes along with the voice, until he goes somewhere else himself: from then on it is left where he put it. */
    var follow by remember { mutableStateOf(Voice.state.value.let { v -> v == null || v.bookId != s.id || s.page < 0 || v.page == start }) }
    var led by remember { mutableIntStateOf(-1) }
    fun voice() = Voice.state.value?.takeIf { it.bookId == s.id }
    // while the voice reads, the place in the book is the voice's: what he only looks at meanwhile does not take it
    fun save() { if (!moved || voice()?.playing == true) return; val page = place; val from = at; val line = said?.getOrNull(page).orEmpty().drop(from).take(90).replace('\n', ' '); val b = latest
        app.shelve { dao.setPlace(s.id, com.imjeex.masar.logic.Clock.now(), page, from, line.ifEmpty { if (b.lastPage == page && b.lastOffset == from) b.lastSnippet else "" }) } }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { clock.onPage(it); if (it != led && voice()?.let { v -> v.page != it } == true) follow = false; if (it != place) { moved = true; place = it; at = if (focus.page == it) focus.offset else 0 }; if (held?.first != it) held = null; zoomed = false } }
    LaunchedEffect(place, at) { delay(400); save() }
    // closed: saved now. When the phone ends the app behind the screen, the voice may have read on since: its place stands.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP && Voice.state.value == null) save() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); if (owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) save() }
    }

    /** On a word of the text when the page has one there, else at a height of the page. */
    fun setNail(page: Int, seen: PageSeen?, x: Float, y: Float) { nailing = false; val was = latest.nail; val word = seen?.map?.near(x, y)
        app.shelve { if (word != null) nailText(s.id, page, word, said?.getOrNull(page).orEmpty().drop(word).take(24)) else setNail(s.id, Nail(page, false, 0, y, "صفحة ${page + 1}", com.imjeex.masar.logic.Clock.now())) }
        if (was == null) say("ثبّت المسمار هنا") else tell("نقلت المسمار هنا", "تراجع") { app.shelve { setNail(s.id, was) } } }
    fun pullNail() { val was = latest.nail; app.shelve { setNail(s.id, null) }; tell("شلت المسمار", "تراجع") { app.shelve { setNail(s.id, was) } } }
    fun show(page: Int, offset: Int, flash: Int = 0) { val to = page.coerceIn(0, pdf.count - 1); held = null; if (voice()?.let { it.page != to || offset !in it.start..maxOf(it.start, it.end) } == true) follow = false; focus = Focus(to, offset, flash); if (to == place) at = offset; scope.launch { pager.scrollToPage(to) } }
    /** Far from where he reads: the way back is offered with it. */
    fun leap(page: Int, offset: Int = 0, flash: Int = 0) { val from = place; val was = at; show(page, offset, flash); if (page.coerceIn(0, pdf.count - 1) != from) tell("رحت لصفحة ${page.coerceIn(0, pdf.count - 1) + 1}", "ارجع") { show(from, was) } }

    // the page follows the voice, also after the screen was off; never out from under his finger
    var heard by remember { mutableStateOf(-1) }
    LaunchedEffect(speaking?.page, (speaking?.end ?: 0) > (speaking?.start ?: 0), speaking == null, follow) {
        val v = speaking
        if (v == null) { if (heard >= 0 && follow) app.library.dao.book(s.id)?.let { b -> if (b.lastPage != pager.currentPage) show(b.lastPage, b.lastOffset) }; heard = -1; follow = true; return@LaunchedEffect }
        if (v.bookId != s.id || v.end <= v.start || v.page >= pdf.count) return@LaunchedEffect
        if (v.playing && heard in 0 until v.page - 1 && (heard + 1 until v.page).all { said?.getOrNull(it)?.let { x -> Voice.piece(x, 0) == null } == true }) say(if (v.page - heard == 2) "صفحة ${heard + 2} ما فيها كلام ينقرأ، كمّلت من ${v.page + 1}" else "الصفحات من ${heard + 2} إلى ${v.page} ما فيها كلام ينقرأ، كمّلت من ${v.page + 1}")
        heard = v.page
        if (!follow) return@LaunchedEffect
        snapshotFlow { curl.top < 0 && !pager.isScrollInProgress }.first { it }
        if (pager.currentPage != place) return@LaunchedEffect      // he has just turned the page
        if (v.page != pager.currentPage) { led = v.page; focus = Focus(v.page, v.start); pager.scrollToPage(v.page) }
    }
    fun read(page: Int, from: Int) { follow = true; Voice.start(ctx, s.id, page, from) }
    /** Reads aloud from the page before him: from the sentence the voice rested at when he sees it, else from what he sees first. A page without words says so, and where they go on. */
    fun listen() {
        val v = voice(); val page = pager.currentPage; val x = said
        if (v?.playing == true) Voice.pause() else if (v != null && v.page == page && v.end > v.start && follow) Voice.resume()
        else if (x != null && Voice.piece(x.getOrElse(page) { "" }, 0) == null) { val next = (page + 1 until x.size).firstOrNull { Voice.piece(x[it], 0) != null }
            if (next == null) say("ما بقى كلام ينقرأ بعد هالصفحة") else tell("هالصفحة ما فيها كلام ينقرأ", "اسمع من صفحة ${next + 1}") { show(next, 0); read(next, 0) } }
        else read(page, at)
    }
    fun toVoice() { val v = voice() ?: return; led = v.page; focus = Focus(v.page, v.start); follow = true; scope.launch { pager.scrollToPage(v.page) } }
    // a book of another app: it is his when he puts it on a shelf, and gone when he leaves it
    val act = LocalContext.current.activity(); var leaving by remember { mutableStateOf(false) }; var shelving by remember { mutableStateOf(false) }
    val touched = book.guest && (book.nail != null || all.highlights.any { it.bookId == s.id } || all.words.any { it.bookId == s.id })
    fun leave() { if (!book.guest) return nav.back(); if (touched && !leaving) { leaving = true; return }; going = true; leaving = false; if (voice() != null) Voice.stop(); nav.back(); app.shelve { dropGuests() }; act?.moveTaskToBack(true) }
    fun keep(shelf: Long) { val v = voice(); if (v != null) Voice.stop(); save(); going = true; shelving = false; leaving = false
        app.shelve { val b = keepGuest(s.id, shelf); if (b != null) withContext(Dispatchers.Main) { app.takeTexts(); nav.replace(Screen.BookPage(b.id)); nav.go(Screen.Pdf(b.id, -1)); if (v?.playing == true) Voice.start(ctx, b.id, v.page, v.start); say("انضاف «${b.title}» لكتبك") } } }
    fun put() { if (all.shelves.isEmpty()) keep(0) else shelving = true }
    androidx.activity.compose.BackHandler(book.guest) { leave() }
    /** What he does with the words he holds. */
    fun withHeld(a: Held) { val (page, r) = held ?: return; val text = said?.getOrNull(page) ?: return; val st = r.first.coerceIn(0, text.length); val en = (r.last + 1).coerceIn(st, text.length); val part = text.substring(st, en); held = null
        val hit = app.all.value.library.highlights.filter { it.bookId == s.id && it.page == page && it.start < en && it.end > st }
        when (a) {
            Held.MARK -> app.shelve { highlight(s.id, page, st, en, words = part) }
            Held.UNMARK -> { app.shelve { hit.forEach { dao.deleteHighlight(it.id) } }; tell("انحذف التظليل", "تراجع") { app.shelve { dao.putHighlights(hit) } } }
            Held.NOTE -> if (hit.isNotEmpty()) editing = hit.first() else noting = Highlight(Ids.next(), s.id, page, st, en, part)
            Held.WORD -> newWord = Word(Ids.next(), s.id, part.trim(), sentenceAround(text, st, en), "", page)
            Held.LISTEN -> read(page, sentenceStart(text, st))
        }
    }

    val sound0 by produceState(true, pager.currentPage, texts) { value = texts?.getOrNull(pager.currentPage)?.let { words.page(pager.currentPage, it)?.sound } ?: true }
    val face = remember(p.letter) { if (p.letter.isEmpty()) null else com.imjeex.masar.data.Fonts.get(ctx, p.letter) }
    Box(Modifier.fillMaxSize().background(paper).testTag("pdf_reader")) {
        val busy = nailing || marker || picking || held != null; val fold = p.fold && !zoomed && !busy
        val screen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize; val margin = with(LocalDensity.current) { 22.dp.roundToPx() }
        CompositionLocalProvider(LocalLayoutDirection provides if (ltr) LayoutDirection.Ltr else LayoutDirection.Rtl) {
            HorizontalPager(pager, Modifier.fillMaxSize().testTag("pdf_pager").curlGesture(curl, pager, pdf.count, ltr, fold, scope), beyondViewportPageCount = 1, userScrollEnabled = !p.fold && !zoomed && !busy) { i ->
                Box((if (p.fold) Modifier.curlPage(i, curl, pager, !ltr, ltr, paper) else Modifier).fillMaxSize().background(paper)) {
                    val text = texts?.getOrNull(i).orEmpty(); val seen by produceState<PageSeen?>(null, i, text) { value = words.page(i, text) }
                    // his own look: the page's words laid anew. The page before it stays until the new one is ready
                    val laid by produceState<LaidSheet?>(null, seen, p.letter, p.size, p.spacing, p.justify, p.crop, screen) { value = seen?.let { x -> runCatching { LaidSheet.make(ctx, pdf, i, x, text, p, screen.width, screen.height, screen.width - 2 * margin) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() } }
                    val map = laid?.map ?: seen?.map; val near = all.highlights.filter { it.bookId == s.id && it.page == i }
                    var lit by remember { mutableStateOf<IntRange?>(null) }
                    LaunchedEffect(focus.serial, map != null) { if (focus.page == i && focus.flash > 0 && map != null) { lit = focus.offset until focus.offset + focus.flash; delay(2200); lit = null } }
                    val marks = Marks(speaking?.takeIf { it.bookId == s.id && it.page == i && it.end > it.start }?.let { map?.spots(it.start, it.end) }.orEmpty(), near.flatMap { h -> map?.spots(h.start, h.end).orEmpty() },
                        (held?.takeIf { it.first == i }?.second ?: lit)?.let { map?.spots(it.first, it.last + 1) }.orEmpty(),
                        nail?.takeIf { it.page == i }?.let { n -> if (n.inText) map?.spots(n.offset, n.offset + 1)?.firstOrNull()?.top else laid?.let { l -> seen?.map?.from(n.fraction)?.let { o -> l.map.spots(o, o + 1).firstOrNull()?.top } } ?: n.fraction })
                    val touches = Touches(
                        tap = { x, y -> val on = map?.at(x, y) ?: -1; val h = near.firstOrNull { on >= 0 && on < it.end && on >= it.start }
                            if (open == Open.LOOK) open = null else if (held != null) held = null else if (nailing) setNail(i, seen?.let { PageSeen(it.words, map ?: it.map, it.sound) }, x, y)
                            else if (picking) { map?.near(x, y)?.let { o -> picking = false; read(i, sentenceStart(text, o)) } }
                            else if (h != null) editing = h else if (!marker) controls = !controls },
                        // a long press takes the word under it; the finger goes on to take more. A page of pictures has none: the nail goes there, and out when it was there
                        hold = { x, y -> if (nailing || picking) return@Touches; val w = map?.word(x, y); if (w != null) { held = i to w; if (open == Open.LOOK) open = null } else if (map == null && !book.hasText) { val n = latest.nail; if (n != null && !n.inText && n.page == i && abs(n.fraction - y) < 0.05f) pullNail() else setNail(i, null, x, y) } },
                        drag = { x1, y1, x2, y2 -> if (held?.first == i) map?.stroke(x1, y1, x2, y2)?.let { held = i to it } },
                        mark = { r -> app.shelve { highlight(s.id, i, r.first, r.last + 1, words = text.substring(r.first.coerceIn(0, text.length), (r.last + 1).coerceIn(0, text.length))) } })
                    val sheet = laid
                    if (sheet != null) LaidPageView(sheet, i, tone, paper, face, tone.dark, marks, marker, focus.takeIf { it.page == i }, i == pager.currentPage, follow, touches, { near -> if (i == pager.currentPage) follow = near }) { o -> if (i == place && o != at) { at = o; if (!moved && o != focus.offset) moved = true } }
                    else PdfPageView(pdf, i, p.crop, tone, marks, i == pager.currentPage, { if (i == pager.currentPage) zoomed = it }, map, marker, touches, onTurn = { by -> scope.launch { pager.animateScrollToPage((i + by).coerceIn(0, pdf.count - 1)) } }, rtl = !ltr)
                }
            }
        }
        // a page seen whole has nothing to go along with but the page itself
        LaunchedEffect(pager.currentPage, speaking?.page, follow, p.relaid) { if (!follow && !p.relaid && voice()?.page == pager.currentPage) follow = true }
        BrightnessEdge(p.light) { v -> app.shelve { prefs { it.lit(v) } } }

        val quiet = controls && !busy && open != Open.LOOK
        PhoneBars(quiet || editing != null || noting != null || newWord != null || open != null && open != Open.LOOK)
        SystemIcons((if (quiet) c.background else paper).luminance() < 0.4f)
        val away = speaking?.takeIf { it.bookId == s.id && it.end > it.start && !follow }
        val chapter = chapters?.let { Chapters.current(it, cur, Int.MAX_VALUE) } ?: -1
        val nailHere = nail?.page == cur
        ReaderTop(quiet, book.title, chapters?.getOrNull(chapter)?.title?.ifEmpty { null }, { leave() }) {
            if ("pin" !in hidden) ToolIcon(if (nailHere) Icons.PinOff else Icons.Pin, if (nailHere) "شيل المسمار" else "ثبّت المسمار", false, "pin_btn") { if (nailHere) pullNail() else nailing = true }
            if (book.hasText && "marker" !in hidden) ToolIcon(Icons.Highlighter, toolName("marker"), false, "marker_btn") { marker = true }
            ToolIcon(Icons.EllipsisVertical, "المزيد", false, "reader_more") { open = Open.MORE }
        }
        ReaderBottom(quiet, cur, pdf.count, cur, pdf.count, !ltr, { slide = it }, { slide?.let { i -> leap(i); slide = null } }, above = {
            if (book.guest) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text("تتصفحه بس، وما انضاف لكتبك", Modifier.weight(1f), style = t.bodyMedium, color = c.onSurfaceVariant); MainButton("أضفه للرف", Modifier.testTag("keep_guest"), Icons.Plus) { put() } }
            if (book.text == Book.NOT_LOOKED || book.text == Book.TAKING) Text("أطلّع نص الكتاب. أول ما يجهز يطلع لك التظليل والاستماع والبحث وتكبير الخط.", Modifier.padding(bottom = 8.dp).testTag("text_coming"), style = t.bodySmall, color = c.onSurfaceVariant)
            if (book.text == Book.PICTURES) Text("هالكتاب مصوّر. التظليل والاستماع والبحث وتكبير الخط للكتب النصية بس.", Modifier.padding(bottom = 8.dp).testTag("only_pictures"), style = t.bodySmall, color = c.onSurfaceVariant)
            away?.let { v -> BackToVoice(v.page.takeIf { it != pager.currentPage }, Modifier.padding(bottom = 8.dp)) { toVoice() } }
            ListenBar(p, chapters.orEmpty(), ::listen, { on -> if (away != null && !away.playing) listen() else Voice.step(on) }) { picking = true }
            if (cur >= pdf.count - 1 && !book.guest) FinishedIt(book, today, ::say)
        }) {
            if ("chapters" !in hidden) Tool(Icons.List, toolName("chapters"), "tool_btn_chapters") { open = Open.CHAPTERS }
            if ("font" !in hidden) Tool(Icons.Palette, toolName("font"), "font_btn") { open = Open.LOOK }
            if (book.hasText && "listen" !in hidden) Tool(Icons.Headphones, toolName("listen"), "tool_btn_listen", speaking?.playing == true) { listen() }
            if ("sounds" !in hidden) Tool(Icons.AudioLines, toolName("sounds"), "tool_btn_sounds", sound != null) { open = Open.SOUNDS }
            if (book.hasText && "search" !in hidden) Tool(Icons.Search, toolName("search"), "search_btn") { open = Open.SEARCH }
            if (!book.hasText) Tool(Icons.Hash, toolName("jump"), "jump_btn") { open = Open.JUMP }
        }
        // the tools are away: the way back stays within reach as long as he hears the voice
        away?.takeIf { it.playing && !quiet && !busy && open == null }?.let { v -> BackToVoice(v.page.takeIf { it != pager.currentPage }, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.background)) { toVoice() } }
        ModeHint(if (nailing) "المس السطر اللي وقفت عنده" else null, "إلغاء", "nail_cancel") { nailing = false }
        ModeHint(if (marker) "مرّر إصبعك على السطر عشان تظلّله" else null, "خلصت", "marker_done") { marker = false }
        ModeHint(if (picking) "المس الجملة اللي تبي تسمع منها" else null, "إلغاء", "pick_cancel") { picking = false }
        androidx.activity.compose.BackHandler(busy) { nailing = false; marker = false; picking = false; held = null }
        HeldBar(held?.let { (page, r) -> texts?.getOrNull(page)?.let { x -> x.substring(r.first.coerceIn(0, x.length), (r.last + 1).coerceIn(0, x.length)) } }, held?.let { (page, r) -> all.highlights.any { it.bookId == s.id && it.page == page && it.start <= r.last && it.end > r.first } } == true, { held = null }, ::withHeld)
        LookOverPage(open == Open.LOOK, p, book.hasText, sound0) { open = null }
    }
    editing?.let { h -> MarkSheet(h, { editing = null }, tell) }
    noting?.let { h -> MarkSheet(h, { noting = null }, tell) { note, tags ->
        app.shelve { highlight(h.bookId, h.page, h.start, h.end, note, h.text)?.let { made -> if (tags.isNotEmpty()) dao.putHighlights(listOf(made.copy(tags = (made.tags + tags).distinct()))) } }
    } }
    newWord?.let { w -> WordSheet(w, { newWord = null }, tell) }

    if (shelving) Sheet({ shelving = false }, "keep_sheet", "على أي رف؟") { Column { (all.shelves.map { it.id to it.name } + (0L to "بدون رف")).forEach { (id, name) -> ActionRow(if (id == 0L) Icons.BookOpen else Icons.Bookmark, name, Modifier.testTag("keep_$name")) { keep(id) } } } }
    if (leaving) androidx.compose.material3.AlertDialog({ leaving = false }, containerColor = c.surfaceContainer, title = { Text("أضفه لكتبك قبل ما تطلع؟", style = t.titleLarge, color = c.secondary) },
        text = { Text("لك علامات في «${book.title}». لو طلعت بدون ما تضيفه ما تبقى.", style = t.bodyLarge, color = c.onSurface) },
        confirmButton = { androidx.compose.material3.TextButton({ leaving = false; put() }, Modifier.testTag("leave_keep")) { Text("أضفه للرف", style = t.labelLarge, color = c.tertiary) } },
        dismissButton = { androidx.compose.material3.TextButton({ leave() }, Modifier.testTag("leave_drop")) { Text("اطلع بدونه", style = t.labelLarge, color = c.error) } })

    val close = { open = null }
    when (open) {
        Open.CHAPTERS -> ChaptersSheet(book, chapters, cur, Int.MAX_VALUE, close) { ch -> close(); leap(ch.page, ch.offset) }
        Open.SOUNDS -> SoundsSheet(p, close)
        Open.SEARCH -> SearchSheet(texts.orEmpty(), close, { page, off, n -> close(); leap(page, off, n) })
        Open.JUMP -> JumpDialog(pdf.count, close) { page -> close(); leap(page) }
        Open.TOOLS -> ToolsSheet(p, close)
        Open.MORE -> Sheet(close, "more_sheet", book.title) { Column {
            book.nail?.let { n ->
                ActionRow(Icons.Pin, "روح للمسمار", Modifier.testTag("goto_pin"), sub = "صفحة ${n.page + 1}") { close(); leap(n.page, if (n.inText) n.offset else 0) }
                ActionRow(Icons.PinOff, "شيل المسمار", Modifier.testTag("remove_pin")) { close(); pullNail() }
            }
            // what he took off the page
            if ("pin" in hidden) { if (book.nail?.page != cur) ActionRow(Icons.Pin, "ثبّت المسمار", Modifier.testTag("more_pin")) { close(); nailing = true } }
            if ("marker" in hidden && book.hasText) ActionRow(Icons.Highlighter, toolName("marker"), Modifier.testTag("more_marker")) { close(); marker = true }
            if ("chapters" in hidden) ActionRow(Icons.List, toolName("chapters"), Modifier.testTag("more_chapters")) { open = Open.CHAPTERS }
            if ("font" in hidden) ActionRow(Icons.Palette, toolName("font"), Modifier.testTag("more_font")) { open = Open.LOOK }
            if ("listen" in hidden && book.hasText) ActionRow(Icons.Headphones, toolName("listen"), Modifier.testTag("more_listen")) { close(); listen() }
            if ("sounds" in hidden) ActionRow(Icons.AudioLines, toolName("sounds"), Modifier.testTag("more_sounds")) { open = Open.SOUNDS }
            if ("search" in hidden && book.hasText) ActionRow(Icons.Search, toolName("search"), Modifier.testTag("more_search")) { open = Open.SEARCH }
            ActionRow(Icons.Hash, toolName("jump"), Modifier.testTag("jump_row")) { open = Open.JUMP }
            if (book.hasText) ActionRow(Icons.Highlighter, toolName("highlights"), Modifier.testTag("to_marks")) { close(); nav.go(Screen.Kept(s.id)) }
            if (!book.guest) ActionRow(Icons.BookOpen, "صفحة الكتاب", Modifier.testTag("to_book")) { close(); nav.go(Screen.BookPage(s.id)) }
            ActionRow(Icons.Settings, "رتّب أزرار القارئ", Modifier.testTag("to_tools")) { open = Open.TOOLS }
        } }
        Open.LOOK, null -> Unit
    }
}
private enum class Open { CHAPTERS, LOOK, SOUNDS, SEARCH, JUMP, MORE, TOOLS }

/** What can be done with words that are held. */
enum class Held { MARK, UNMARK, NOTE, WORD, LISTEN }

/** The words he holds, and what to do with them. */
@Composable
private fun BoxScope.HeldBar(words: String?, marked: Boolean, onClose: () -> Unit, act: (Held) -> Unit) =
    androidx.compose.animation.AnimatedVisibility(words != null, Modifier.align(Alignment.BottomCenter), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 }, exit = androidx.compose.animation.fadeOut()) {
        var last by remember { mutableStateOf("") }; if (words != null) last = words
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.background).pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().padding(20.dp, 8.dp).testTag("held_bar")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("«${last.replace('\n', ' ').trim()}»", Modifier.weight(1f), style = t.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                IconBtn(Icons.X, "أغلق", Modifier.offset(x = 17.dp).testTag("held_close"), tint = c.onBackground, onClick = onClose)
            }
            Text("اسحب إصبعك من غير ما ترفعه عشان تاخذ كلمات أكثر", style = t.bodySmall, color = c.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                if (marked) Tool(Icons.X, "شيل التظليل", "held_unmark") { act(Held.UNMARK) } else Tool(Icons.Highlighter, "ظلّل", "held_mark") { act(Held.MARK) }
                Tool(Icons.PenLine, "ملاحظة", "held_note") { act(Held.NOTE) }
                Tool(Icons.Languages, "مفردة", "held_word") { act(Held.WORD) }
                Tool(Icons.Headphones, "اسمع منها", "held_listen") { act(Held.LISTEN) }
            }
        }
    }

/** On the last page: he says himself that the book is finished. */
@Composable
fun FinishedIt(b: Book, today: Long, say: (String) -> Unit) {
    val app = LocalContext.current.app; if (b.state == Book.DONE) return
    MainButton("خلصت الكتاب", Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("finished"), Icons.Check) { app.shelve { setState(b.id, Book.DONE, today) }; say("خلصت «${b.title}»، مبروك") }
}

/** Where the sentence that holds a place begins: the pieces of a page are the ones the voice says. */
fun sentenceStart(t: String, at: Int): Int { var p = Voice.piece(t, 0) ?: return at; while (p.last < at) p = Voice.piece(t, p.last + 1) ?: return p.first; return p.first }

/** The sentence around some words, for the vocabulary notebook. */
fun sentenceAround(t: String, st: Int, en: Int): String {
    val stops = ".!?؟\n"
    var a = st; while (a > 0 && t[a - 1] !in stops && st - a < 200) a--
    var b = en; while (b < t.length && t[b] !in stops && b - en < 200) b++
    return t.substring(a, minOf(t.length, b + 1)).trim()
}
/** One page: fits the screen, grows under two fingers or a double touch, and keeps the nail on its line. */
@Composable
private fun PdfPageView(pdf: BookPages, index: Int, crop: Boolean, tone: Tone, marks: Marks, current: Boolean, onZoomed: (Boolean) -> Unit, map: PageMap?, marker: Boolean, touches: Touches, onTurn: (Int) -> Unit, rtl: Boolean) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        LaunchedEffect(current) { if (!current) { zoom = 1f; pan = Offset.Zero } }
        LaunchedEffect(zoom > 1f) { onZoomed(zoom > 1f) }
        val sharp = zoom > 1.2f
        // drawn again with more detail when it is zoomed; the small one stays until it is ready
        var again by remember { mutableIntStateOf(0) }; var failed by remember(index) { mutableStateOf(false) }
        val img by produceState<PageImage?>(null, index, crop, sharp, again) { try { value = pdf.render(index, (w * if (sharp) 2f else 1f).toInt().coerceIn(400, 2600), crop); failed = false } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { failed = true } }
        val page = img ?: return@BoxWithConstraints Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!failed) CircularProgressIndicator(color = c.onSurfaceVariant)
            else Column(Modifier.padding(EDGE).testTag("page_failed"), Arrangement.spacedBy(GAP), Alignment.CenterHorizontally) { Text("ما قدرت أعرض هالصفحة", style = t.titleMedium, color = c.onSurface); Text("جرّب مرة ثانية، أو كمّل على الصفحة اللي بعدها.", style = t.bodyMedium, color = c.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center); MainButton("جرّب مرة ثانية", Modifier.testTag("page_again")) { failed = false; again++ } }
        }
        val night = tone.dark
        val photos by produceState(emptyList<Photos.Box>(), page, night) { value = if (!night) emptyList() else withContext(Dispatchers.Default) { val b = page.bitmap; val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); Photos.find(px, b.width, b.height) } }
        val ratio = page.bitmap.width.toFloat() / page.bitmap.height
        val pw = if (w > h) w else minOf(w, h * ratio); val ph = pw / ratio; val top = (h - ph) / 2f
        fun keep(o: Offset, z: Float): Offset { val mx = ((pw * z - w) / 2f).coerceAtLeast(0f); val my = ((ph * z - h) / 2f).coerceAtLeast(0f); return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my)) }
        fun zoomTo(z: Float, about: Offset) { val n = z.coerceIn(1f, 5f); val from = about - Offset(w / 2f, h / 2f); pan = keep(from - (from - pan) * (n / zoom), n); zoom = n }
        fun height(y: Float) = page.toPage((((y - h / 2f - pan.y) / zoom + h / 2f - top) / ph).coerceIn(0f, 1f))
        // on its side the phone shows the page as wide as the screen, from its top; a finger moves it down
        val tall = ph > h + 1f
        LaunchedEffect(tall, w) { zoom = 1f; pan = if (tall) Offset(0f, (ph - h) / 2f) else Offset.Zero }
        fun home() { zoom = 1f; pan = keep(Offset(0f, pan.y), 1f) }
        fun across(x: Float) = page.toPageX((((x - w / 2f - pan.x) / zoom + w / 2f - (w - pw) / 2f) / pw).coerceIn(0f, 1f))
        val now by rememberUpdatedState(touches); val where by rememberUpdatedState(map)
        var stroke by remember { mutableStateOf<IntRange?>(null) }; var markFrom by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize()
            .pointerInput(page, w, h, marker) {
                // the marker: a finger drawn over a line, as with a pen
                if (marker) detectDragGestures(onDragStart = { markFrom = it; stroke = null }, onDragEnd = { stroke?.let { now.mark(it) }; stroke = null }, onDragCancel = { stroke = null }) { ch, _ -> ch.consume()
                    val from = markFrom; stroke = where?.stroke(across(from.x), height(from.y), across(ch.position.x), height(ch.position.y)) }
            }
            .pointerInput(page, w, h, marker) { detectTapGestures(onTap = { now.tap(across(it.x), height(it.y)) }, onDoubleTap = { if (zoom > 1f) home() else zoomTo(2.2f, it) }, onLongPress = { if (!marker) now.hold(across(it.x), height(it.y)) }) }
            .pointerInput(page, w, h, marker) { if (!marker) detectDragGesturesAfterLongPress(onDragStart = { markFrom = it }) { ch, _ -> ch.consume(); now.drag(across(markFrom.x), height(markFrom.y), across(ch.position.x), height(ch.position.y)) } }
            .pointerInput(page, w, h, marker) {
                // with the marker in hand one finger draws, and two still move the page
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = 0f; var over = 0f; var two = false
                    do {
                        val e = awaitPointerEvent()
                        val fingers = e.changes.count { it.pressed }
                        if (fingers >= 2 || (!marker && (zoom > 1f || tall))) {
                            if (fingers >= 2) two = true
                            val z = e.calculateZoom(); val d = e.calculatePan(); moved += d.getDistance()
                            if (fingers >= 2) zoomTo(zoom * z, e.calculateCentroid(useCurrent = false))
                            if (zoom > 1f || tall) { val want = pan + d; pan = keep(want, zoom); over += want.x - pan.x }
                            if (fingers >= 2 || (zoom > 1f && moved > viewConfiguration.touchSlop)) e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                    // zoomed in, a pull well past the page's edge turns it
                    if (!marker && !two && zoom > 1f && kotlin.math.abs(over) > 96.dp.toPx()) onTurn(if ((over > 0) == rtl) 1 else -1)
                }
            }, contentAlignment = Alignment.Center) {
            Image(page.bitmap.asImageBitmap(), "صفحة ${index + 1}", Modifier.size(with(density) { pw.toDp() }, with(density) { ph.toDp() })
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }
                .drawWithContent {
                    drawContent()
                    val kx = size.width / page.bitmap.width; val ky = size.height / page.bitmap.height; val whole = page.bitmap.asImageBitmap()
                    for (b in photos) drawImage(whole, IntOffset(b.l, b.t), IntSize(b.r - b.l, b.b - b.t), IntOffset((b.l * kx).toInt(), (b.t * ky).toInt()), IntSize(((b.r - b.l) * kx).toInt(), ((b.b - b.t) * ky).toInt()))
                    paintMarks(marks, night, { page.toSeenX(it) * size.width }, { page.toSeen(it) * size.height })
                    stroke?.let { s -> paintMarks(Marks(pens = map?.spots(s.first, s.last + 1).orEmpty()), night, { page.toSeenX(it) * size.width }, { page.toSeen(it) * size.height }) }
                }.testTag("pdf_page_$index"), contentScale = ContentScale.FillBounds, colorFilter = tone.filter)
        }
    }
}
