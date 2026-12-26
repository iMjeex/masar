package com.imjeex.masar.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.imjeex.masar.app
import com.imjeex.masar.audio.Ambient
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.Highlight
import com.imjeex.masar.data.MARKER
import com.imjeex.masar.data.Nail
import com.imjeex.masar.data.Shelves
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.pdf.PageImage
import com.imjeex.masar.pdf.PageMap
import com.imjeex.masar.pdf.PageWords
import com.imjeex.masar.pdf.PdfPages
import com.imjeex.masar.pdf.Spot
import com.imjeex.masar.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** White paper and black ink become the colours he reads in; what lies between them stays between them. */
private fun paint(paper: Int, ink: Int): ColorFilter {
    fun row(shift: Int, at: Int): FloatArray { val p = paper shr shift and 255; val k = ink shr shift and 255; return FloatArray(5).also { it[at] = (p - k) / 255f; it[4] = k.toFloat() } }
    return ColorFilter.colorMatrix(ColorMatrix(row(16, 0) + row(8, 1) + row(0, 2) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** The original pages of the book. */
@Composable
fun PdfReader(s: Screen.Pdf, all: Shelves, nav: Nav, today: Long, tell: Say) {
    val app = LocalContext.current.app
    ReaderAudio(s.id)
    val pages by produceState<Result<PdfPages>?>(null, s.id) { value = withContext(Dispatchers.IO) { runCatching { PdfPages(app.library.pdf(s.id)) } } }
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

@Composable
private fun PdfPagesView(s: Screen.Pdf, pdf: PdfPages, all: Shelves, nav: Nav, today: Long, tell: Say) {
    val app = LocalContext.current.app
    fun say(text: String) = tell(text, null) {}
    val scope = rememberCoroutineScope()
    val book = all.book(s.id)
    if (book == null) { if (all.ready) LaunchedEffect(Unit) { nav.back() }; return }
    val p = all.prefs; val hidden = p.hiddenTools
    LaunchedEffect(Unit) { app.shelve { opened(s.id, today) } }
    val start = remember { (if (s.page < 0) book.lastPage else s.page).coerceIn(0, pdf.count - 1) }
    val pager = remember { PagerState(currentPage = start) { pdf.count } }
    val curl = remember { CurlState() }
    val clock = rememberReadingClock(s.id)
    var controls by remember { mutableStateOf(true) }
    var nailing by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    var sounds by remember { mutableStateOf(false) }
    val sound by Ambient.playing.collectAsState()
    var slide by remember { mutableStateOf<Int?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    val cur = slide ?: pager.currentPage
    val paper = Color(p.pageColor); val filter = remember(p.pageColor, p.textColor) { paint(p.pageColor, p.textColor) }
    // the text of the book, and where its words stand on these pages: with them the voice, the marker and the nail work here as they are
    val ctx = LocalContext.current; val texts by produceState<List<String>?>(null, book.text) { value = if (book.hasText) app.library.texts(s.id) else null }
    val words = remember { PageWords(ctx.applicationContext, app.library.pdf(s.id)) }; DisposableEffect(words) { onDispose { words.close() } }
    val speaking by Voice.state.collectAsState()
    var marker by remember { mutableStateOf((nav.wish == Nav.Wish.MARK).also { nav.wish = null }) }; var editing by remember { mutableStateOf<Highlight?>(null) }
    val chapters = rememberChapters(book)
    val ltr = book.language == "en"
    val nail = book.nail

    KeepScreenOn(pager.currentPage, speaking?.playing != true)
    // opened to look at one page: the place he had read to stays his place until he turns a page here
    var moved by remember { mutableStateOf(s.page < 0 || !book.started) }
    LaunchedEffect(moved) { val i = nav.stack.indexOf(s); if (moved && i >= 0 && s.page >= 0) nav.stack[i] = s.copy(page = -1) }
    var place by remember { mutableIntStateOf(start) }
    val latest by rememberUpdatedState(book)
    // looking at the page in its original form must not lose the word the text reader stopped at
    fun save() { if (!moved) return; val b = latest; app.shelve { if (b.lastPage == place) dao.setPlace(s.id, com.imjeex.masar.logic.Clock.now(), place, b.lastOffset, b.lastSnippet) else dao.setPlace(s.id, com.imjeex.masar.logic.Clock.now(), place, 0, "") } }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { clock.onPage(it); if (it != place) moved = true; place = it; zoomed = false } }
    LaunchedEffect(place) { delay(400); save() }
    DisposableEffect(Unit) { onDispose { save() } }

    fun setNail(page: Int, at: Float) { nailing = false; val was = latest.nail; app.shelve { setNail(s.id, Nail(page, false, 0, at, "صفحة ${page + 1}", com.imjeex.masar.logic.Clock.now())) }; if (was == null) say("ثبّت المسمار هنا") else tell("نقلت المسمار هنا", "تراجع") { app.shelve { setNail(s.id, was) } } }
    fun pullNail() { val was = latest.nail; app.shelve { setNail(s.id, null) }; tell("شلت المسمار", "تراجع") { app.shelve { setNail(s.id, was) } } }
    /** Far from where he reads: the way back is offered with it. */
    fun leap(page: Int) { val from = place; val to = page.coerceIn(0, pdf.count - 1); scope.launch { pager.scrollToPage(to) }; if (to != from) tell("رحت لصفحة ${to + 1}", "ارجع") { scope.launch { pager.scrollToPage(from) } } }
    fun toText(page: Int, offset: Int) {
        // the text reader this screen was opened from is right under it: go back to it instead of stacking another
        val under = nav.stack.getOrNull(nav.stack.lastIndex - 1)
        if (under is Screen.Text && under.id == s.id) { nav.back(); nav.replace(Screen.Text(s.id, page, offset)) } else nav.replace(Screen.Text(s.id, page, offset))
    }

    // the page follows the voice, also after the screen was off
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(speaking?.page, speaking == null) {
        val v = speaking
        if (v == null) { if (heard) app.library.dao.book(s.id)?.let { b -> if (b.lastPage != pager.currentPage) pager.scrollToPage(b.lastPage.coerceIn(0, pdf.count - 1)) }; heard = false }
        else if (v.bookId == s.id && v.end > v.start) { heard = true; if (v.page != pager.currentPage && v.page < pdf.count) pager.scrollToPage(v.page) }
    }
    /** Reads aloud from this page: from the sentence the voice rested at when that is on it, else from its top. */
    fun listen() {
        val v = Voice.state.value; val at = pager.currentPage
        if (v?.playing == true) Voice.pause() else if (v != null && v.bookId == s.id && v.page == at && v.end > v.start) Voice.resume() else Voice.start(ctx, s.id, at, if (latest.lastPage == at) latest.lastOffset else 0)
    }
    /** Another letter or size cannot be drawn on a finished page: the book's text is laid out anew in it, with the panel still open. */
    fun inHisLetter() { look = false; nav.wish = Nav.Wish.LOOK; toText(pager.currentPage, if (latest.lastPage == pager.currentPage) latest.lastOffset else 0) }

    Box(Modifier.fillMaxSize().background(paper).testTag("pdf_reader")) {
        val fold = p.fold && !zoomed && !nailing && !marker
        CompositionLocalProvider(LocalLayoutDirection provides if (ltr) LayoutDirection.Ltr else LayoutDirection.Rtl) {
            HorizontalPager(pager, Modifier.fillMaxSize().testTag("pdf_pager").curlGesture(curl, pager, pdf.count, ltr, fold, scope), beyondViewportPageCount = 1, userScrollEnabled = !p.fold && !zoomed && !nailing && !marker) { i ->
                Box((if (p.fold) Modifier.curlPage(i, curl, pager, !ltr, ltr, paper) else Modifier).fillMaxSize().background(paper)) {
                    val said = texts?.getOrNull(i).orEmpty(); val map by produceState<PageMap?>(null, i, said) { value = words.map(i, said) }
                    val marks = all.highlights.filter { it.bookId == s.id && it.page == i }
                    PdfPageView(pdf, i, p.crop, filter, paper.luminance() < .4f, nail?.takeIf { it.page == i }?.let { n -> if (n.inText) map?.spots(n.offset, n.offset + 1)?.firstOrNull()?.top else n.fraction }, i == pager.currentPage, { if (i == pager.currentPage) zoomed = it },
                        map, marks.flatMap { h -> map?.spots(h.start, h.end).orEmpty() }, speaking?.takeIf { it.bookId == s.id && it.page == i && it.end > it.start }?.let { map?.spots(it.start, it.end) }.orEmpty(),
                        marker, onMark = { r -> app.shelve { highlight(s.id, i, r.first, r.last + 1, words = said.substring(r.first.coerceIn(0, said.length), (r.last + 1).coerceIn(0, said.length))) } },
                        onTap = { x, at -> val on = map?.at(x, at) ?: -1; val h = marks.firstOrNull { on >= 0 && on < it.end && on >= it.start }
                            if (look) look = false else if (nailing) setNail(i, at) else if (h != null) editing = h else if (!marker) controls = !controls },
                        onTurn = { by -> scope.launch { pager.animateScrollToPage((i + by).coerceIn(0, pdf.count - 1)) } }, rtl = !ltr,
                        // a long press puts the nail there, and on the nail itself takes it out
                        onLongPress = { at -> val n = latest.nail; if (n != null && !n.inText && n.page == i && abs(n.fraction - at) < 0.05f) pullNail() else setNail(i, at) })
                }
            }
        }
        BrightnessEdge()

        val quiet = controls && !nailing && !marker && !look
        SystemIcons((if (quiet) c.background else paper).luminance() < 0.4f)
        val at = chapters?.let { Chapters.current(it, cur, Int.MAX_VALUE) } ?: -1
        val nailHere = nail?.page == cur
        ReaderTop(quiet, book.title, chapters?.getOrNull(at)?.title, { nav.back() }) {
            // the same button in the same place as in the text: one touch there, one touch back, on the same page
            if ("mode" !in hidden && book.hasText) ToolIcon(Icons.FileText, "النص", false, "to_text") { app.shelve { prefs { it.copy(asPages = false) } }; toText(cur, if (latest.lastPage == cur) latest.lastOffset else 0) }
            if ("pin" !in hidden) ToolIcon(if (nailHere) Icons.PinOff else Icons.Pin, if (nailHere) "شيل المسمار" else "ثبّت المسمار", false, "pin_btn") { if (nailHere) pullNail() else nailing = true }
            ToolIcon(Icons.EllipsisVertical, "المزيد", false, "reader_more") { more = true }
        }
        ReaderBottom(quiet, cur, pdf.count, cur, pdf.count, !ltr, { slide = it }, { slide?.let { i -> leap(i); slide = null } }, above = {
            if (book.text == Book.NOT_LOOKED || book.text == Book.TAKING) Text("أطلّع نص الكتاب. أول ما يجهز يطلع لك التظليل والاستماع هنا.", Modifier.padding(bottom = 8.dp).testTag("text_coming"), style = t.bodySmall, color = c.onSurfaceVariant)
            ListenBar(p, chapters.orEmpty(), ::listen)
            if (cur >= pdf.count - 1) FinishedIt(book, today, ::say)
        }) {
            if ("chapters" !in hidden) Tool(Icons.List, "الفصول", "tool_btn_chapters") { list = true }
            if (book.hasText && "marker" !in hidden) Tool(Icons.Highlighter, "تظليل", "pdf_mark") { marker = true }
            if (book.hasText && "listen" !in hidden) Tool(Icons.Headphones, "استماع", "pdf_listen", speaking?.playing == true) { listen() }
            if ("font" !in hidden) Tool(Icons.Palette, "العرض", "pdf_look") { look = true }
            if ("sounds" !in hidden) Tool(Icons.AudioLines, "أصوات", "tool_btn_sounds", sound != null) { sounds = true }
            if ("jump" !in hidden) Tool(Icons.Hash, "صفحة", "jump_btn") { jump = true }
        }
        ModeHint(if (nailing) "المس المكان اللي وقفت عنده" else null, "إلغاء", "nail_cancel") { nailing = false }
        ModeHint(if (marker) "مرّر إصبعك على السطر عشان تظلّله" else null, "خلصت", "marker_done") { marker = false }
        LookOverPage(look, p, Original(book.hasText, ::inHisLetter)) { look = false }
    }
    editing?.let { h -> MarkSheet(h, { editing = null }, tell) }

    if (list) ChaptersSheet(book, chapters, cur, Int.MAX_VALUE, { list = false }) { ch -> list = false; leap(ch.page) }
    if (sounds) SoundsSheet(p) { sounds = false }
    if (jump) JumpDialog(pdf.count, { jump = false }) { page -> jump = false; leap(page) }
    if (more) Sheet({ more = false }, "more_sheet", book.title) { Column {
        book.nail?.let { n ->
            ActionRow(Icons.Pin, "روح للمسمار", Modifier.testTag("goto_pin"), sub = "صفحة ${n.page + 1}") {
                more = false
                leap(n.page)
            }
            ActionRow(Icons.PinOff, "شيل المسمار", Modifier.testTag("remove_pin")) { more = false; pullNail() }
        }
        if ("highlights" !in hidden && book.hasText) ActionRow(Icons.Highlighter, "محفوظات الكتاب", Modifier.testTag("to_marks")) { more = false; nav.go(Screen.Kept(s.id)) }
        ActionRow(Icons.BookOpen, "صفحة الكتاب", Modifier.testTag("to_book")) { more = false; nav.go(Screen.BookPage(s.id)) }
        ActionRow(Icons.Settings, "رتّب أزرار القارئ", Modifier.testTag("to_tools")) { more = false; tools = true }
    } }
    if (tools) ToolsSheet(p) { tools = false }
}

/** One page: fits the screen, grows under two fingers or a double touch, and keeps the nail on its line. */
@Composable
private fun PdfPageView(pdf: PdfPages, index: Int, crop: Boolean, filter: ColorFilter?, night: Boolean, nail: Float?, current: Boolean, onZoomed: (Boolean) -> Unit, map: PageMap?, marks: List<Spot>, voice: List<Spot>, marker: Boolean, onMark: (IntRange) -> Unit, onTap: (Float, Float) -> Unit, onTurn: (Int) -> Unit, rtl: Boolean, onLongPress: (Float) -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        LaunchedEffect(current) { if (!current) { zoom = 1f; pan = Offset.Zero } }
        LaunchedEffect(zoom > 1f) { onZoomed(zoom > 1f) }
        val sharp = zoom > 1.2f
        // drawn again with more detail when it is zoomed; the small one stays until it is ready
        val img by produceState<PageImage?>(null, index, crop, sharp) { runCatching { pdf.render(index, (w * if (sharp) 2f else 1f).toInt().coerceIn(400, 2600), crop) }.onSuccess { value = it } }
        val page = img ?: return@BoxWithConstraints Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.onSurfaceVariant) }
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
        val tap by rememberUpdatedState(onTap); val hold by rememberUpdatedState(onLongPress); val drawn by rememberUpdatedState(onMark); val where by rememberUpdatedState(map)
        var stroke by remember { mutableStateOf<IntRange?>(null) }; var markFrom by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize()
            .pointerInput(page, w, h, marker) {
                // the marker: a finger drawn over a line, as with a pen
                if (marker) detectDragGestures(onDragStart = { markFrom = it; stroke = null }, onDragEnd = { stroke?.let { drawn(it) }; stroke = null }, onDragCancel = { stroke = null }) { ch, _ -> ch.consume()
                    val from = markFrom; stroke = where?.stroke(across(from.x), height(from.y), across(ch.position.x), height(ch.position.y)) }
            }
            .pointerInput(page, w, h, marker) { detectTapGestures(onTap = { tap(across(it.x), height(it.y)) }, onDoubleTap = { if (zoom > 1f) home() else zoomTo(2.2f, it) }, onLongPress = if (marker) null else { at -> hold(height(at.y)) }) }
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
                    // on light paper a pen darkens what it covers and the letters stay; on dark paper it is a thin light over them
                    fun pen(l: List<Spot>, color: Color, strong: Float) = l.forEach { x ->
                        val a = Offset(page.toSeenX(x.left) * size.width, page.toSeen(x.top) * size.height); val b = Offset(page.toSeenX(x.right) * size.width, page.toSeen(x.bottom) * size.height); val pad = 2.dp.toPx()
                        drawRoundRect(color.copy(alpha = if (night) strong * .45f else strong), Offset(a.x - pad, a.y - pad / 2), Size(b.x - a.x + 2 * pad, b.y - a.y + pad), CornerRadius((b.y - a.y) * .18f), blendMode = if (night) BlendMode.SrcOver else BlendMode.Multiply)
                    }
                    pen(voice, Color(0xFFCFA277), .5f); pen(marks, Color(MARKER), .8f); stroke?.let { s -> pen(map?.spots(s.first, s.last + 1).orEmpty(), Color(MARKER), .5f) }
                    if (nail != null) {
                        val y = page.toSeen(nail) * size.height; val red = Color(PageTextView.NAIL)
                        drawRect(red.copy(alpha = 0.8f), Offset(0f, y), Size(size.width, 2.dp.toPx())); drawCircle(red, 6.dp.toPx(), Offset(size.width - 10.dp.toPx(), y))
                    }
                }.testTag("pdf_page_$index"), contentScale = ContentScale.FillBounds, colorFilter = filter)
        }
    }
}
