package com.imjeex.masar.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imjeex.masar.app
import com.imjeex.masar.App
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.pdf.Chapter
import com.imjeex.masar.pdf.Chapters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One book: it stands there to be turned round and opened, with how far he is in it and what can be done with it. */
@Composable
fun BookPage(id: Long, all: All, m: Moment, app: App, nav: Nav, tell: (String) -> Unit) {
    val lib = all.library; val b = lib.book(id) ?: return LaunchedEffect(Unit) { if (nav.top == Screen.BookPage(id)) nav.back() }
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }; var deleting by remember { mutableStateOf(false) }; var list by remember { mutableStateOf(false) }; var ending by remember { mutableStateOf(false) }; var placing by remember { mutableStateOf(false) }
    val here = isHere(b)
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) app.bringIn(listOf(uri), waiting = b, tell = tell) }
    fun choose() { runCatching { file.launch(arrayOf("application/pdf")) }.onFailure { tell("ما لقيت مدير ملفات في الجوال") } }

    val mine = lib.highlights.filter { it.bookId == id }; val left = (b.pages - b.page).coerceAtLeast(0); val over = b.state == Book.DONE; val chapters = if (here) rememberChapters(b) else emptyList()
    val at = if (b.started) chapters?.let { Chapters.current(it, b.lastPage, b.lastOffset) } ?: -1 else -1
    val today = com.imjeex.masar.logic.Days.of(m.now, 0)
    val skin = rememberBookSkin(b, BackCover(b.percent, mine.maxByOrNull { it.createdAt }?.text.orEmpty(), listOfNotNull(
        if (b.state == Book.DONE) "خلصته" else if (!b.started) pagesCount(b.pages) else if (left == 0) "وصلت آخره" else "باقي ${pagesCount(left)}", if (b.lastOpenedAt > 0) "آخر قراءة: ${agoLabel(b.lastOpenedAt, today)}" else null)))

    Column(Modifier.fillMaxSize().testTag("book_page")) {
        TopBar("", { nav.back() }) { IconBtn(Icons.Pencil, "عدّل بيانات الكتاب", Modifier.testTag("edit_book"), c.secondary) { editing = true } }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp), Arrangement.spacedBy(GAP)) {
            Book3D(b, skin, { if (here) nav.carryOn(b) else choose() }, Modifier.fillMaxWidth().height(290.dp).testTag("book3d"))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(b.title, Modifier.testTag("book_title"), style = t.headlineMedium, color = c.secondary, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (b.author.isNotBlank()) Text(b.author, style = t.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            if (!here) Card(Modifier.fillMaxWidth()) {
                Text(if (b.hasFile) "ملف هالكتاب مو على جوالك. اختر ملفه (PDF)، ويرجع لك كل اللي حفظته عليه." else if (b.started && b.state != Book.DONE) "هالكتاب مكتوب باسمه بس، ووصلت فيه صفحة ${b.page}. اختر ملفه (PDF) وكمّل منها." else "هالكتاب مكتوب باسمه بس. اختر ملفه (PDF) وتقدر تقراه من هنا.", Modifier.testTag("no_file"), style = t.bodyLarge); MainButton("اختر ملفه", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("choose_file"), Icons.FileText) { choose() }
            } else Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (over) "قريته كامل" else if (b.started) "صفحة ${b.page} من ${b.pages}" else pagesCount(b.pages), Modifier.testTag("book_where"), style = t.titleMedium)
                        Text(if (over) (if (b.doneDay > 0) "خلصته ${com.imjeex.masar.logic.Days.dayDate(b.doneDay)}، " else "") + pagesCount(b.pages) else if (b.started) (if (left == 0) "وصلت آخره" else "باقي ${pagesCount(left)}") + (if (at >= 0 && chapters!![at].title.isNotEmpty()) "، ${chapters[at].title}" else "") else "ما بديت فيه للحين", style = t.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(percent(b.percent), Modifier.testTag("book_percent"), style = t.headlineSmall, color = c.secondary)
                }
                ChapterBar(b, chapters.orEmpty(), Modifier.padding(top = 10.dp).semantics { contentDescription = "قريت ${percent(b.percent)} من الكتاب" })
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
                    MainButton(if (over) "اقراه من جديد" else if (b.nailApart) "أكمل من المسمار، ${b.nail!!.page + 1}" else if (b.started) "أكمل القراءة" else "ابدأ القراءة", Modifier.weight(1f).testTag("read"), Icons.BookOpen) { if (over) nav.goTo(b, 0) else nav.carryOn(b) }
                    QuietButton("الفصول", Modifier.testTag("chapters")) { list = true }
                }
                if (b.nailApart && !over) TextButton({ nav.open(b) }, Modifier.fillMaxWidth().testTag("read_last")) { Text("أو من آخر صفحة وصلتها، ${b.page}", style = t.titleSmall, color = c.secondary) }
                // reading it once more: the way back to where that has come
                if (over && b.page in 2 until b.pages && all.life.readings.any { it.book == id && it.day > b.doneDay }) TextButton({ nav.open(b) }, Modifier.fillMaxWidth().testTag("read_again_on")) { Text("أو كمّل قراءتك الجديدة، صفحة ${b.page}", style = t.titleSmall, color = c.secondary) }
                if (b.text == Book.TAKING || b.text == Book.NOT_LOOKED) Text("أطلّع نص الكتاب من ملفه، ثواني ويجهز للتظليل وتكبير الخط.", Modifier.padding(top = 10.dp), style = t.bodySmall, color = c.onSurfaceVariant)
                if (b.text == Book.PICTURES) Text((if (remember(b.id, b.text) { app.library.gaveUp(id).exists() }) "ما قدرت أقرا نص الملف، فتقرا صفحاته مثل ما هي" else "ما لقيت نص في ملف الكتاب، فتقرا صفحاته مثل ما هي") + "، ومعها المسمار ولون الصفحة. الصوت والتظليل وحجم الخط تحتاج كتاب نصّي.", Modifier.padding(top = 10.dp).testTag("pictures"), style = t.bodySmall, color = c.onSurfaceVariant)
                if (b.text == Book.PICTURES) TextButton({ app.shelve { tryAgain(id) }.invokeOnCompletion { app.takeTexts() } }, Modifier.testTag("text_again")) { Text("افحص نص الكتاب مرة ثانية", style = t.titleSmall, color = c.secondary) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) { stateNames.forEach { (k, name) -> Chip(name, b.state == k, Modifier.testTag("set_$k")) { app.shelve { setState(id, k, m.today) } } } }
            val nail = b.nail
            if (nail != null && here && !over) InfoCard(Icons.Pin, "مسمارك هنا", "صفحة ${nail.page + 1}" + if (nail.inText && nail.snippet.isNotBlank()) "، «${oneLine(nail.snippet)}»" else "", Modifier.testTag("book_nail")) { nav.carryOn(b) }
            else if (b.lastSnippet.isNotBlank() && here && !over) InfoCard(Icons.Bookmark, "وقفت عند", "«${oneLine(b.lastSnippet)}»", Modifier.testTag("book_stop")) { nav.open(b) }
            val words = lib.words.count { it.bookId == id }
            if (mine.isNotEmpty() || words > 0) InfoCard(Icons.Highlighter, if (mine.isEmpty()) "مفردات هالكتاب" else marksCount(mine.size) + " من هالكتاب", if (mine.isEmpty()) wordsCount(words) else "آخرها ${agoLabel(mine.maxOf { it.createdAt }, today)}", Modifier.testTag("book_marks")) { nav.go(Screen.Kept(id)) }
            Card(Modifier.fillMaxWidth(), pad = 16) {
                val on = lib.shelves.firstOrNull { it.id == b.shelfId }
                ActionRow(Icons.FolderPlus, if (on != null) "على رف ${on.name}" else "حطّه على رف", Modifier.testTag("to_shelf"), if (on != null) "اضغط لو تبي تنقله" else null) { placing = true }
                if (b.state == Book.DONE) ActionRow(Icons.CalendarDays, "خلصته ${dayName(b.doneDay, m.today)}", Modifier.testTag("done_day"), "اضغط لو كان يوم ثاني") { ending = true }
                ActionRow(Icons.Trash2, "احذف الكتاب", Modifier.testTag("delete_book"), danger = true) { deleting = true }
            }
        }
    }

    if (placing) Sheet({ placing = false }, "place_sheet", "رف الكتاب") {
        var naming by remember { mutableStateOf(false) }; fun put(shelf: Long) { app.shelve { updateBook(id) { it.copy(shelfId = shelf) } }; placing = false }
        ShelfChips(lib, b.shelfId, "place", ::put) { naming = true }
        if (naming) AskLine("رف جديد", "اسم الرف", "", "أضفه", { naming = false }) { n -> scope.launch { put(app.library.addShelf(n)) } }
    }
    if (editing) EditBook(b, lib, app) { editing = false }
    if (ending) DayDialog(b.doneDay, { ending = false }) { d -> app.shelve { updateBook(id) { it.copy(doneDay = minOf(d, m.today)) } } }
    if (deleting) Ask("حذف «${b.title}»", "ينحذف من التطبيق مع تظليلاته ومفرداته. الملف الأصلي في جوالك ما ينلمس، وأيام قراءتك تبقى محسوبة.", "احذفه", { deleting = false }) { nav.forget(id); app.shelve { deleteBook(id) }; tell("انحذف «${b.title}»") }
    if (list) ChaptersSheet(b, chapters, b.lastPage, b.lastOffset, { list = false }) { ch -> list = false; nav.goTo(b, ch.page, ch.offset) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfChips(lib: Shelves, on: Long, tag: String, onPick: (Long) -> Unit, onNew: () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Chip("بدون رف", lib.shelves.none { it.id == on }, Modifier.testTag("${tag}_noshelf")) { onPick(0) }; lib.shelves.forEach { s -> Chip(s.name, on == s.id, Modifier.testTag("${tag}_shelf_${s.name}")) { onPick(s.id) } }; Chip("رف جديد", false, Modifier.testTag("${tag}_newshelf"), Icons.Plus, onNew)
}

@Composable
private fun EditBook(b: Book, lib: Shelves, app: App, close: () -> Unit) {
    val scope = rememberCoroutineScope(); var title by remember { mutableStateOf(b.title) }; var author by remember { mutableStateOf(b.author) }; var tags by remember { mutableStateOf(b.tags.joinToString("، ")) }; var lang by remember { mutableStateOf(b.language) }; var shelf by remember { mutableLongStateOf(b.shelfId) }; var color by remember { mutableIntStateOf(Math.floorMod(b.color, 8)) }
    var page by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var naming by remember { mutableStateOf(false) }
    fun covered(ok: Boolean) { if (ok) app.shelve { java.io.File(folder(b.id), "cover-big.png").delete(); updateBook(b.id) { it.copy(customCover = true, coverAt = Clock.now()) } }; note = if (ok) "تغيّر الغلاف" else "ما قدرت أغيّر الغلاف" }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) scope.launch { covered(withContext(Dispatchers.IO) { app.library.folder(b.id).mkdirs(); app.importer.coverFromPicture(uri, app.library.cover(b.id)) }) } }
    Sheet(close, "edit_sheet", "بيانات الكتاب") {
        val draft = LocalDraft.current
        Field(title, { title = it.cut(120) }, "اسم الكتاب", "edit_title"); Field(author, { author = it.cut(60) }, "المؤلف", "edit_author"); Field(tags, { tags = it.cut(120) }, "وسوم، بينها فاصلة", "edit_tags")
        Text("الرف", style = t.titleSmall, color = c.onSurfaceVariant)
        ShelfChips(lib, shelf, "edit", { shelf = it }) { naming = true }
        Text("لغة الكتاب", style = t.titleSmall, color = c.onSurfaceVariant); Segments(listOf("ar" to "عربي", "en" to "إنجليزي"), lang, "edit_lang", Modifier.fillMaxWidth()) { draft?.touched = true; lang = it }
        Text("لون الكعب", style = t.titleSmall, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { spines.forEachIndexed { i, r -> Box(Modifier.size(40.dp, 72.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.RadioButton, onClick = draft.touching { color = i }).semantics { contentDescription = "لون ${i + 1}" }.testTag("edit_color_$i"), Alignment.BottomCenter) { Image(painterResource(r), null, Modifier.size(if (color == i) 28.dp else 20.dp, if (color == i) 70.dp else 52.dp), contentScale = ContentScale.FillBounds) } } }
        if (b.hasFile) {
            Text("الغلاف", style = t.titleSmall, color = c.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCover(b, Modifier.width(80.dp).aspectRatio(.69f))
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { KeptAtOnce { Field(page, { page = digits(it).take(5) }, "رقم الصفحة اللي تبيها غلاف", "cover_page", number = true) }
                    QuietButton("خلّها الغلاف", Modifier.fillMaxWidth().testTag("cover_set"), enabled = (page.toIntOrNull() ?: 0) in 1..b.pages) { val p = page.toInt() - 1; scope.launch { covered(withContext(Dispatchers.IO) { runCatching { BookImporter.drawCover(app.library.pdf(b.id), app.library.cover(b.id), p) }.isSuccess }) } } }
            }
            QuietButton("صورة من الاستوديو", Modifier.fillMaxWidth(), Icons.Image) { runCatching { gallery.launch("image/*") }.onFailure { note = "ما لقيت معرض صور في الجوال" } }
            if (note.isNotEmpty()) Text(note, style = t.bodySmall, color = c.onSurfaceVariant)
        }
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("edit_save"), enabled = title.isNotBlank()) {
            app.shelve { updateBook(b.id) { it.copy(title = oneLine(title), author = oneLine(author), language = lang, shelfId = shelf, color = color, tags = tags.split(',', '،').map { x -> oneLine(x) }.filter { x -> x.isNotEmpty() }.distinct()) } }; close()
        }
    }
    if (naming) AskLine("رف جديد", "اسم الرف", "", "أضفه", { naming = false }) { n -> scope.launch { shelf = app.library.addShelf(n) } }
}

