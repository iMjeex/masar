package com.imjeex.masar.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.reader.PdfReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What the phone's own list of files is asked for. */
val BOOK_FILES = arrayOf("application/pdf", "application/epub+zip", "application/x-epub+zip", "application/octet-stream")
val spines = listOf(R.drawable.spine_0, R.drawable.spine_1, R.drawable.spine_2, R.drawable.spine_3, R.drawable.spine_4, R.drawable.spine_5, R.drawable.spine_6, R.drawable.spine_7)
/** Letters that are read on each cloth. */
private val spineInk = listOf(0xFFFFF3E2, 0xFFFFF3E2, 0xFF3B2A1C, 0xFFFFF3E2, 0xFF3B2A1C, 0xFFFFF3E2, 0xFFFFF3E2, 0xFF3B2A1C).map { Color(it) }
val stateNames = listOf(Book.READING to "أقراه", Book.WANT to "بقراه", Book.DONE to "قريته")

/** Written from top to bottom, as on the back of a book. */
private fun Modifier.sideways() = layout { inner, k ->
    val p = inner.measure(Constraints(maxWidth = k.maxHeight, maxHeight = k.maxWidth)); layout(p.height, p.width) { p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = 90f } }
}

/** Puts files on a shelf one after the other, and says how it went. [waiting]: the book these pages belong to, when it is here already. */
fun App.bringIn(uris: List<Uri>, shelf: Long = 0, waiting: Book? = null, tell: (String) -> Unit, then: (Book) -> Unit = {}) = scope.launch(Dispatchers.Main) {
    if (uris.isEmpty()) return@launch
    tell(if (uris.size == 1) "أجهّز الكتاب" else "أجهّز ${booksCount(uris.size)}")
    val got = uris.map { importer.add(it, shelf, waiting) }; takeTexts()
    val new = got.filterIsInstance<Added.New>().map { it.book }; val old = got.filterIsInstance<Added.Already>(); val had = old.map { it.book }; val bad = got.filterIsInstance<Added.Failed>()
    tell(listOfNotNull(
        when { new.size == 1 -> if (waiting != null) "وصل ملف «${new[0].title}»" else "انضاف «${new[0].title}»"; new.isNotEmpty() -> "انضافت ${booksCount(new.size)}"; else -> null },
        when { had.size == 1 -> old[0].let { x -> if (x.back) "رجع ملف «${x.book.title}»، وكل اللي حفظته عليه" else "«${x.book.title}» عندك من قبل" + if (x.moved) "، ونقلته لهالرف" else "" }; had.isNotEmpty() -> old.count { it.back }.let { n -> listOfNotNull(if (n > 0) "رجعت ملفات ${booksCount(n)}" else null, if (n < had.size) "${booksCount(had.size - n)} عندك من قبل" else null).joinToString("، و") }; else -> null },
        bad.firstOrNull()?.let { if (uris.size == 1) "ما انضاف. ${it.why}" else when (bad.size) { 1 -> "ملف ما انضاف"; 2 -> "ملفين ما انضافوا"; else -> "${bad.size} ملفات ما انضافت" } + ". ${it.why}" },
    ).joinToString("\n"))
    // shown in one language only, a book in the other one would seem lost
    if (new.any { it.language != all.value.read.lang }) shelve { prefs { it.copy(lang = "") } }
    if (uris.size == 1) (new + had).firstOrNull()?.let(then)
}

/** Opens a file of another app to be looked into. One that he has already is opened as his own. */
fun App.peek(uri: Uri, tell: (String) -> Unit, then: (Book) -> Unit) = scope.launch(Dispatchers.Main) {
    tell("أفتح الكتاب"); when (val got = importer.add(uri, guest = true)) {
        is Added.New -> { takeTexts(); all.first { it.library.book(got.book.id) != null }; then(got.book) }
        is Added.Already -> { takeTexts(); tell("هالكتاب عندك في كتبك"); then(got.book) }
        is Added.Failed -> tell("ما انفتح. ${got.why}")
    }
}