/** Every chapter with how much of it is read; the one he is in is marked. [page], [offset]: where he is. */
/** A small picture of one page of the book. */
@Composable
private fun PagePicture(b: Book, page: Int, modifier: Modifier) {
    val app = LocalContext.current.app; val w = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.roundToPx() }
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, b.id, page) { value = runCatching { com.imjeex.masar.pdf.Opening.pages(app.library.pdf(b.id)).use { it.render(page, w * 2).bitmap.asImageBitmap() } }.getOrNull() }
    Box(modifier.aspectRatio(.72f).clip(MaterialTheme.shapes.extraSmall).background(Color.White)) { img?.let { androidx.compose.foundation.Image(it, "صفحة ${page + 1}", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) } }
}

@Composable
fun ChaptersSheet(b: Book, list: List<Chapter>?, page: Int, offset: Int, close: () -> Unit, onGo: (Chapter) -> Unit) = Sheet(close, "chapters_sheet", "الفصول", scroll = false) {
    if (list == null) Text("أدوّر فصول الكتاب…", Modifier.padding(vertical = 16.dp), color = c.onSurfaceVariant)
    else if (list.isEmpty()) Text(if (b.text == Book.PICTURES) "الكتاب مصوّر وما في ملفه قائمة فصول." else "ما لقيت في الكتاب صفحة محتويات ولا عناوين فصول.", Modifier.padding(vertical = 16.dp).testTag("no_chapters"), style = t.bodyLarge, color = c.onSurfaceVariant)
    else {
        val cur = if (b.started) Chapters.current(list, page, offset) else -1
        LazyColumn(state = rememberLazyListState((cur - 2).coerceAtLeast(0)), verticalArrangement = Arrangement.spacedBy(4.dp)) { itemsIndexed(list) { i, ch ->
            val pct = if (b.state == Book.DONE) 100 else if (b.started) Chapters.percent(list, i, page, offset, b.pages) else 0
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(if (i == cur) c.surfaceContainer else Color.Transparent).clickable(role = Role.Button) { onGo(ch) }.padding(16.dp, 10.dp).testTag("chapter_$i"), Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // a title that is drawn as a picture is shown as it is drawn
                    if (ch.title.isEmpty()) PagePicture(b, ch.page, Modifier.width(64.dp).testTag("chapter_picture_$i"))
                    Column(Modifier.weight(1f)) {
                        if (ch.title.isEmpty()) Text("عنوان الفصل مرسوم كصورة في الكتاب", style = t.bodyMedium, color = c.onSurfaceVariant) else Text(ch.title, style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); if (ch.about.isNotEmpty()) Text(ch.about, style = t.bodyMedium, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis); Text("صفحة ${ch.page + 1}", style = t.bodySmall, color = c.onSurfaceVariant)
                    }
                    if (pct == 100) Icon(Icons.Check, "مقروء", tint = c.tertiary) else if (i == cur) Text(percent(pct), style = t.titleSmall, color = c.secondary)
                }
                if (i == cur) Bar(pct / 100f)
            }
        } }
    }
}