/** The same screen while only the place in it changes. */
private fun keyOf(s: Screen): Any = when (s) { is Screen.Pdf -> "pdf${s.serial}"; else -> s }

@Composable
fun BooksTab(all: All, m: Moment, app: App, nav: Nav, say: Say) {
    val lib = all.library; val tell: (String) -> Unit = { say(it, null) {} }; val list = rememberLazyListState()
    BackHandler(nav.stack.size > 1 || nav.top != Screen.Shelves) { nav.back() }; val places = rememberSaveableStateHolder()
    // a screen he left by going back begins at its top the next time; one that waits behind another is found as it was
    val open = remember { mutableSetOf<String>() }; SideEffect { val here = nav.stack.map { keyOf(it).toString() }; (open - here.toSet()).forEach { places.removeState(it); open.remove(it) }; open += here }
    val depth = remember { intArrayOf(nav.stack.size) }
    AnimatedContent(nav.top, transitionSpec = {
        val deeper = nav.stack.size >= depth[0]; depth[0] = nav.stack.size
        Flow.along(deeper)
    }, contentKey = ::keyOf, label = "book") { s -> places.SaveableStateProvider(keyOf(s).toString()) { when (s) {
        Screen.Shelves -> ShelvesPage(all, m, app, nav, list, say)
        is Screen.BookPage -> BookPage(s.id, all, m, app, nav, tell)
        is Screen.Pdf -> PdfReader(s, lib, nav, m.today, say)
        is Screen.Kept -> KeptPage(s.id, lib, nav, say)
    } } }
}

@Composable
private fun ShelvesPage(all: All, m: Moment, app: App, nav: Nav, list: LazyListState, say: Say) {
    val lib = all.library; val p = lib.prefs; val tell: (String) -> Unit = { say(it, null) {} }
    var state by rememberSaveable { mutableIntStateOf(-1) }; var query by rememberSaveable { mutableStateOf<String?>(null) }; var look by remember { mutableStateOf(false) }; var naming by remember { mutableStateOf(false) }
    var shelf by remember { mutableStateOf<Shelf?>(null) }; var target by rememberSaveable { mutableLongStateOf(0L) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> app.bringIn(l, target, tell = tell) { nav.go(Screen.BookPage(it.id)) } }
    fun add(to: Long = 0) { target = to; runCatching { pick.launch(BOOK_FILES) }.onFailure { tell("ما لقيت مدير ملفات في الجوال") } }

    val q = query?.trim().orEmpty(); val mine = lib.books.filter { p.lang.isEmpty() || it.language == p.lang }
    val seen = mine.filter { b -> (state < 0 || b.state == state) && (q.isEmpty() || (listOf(b.title, b.author) + b.tags).any { it.contains(q, true) }) }.let(lib::ordered)
    val groups = (lib.shelves + null).map { s -> s to seen.filter { it.shelfId == (s?.id ?: 0L) || (s == null && lib.shelves.none { x -> x.id == it.shelfId }) } }.filter { (s, l) -> l.isNotEmpty() || (s != null && state < 0 && q.isEmpty()) }.sortedBy { it.second.isEmpty() }
    /** He moved books on a shelf: that is an order of his own, and all shelves keep it from now on. */
    fun order(ids: List<Long>) { val was = p.order; val at = lib.books.associate { it.id to it.position }; val now = lib.ordered(lib.books).map { it.id }; app.shelve { orderBooks(now, ids) }; if (was != Order.MINE) say("صار ترتيب كتبك «ترتيبي»", "تراجع") { app.shelve { orderBack(was, at) } } }
    val moving = rememberMoving(groups.mapNotNull { it.first?.id }) { app.shelve { orderShelves(it) } }; val by = groups.associateBy { it.first?.id }
    // shelves with nothing on them stay below the others
    val order = rememberReorderableLazyListState(list) { from, to -> val id = { k: Any -> (k as? String)?.removePrefix("shelf_")?.toLongOrNull() }; val a = id(from.key); val b = id(to.key); if (a != null && b != null && by[a]?.second?.isEmpty() == by[b]?.second?.isEmpty()) moving.move(a, b) }
    val now = mine.filter { it.state == Book.READING && it.hasFile }.maxByOrNull { it.lastOpenedAt }
    val from = LocalDate.of(LocalDate.ofEpochDay(m.today).year, 1, 1).toEpochDay()

    BackHandler(query != null) { query = null }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("books"), list, PaddingValues(EDGE, 0.dp, EDGE, 24.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
        item(key = "head") {
            Column { Row { Box(Modifier.weight(1f)) { ScreenTitle("كتبي") }
                if (lib.books.isNotEmpty()) Row(Modifier.padding(top = titleDrop()).offset(x = 12.dp)) {
                    IconBtn(Icons.Plus, "أضف كتاب", Modifier.testTag("add_top"), c.secondary) { add() }
                    IconBtn(Icons.Bookmark, "المحفوظات", Modifier.testTag("kept_open"), c.secondary) { nav.go(Screen.Kept()) }
                    IconBtn(Icons.Search, "بحث", Modifier.testTag("search"), c.secondary) { query = if (query == null) "" else null }
                    IconBtn(Icons.ArrowUpDown, "العرض والترتيب", Modifier.testTag("look"), c.secondary) { look = true }
                } }
                if (lib.books.isNotEmpty()) RollingLine(yearOfReading(all, from), "year", Modifier.padding(bottom = 8.dp).testTag("year_line"), t.bodyMedium, c.onSurfaceVariant)
            }
        }
        if (lib.books.isEmpty()) { item(key = "empty") { Empty(Icons.BookOpen, "رفوفك فاضية", "أضف كتاب من ملفات جوالك (PDF أو EPUB)، وغلافه وصفحاته يجون معه.") { MainButton("أضف كتاب", Modifier.testTag("add_book"), Icons.Plus) { add() } } }; return@LazyColumn }
        if (query != null) item(key = "find") { val focus = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }; Field(query!!, { query = it }, "العنوان أو المؤلف أو الوسم", "search_field", Modifier.focusRequester(focus)) }
        if (now != null && state < 0 && q.isEmpty()) item(key = "now") { NowCard(now, { nav.go(Screen.BookPage(now.id)) }) { if (app.library.file(now.id).exists()) nav.carryOn(now) else nav.go(Screen.BookPage(now.id)) } }
        item(key = "states") { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { (listOf(-1 to "الكل") + stateNames).forEach { (k, name) -> Chip(name, state == k, Modifier.testTag("state_$k")) { state = k } } } }
        if (seen.isEmpty()) item(key = "none") { Text(if (q.isNotEmpty()) "ما لقيت كتاب فيه «$q»." else "ما عندك كتب هنا.", Modifier.padding(vertical = 24.dp), style = t.bodyLarge, color = c.onSurfaceVariant) }
        items((moving.ids + null).mapNotNull { by[it] }, key = { (s, _) -> "shelf_${s?.id}" }) { (s, l) -> ReorderableItem(order, "shelf_${s?.id}", enabled = s != null) { taken ->
            ShelfCard(s, l, p.look, alone = lib.shelves.isEmpty(), Modifier.held(taken), if (s == null) Modifier else Modifier.steps(moving, s.id).longPressDraggableHandle(onDragStarted = { moving.taken() }, onDragStopped = { moving.let() }), { shelf = s }, ::order, { nav.go(Screen.BookPage(it.id)) }) } }
        item(key = "add") { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MainButton("أضف كتاب", Modifier.fillMaxWidth().testTag("add_book"), Icons.Plus) { add() }
            ActionRow(Icons.FolderPlus, "رف جديد", Modifier.testTag("new_shelf"), if (lib.shelves.isEmpty()) "سمّه مثل: تاريخ، تطوير الذات، روايات" else null) { naming = true }
        } }
    }

    if (naming) AskLine("رف جديد", "اسم الرف", "", "أضفه", { naming = false }) { n -> app.shelve { addShelf(n) } }
    shelf?.let { s -> ShelfSheet(s, app, { add(s.id) }) { shelf = null } }
    if (look) LookSheet(p, app) { look = false }
}

private fun yearOfReading(all: All, from: Long): String {
    val year = LocalDate.ofEpochDay(from).year; val n = all.life.books.count { it.state == Book.DONE && it.doneDay >= from }; val l = all.life.readings.filter { it.day >= from }; val pages = l.sumOf { it.pages }; val time = l.sumOf { it.seconds }.toInt()
    if (n == 0 && pages == 0) return "ما بديت القراءة في $year للحين"
    return "سنة $year: " + listOfNotNull(if (n > 0) "خلصت ${booksCount(n)}" else null, if (pages > 0) "قريت ${pagesCount(pages)}" + (if (time >= 60) " في ${time(time)}" else "") else null).joinToString("، و")
}

/** The book he is in the middle of. */
@Composable
private fun NowCard(b: Book, onPage: () -> Unit, onRead: () -> Unit) = Card(Modifier.fillMaxWidth().testTag("now_${b.title}"), onPage) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(b, Modifier.width(92.dp).aspectRatio(.69f))
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(b.title, style = t.titleLarge, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis); if (b.author.isNotBlank()) Text(b.author, style = t.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ReadBar(b); Text("صفحة ${b.page} من ${b.pages}", Modifier.testTag("page_${b.title}"), style = t.bodySmall, color = c.onSurfaceVariant)
        }
    }
    MainButton(if (b.nailApart) "أكمل من المسمار، صفحة ${b.nail!!.page + 1}" else "أكمل القراءة", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("read_now"), Icons.BookOpen, onClick = onRead)
}

@Composable
private fun ShelfCard(s: Shelf?, l: List<Book>, look: Look, alone: Boolean, modifier: Modifier, handle: Modifier, onShelf: () -> Unit, onOrder: (List<Long>) -> Unit, onOpen: (Book) -> Unit) = Card(modifier.fillMaxWidth().testTag("shelf_${s?.name ?: "none"}")) {
    // the whole head opens the shelf's own menu; books on no shelf have none
    Row(Modifier.fillMaxWidth().then(if (s != null) Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "خيارات الرف", onClick = onShelf).then(handle) else Modifier).heightIn(min = 48.dp).testTag("head_${s?.name ?: "none"}"), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(s?.name ?: if (alone) "رفّك" else "بدون رف", Modifier.weight(1f)); Text(if (l.isEmpty()) "فاضي" else booksCount(l.size), style = t.bodySmall, color = c.onSurfaceVariant)
        if (s != null) Icon(Icons.EllipsisVertical, null, Modifier.padding(start = 8.dp).offset(x = 8.dp).size(20.dp), tint = c.onSurfaceVariant)
    }
    if (l.isEmpty()) return@Card
    val moving = rememberMoving(l.map { it.id }, onOrder); val by = l.associateBy { it.id }; val shown = moving.ids.mapNotNull { by[it] }
    when (look) {
        Look.COVERS -> Box(Modifier.fillMaxWidth()) {
            val row = rememberLazyListState(); val order = rememberReorderableLazyListState(row) { from, to -> moving.move(from.key, to.key) }
            LazyRow(Modifier.fillMaxWidth().fadeEnd { row.canScrollForward }, row, PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { items(shown, { it.id }) { b -> ReorderableItem(order, b.id) { taken ->
                CoverTile(b, Modifier.held(taken).steps(moving, b.id).longPressDraggableHandle(onDragStarted = { moving.taken() }, onDragStopped = { moving.let() })) { onOpen(b) } } } }
        }
        Look.SPINES -> { val grid = rememberLazyGridState(); val order = rememberReorderableLazyGridState(grid) { from, to -> moving.move(from.key, to.key) }; val rows = (shown.size + 7) / 8; val line = c.outline
            // spines stand on something
            LazyVerticalGrid(GridCells.Fixed(8), Modifier.fillMaxWidth().padding(top = 8.dp).height(166.dp * rows).drawBehind { for (i in 0 until rows) { val y = (166.dp * i + 158.dp).toPx(); drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) } }, grid, userScrollEnabled = false) {
                items(shown, { it.id }) { b -> ReorderableItem(order, b.id) { taken -> Box(Modifier.fillMaxWidth().height(166.dp).padding(bottom = 8.dp), Alignment.BottomCenter) { Spine(b, Modifier.held(taken).steps(moving, b.id).longPressDraggableHandle(onDragStarted = { moving.taken() }, onDragStopped = { moving.let() })) { onOpen(b) } } } } } }
        Look.LIST -> ReorderableColumn(shown, { from, to -> moving.taken(); moving.move(shown[from].id, shown[to].id); moving.let() }) { _, b, taken -> key(b.id) { ReorderableItem { BookRow(b, Modifier.held(taken).steps(moving, b.id).longPressDraggableHandle()) { onOpen(b) } } } }
    }
}

/** How much of a book he has read, as a bar and its number: together wherever a book is shown. */
@Composable
fun ReadBar(b: Book, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Bar(b.share, Modifier.weight(1f)); Text(percent(b.percent), Modifier.testTag("read_${b.title}"), style = t.labelMedium, color = c.secondary, maxLines = 1)
}

/** How the book stands, in a word; null while it is being read. */
@Composable
fun says(b: Book): String? = when { b.state == Book.DONE -> "قريته"; !isHere(b) -> "ينتظر ملفه"; b.started -> null; else -> pagesCount(b.pages) }

/** A cover: a touch opens the book's page, a long press takes it to another place. */
@Composable
private fun CoverTile(b: Book, modifier: Modifier, onOpen: () -> Unit) = Column(modifier.width(103.dp).clickable(role = Role.Button, onClick = onOpen).testTag("book_${b.title}")) {
    BookCover(b, Modifier.fillMaxWidth().height(149.dp).shadow(5.dp, MaterialTheme.shapes.extraSmall), t.titleSmall)
    Text(b.title, Modifier.padding(top = 10.dp), style = t.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val word = says(b); if (word != null) Text(word, style = t.bodySmall, color = if (b.state == Book.DONE) c.tertiary else c.onSurfaceVariant, maxLines = 1) else ReadBar(b)
}

@Composable
private fun Spine(b: Book, modifier: Modifier, onOpen: () -> Unit) { val i = Math.floorMod(b.color, 8)
    Box(modifier.width((30 + (b.pages.coerceIn(80, 600) - 80) * 14 / 520).dp).height((120 + (b.pages.coerceIn(80, 600) - 80) * 36 / 520).dp).clickable(role = Role.Button, onClickLabel = b.title, onClick = onOpen).testTag("book_${b.title}"), Alignment.Center) {
        Image(painterResource(spines[i]), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds); OneLine(b.title, t.labelSmall, spineInk[i], Modifier.sideways().padding(horizontal = 20.dp))
    }
}

@Composable
private fun BookRow(b: Book, modifier: Modifier, onOpen: () -> Unit) = Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onOpen).padding(vertical = 8.dp).testTag("book_${b.title}"), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    BookCover(b, Modifier.width(54.dp).aspectRatio(.69f), t.labelSmall)
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(b.title, style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); if (b.author.isNotBlank()) Text(b.author, style = t.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val word = says(b); Text(word ?: "صفحة ${b.page} من ${b.pages}", style = t.bodySmall, color = if (b.state == Book.DONE) c.tertiary else c.onSurfaceVariant); if (word == null) ReadBar(b)
    }
}

@Composable
private fun ShelfSheet(s: Shelf, app: App, onAdd: () -> Unit, close: () -> Unit) {
    var rename by remember { mutableStateOf(false) }; var remove by remember { mutableStateOf(false) }
    Sheet(close, "shelf_sheet", "رف ${s.name}") { Column {
        ActionRow(Icons.Plus, "أضف كتاب لهذا الرف", Modifier.testTag("shelf_add")) { close(); onAdd() }
        ActionRow(Icons.Pencil, "غيّر الاسم", Modifier.testTag("shelf_rename")) { rename = true }
        ActionRow(Icons.Trash2, "احذف الرف", Modifier.testTag("shelf_remove"), "الكتب تبقى عندك بدون رف", danger = true) { remove = true }
    } }
    if (rename) AskLine("اسم الرف", "الاسم", s.name, "احفظ", { rename = false; close() }) { n -> app.shelve { dao.putShelves(listOf(s.copy(name = n))) } }
    if (remove) Ask("حذف رف «${s.name}»", "الكتب اللي فيه تبقى في مكتبتك.", "احذفه", { remove = false; close() }) { app.shelve { dropShelf(s.id) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookSheet(p: ReadPrefs, app: App, close: () -> Unit) = Sheet(close, "look_sheet", "العرض والترتيب") {
    fun set(f: (ReadPrefs) -> ReadPrefs) { app.shelve { prefs(f) } }
    Text("شكل الرفوف", style = t.titleSmall, color = c.onSurfaceVariant); Segments(listOf(Look.COVERS to "أغلفة", Look.SPINES to "كعوب", Look.LIST to "قائمة"), p.look, "view", Modifier.fillMaxWidth()) { v -> set { it.copy(look = v) } }
    Text("الترتيب", style = t.titleSmall, color = c.onSurfaceVariant); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Order.MINE to "ترتيبي", Order.READ to "آخر قراءة", Order.ADDED to "الأجدد", Order.NAME to "الاسم", Order.PROGRESS to "التقدّم").forEach { (v, name) -> Chip(name, p.order == v, Modifier.testTag("order_$v")) { set { it.copy(order = v) } } } }
    Text("اضغط على الكتاب أو اسم الرف مطوّل واسحبه للمكان اللي تبيه.", style = t.bodySmall, color = c.onSurfaceVariant)
    Text("لغة الكتب", style = t.titleSmall, color = c.onSurfaceVariant); Segments(listOf("" to "الكل", "ar" to "عربية", "en" to "إنجليزية"), p.lang, "lang", Modifier.fillMaxWidth()) { v -> set { it.copy(lang = v) } }
    var credits by remember { mutableStateOf(false) }; ActionRow(Icons.Info, "حقوق المواد المستخدمة", Modifier.testTag("credits")) { credits = true }
    if (credits) Sheet({ credits = false }, "credits_sheet", "حقوق المواد المستخدمة") { CREDITS.forEach { (name, by) -> Column { Text(name, style = t.titleSmall); Text(by, style = t.bodySmall, color = c.onSurfaceVariant) } } }
}

private val CREDITS = listOf(
    "أصوات القراءة: نموذج (Phonon 40M Arabic) من (Gradium)" to "رخصة (CC BY-NC 4.0): للاستخدام غير التجاري، بدون تعديل. creativecommons.org/licenses/by-nc/4.0. مشغّله (xn-ptts) برخصة (MIT / Apache-2.0)، والأصوات الستة (Apache-2.0)",
    "المطر (alex36917) والبحر (Luftrum)" to "رخصة (CC BY) من (freesound.org)، مقصوصة ومعدّلة المستوى، عن طريق مشروع (Blanket)",
    "العصافير (kvgarlic) والريح (felix.blume)" to "رخصة (CC0)، عن طريق مشروع (Blanket)",
    "نار الحطب (ezwa) والليل (Lisa Redfern)" to "ملك عام، عن طريق مشروع (Blanket)",
    "الخطوط: أميري، شهرزاد، وزير، مركزي، (Literata)" to "رخصة (SIL Open Font License 1.1)",
    "قائمة الكلمات اللي تصحّح قراءة الكتب: (wordfreq) من (Robyn Speer)" to "رخصة (CC BY-SA 4.0): كلمات مختارة منها ومحوّلة لصيغة أصغر، وتبقى بنفس الرخصة. creativecommons.org/licenses/by-sa/4.0",
    "ترتيب الكتب والعادات بالإصبع: (Reorderable) من (Calvin Liang)" to "رخصة (Apache-2.0)",
    "الأيقونات (Lucide)" to "رخصة (ISC)",
    "قارئ ملفات الكتب (PdfiumAndroid)" to "رخصة (Apache-2.0 / BSD)",
)
