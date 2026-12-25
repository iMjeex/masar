package com.imjeex.masar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import java.time.LocalDate

private val spines = listOf(R.drawable.spine_0, R.drawable.spine_1, R.drawable.spine_2, R.drawable.spine_3, R.drawable.spine_4, R.drawable.spine_5, R.drawable.spine_6, R.drawable.spine_7)
/** Letters that are read on each cloth. */
private val spineInk = listOf(0xFFFFF3E2, 0xFFFFF3E2, 0xFF3B2A1C, 0xFFFFF3E2, 0xFF3B2A1C, 0xFFFFF3E2, 0xFFFFF3E2, 0xFF3B2A1C).map { Color(it) }

/** Written from top to bottom, as on the back of a book. */
private fun Modifier.sideways() = layout { inner, k ->
    val p = inner.measure(Constraints(maxWidth = k.maxHeight, maxHeight = k.maxWidth)); layout(p.height, p.width) { p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = 90f } }
}

@Composable
fun BooksPage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) {
    val l = all.life; var edit by remember { mutableStateOf<Book?>(null) }; var new by remember { mutableStateOf(false) }; var log by remember { mutableStateOf<Book?>(null) }
    val reading = l.books.filter { it.state == Book.READING }; val done = l.books.filter { it.state == Book.DONE }.sortedBy { it.doneDay }; val want = l.books.filter { it.state == Book.WANT }
    val year = LocalDate.ofEpochDay(m.today).year; val from = LocalDate.of(year, 1, 1).toEpochDay()
    Page("books", "الكتب", if (l.books.isEmpty()) null else { val n = done.count { it.doneDay >= from }; val read = l.readings.filter { it.day >= from }.sumOf { it.pages }; if (n == 0 && read == 0) "ما سجّلت قراءة في $year للحين" else if (n == 0) "قريت ${pagesCount(read)} في $year" else "خلصت ${booksCount(n)} في $year، وقريت ${pagesCount(read)}" }, back) {
        items(reading, { it.id }) { b -> Card(Modifier.fillMaxWidth().testTag("reading_${b.title}")) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(b, Modifier.width(104.dp).clickable(role = Role.Button, onClickLabel = "عدّل") { edit = b })
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(b.title, Modifier.weight(1f), style = t.titleLarge, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis); IconButton({ edit = b }, Modifier.offset(x = 15.dp).testTag("edit_book_${b.title}")) { Icon(Icons.Pencil, "عدّل ${b.title}", Modifier.size(18.dp), tint = c.onSurfaceVariant) } }
                    if (b.author.isNotBlank()) Text(b.author, style = t.bodyMedium, color = c.onSurfaceVariant)
                    Bar(b.share); Text("صفحة ${b.page} من ${b.pages}", Modifier.testTag("page_${b.title}"), style = t.bodySmall, color = c.onSurfaceVariant)
                }
            }
            MainButton("سجّل صفحات", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("log_${b.title}"), Icons.BookOpen) { log = b }
        } }
        if (done.isNotEmpty() || l.books.isEmpty()) item { Card(Modifier.fillMaxWidth()) {
            CardTitle("رفّك"); if (done.isEmpty()) Text("كل كتاب تخلصه يوقف هنا على الرف.", style = t.bodyMedium, color = c.onSurfaceVariant)
            // eight on a board, the newest board first
            (if (done.isEmpty()) listOf(emptyList()) else done.chunked(8).reversed()).forEach { row -> Shelf(row) { edit = it } }
        } }
        if (want.isNotEmpty()) item { Card(Modifier.fillMaxWidth()) { CardTitle("أبغى أقراه"); want.forEach { b -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { edit = b }.padding(vertical = 6.dp).testTag("want_${b.title}")) { Text(b.title, style = t.titleMedium); if (b.author.isNotBlank()) Text(b.author, style = t.bodySmall, color = c.onSurfaceVariant) }
            TextButton({ app.saveBook(b.copy(state = Book.READING, startedDay = m.today)) }, Modifier.offset(x = 12.dp).testTag("begin_${b.title}")) { Text("ابدأه", style = t.titleSmall, color = c.tertiary) }
        } } } }
        item { QuietButton("أضف كتاب", Modifier.fillMaxWidth().testTag("add_book"), Icons.Plus) { new = true } }
    }
    if (new) BookSheet(null, l.books.size, m, app, say) { new = false }; edit?.let { b -> BookSheet(l.books.firstOrNull { it.id == b.id } ?: b, 0, m, app, say) { edit = null } }
    log?.let { b0 -> val b = l.books.firstOrNull { it.id == b0.id } ?: b0; Sheet({ log = null }, "log_sheet", "وصلت أي صفحة؟") {
        var at by rememberSaveable { mutableStateOf("${b.page}") }; val n = at.toIntOrNull() ?: 0
        Field(at, { at = digits(it).take(5) }, "الصفحة، من ${b.pages}", "log_page", number = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(5, 10, 20).forEach { k -> Chip("\u200E+$k", false, Modifier.testTag("log_$k")) { at = "${(n + k).coerceAtMost(b.pages)}" } }; Chip("خلصته", n >= b.pages, Modifier.testTag("log_all")) { at = "${b.pages}" } }
        if (n > b.pages) Text("الكتاب ${pagesCount(b.pages)} بس. لو غلط، عدّل عددها من القلم.", style = t.bodySmall, color = c.error)
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("log_save"), enabled = at.isNotBlank() && n <= b.pages && (n != b.page || n >= b.pages)) { val days = l.readings.filter { it.book == b.id }; app.readTo(b, n, m.today); say(if (n >= b.pages) "خلصت «${b.title}»، وصار على رفّك" else if (n > b.page) "انسجلت ${pagesCount(n - b.page)}" else "رجعت لصفحة $n", "تراجع") { app.unread(b, days) }; log = null }
    } }
}

@Composable
private fun Cover(b: Book, modifier: Modifier) = Box(modifier.aspectRatio(166f / 213f), Alignment.Center) {
    Image(painterResource(R.drawable.cover), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
    Text(b.title, Modifier.padding(start = 20.dp, end = 14.dp).semantics { contentDescription = "غلاف ${b.title}" }, style = t.titleMedium.copy(fontFamily = t.titleLarge.fontFamily), color = Color(0xFF4A3524), textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Shelf(row: List<Book>, onPick: (Book) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    Row(Modifier.fillMaxWidth().height(158.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(1.dp), Alignment.Bottom) {
        row.forEach { b -> val i = Math.floorMod(b.color, 8); Box(Modifier.weight(1f, false).width(38.dp).height((112 + (b.pages.coerceIn(80, 600) - 80) * 44 / 520).dp).clickable(role = Role.Button, onClickLabel = b.title) { onPick(b) }.testTag("spine_${b.title}"), Alignment.Center) {
            Image(painterResource(spines[i]), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds); Text(b.title, Modifier.sideways().padding(horizontal = 24.dp), style = t.labelSmall, color = spineInk[i], maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
    }
    Image(painterResource(R.drawable.shelf), null, Modifier.fillMaxWidth().height(18.dp).graphicsLayer { translationY = -2f }, contentScale = ContentScale.FillBounds)
}

@Composable
private fun BookSheet(b: Book?, count: Int, m: Moment, app: App, say: Say, close: () -> Unit) = Sheet(close, "book_sheet", if (b == null) "كتاب جديد" else "عدّل الكتاب") {
    var title by rememberSaveable { mutableStateOf(b?.title.orEmpty()) }; var author by rememberSaveable { mutableStateOf(b?.author.orEmpty()) }; var pages by rememberSaveable { mutableStateOf(b?.pages?.toString().orEmpty()) }; var color by rememberSaveable { mutableIntStateOf(b?.color ?: count % 8) }; var state by rememberSaveable { mutableIntStateOf(b?.state ?: Book.READING) }; var saved by remember { mutableStateOf(false) }; var at by rememberSaveable { mutableStateOf("") }; var end by rememberSaveable { mutableLongStateOf(b?.doneDay?.takeIf { it > 0 } ?: m.today) }; var picking by remember { mutableStateOf(false) }
    Field(title, { title = it.cut(60) }, "اسم الكتاب", "book_title"); Field(author, { author = it.cut(40) }, "المؤلف (اختياري)", "book_author"); Field(pages, { pages = digits(it).take(5) }, "كم صفحة؟", "book_pages", number = true)
    if (b?.state != Book.DONE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("أقراه الحين", state == Book.READING, Modifier.testTag("book_now")) { state = Book.READING }; Chip("بعدين", state == Book.WANT, Modifier.testTag("book_want")) { state = Book.WANT }; if (b == null) Chip("خلصته", state == Book.DONE, Modifier.testTag("book_done")) { state = Book.DONE } }
    else Chip("ما خلصته للحين", state == Book.READING, Modifier.testTag("book_again")) { state = if (state == Book.READING) Book.DONE else Book.READING }
    if (state == Book.DONE) SettingRow(Icons.CalendarDays, "خلصته يوم", null, dayName(end, m.today), Modifier.testTag("book_end")) { picking = true }
    if (state == Book.READING && b?.state != Book.READING) Field(at, { at = digits(it).take(5) }, if (b == null) "وصلت أي صفحة؟ (اختياري)" else "وصلت أي صفحة؟", "book_at", number = true)
    if (picking) DayDialog(end, { picking = false }) { end = minOf(it, m.today) }
    Text("لون الكعب", style = t.titleSmall, color = c.onSurfaceVariant)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { spines.forEachIndexed { i, r -> Box(Modifier.size(40.dp, 72.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.RadioButton) { color = i }.semantics { contentDescription = "لون ${i + 1}" }, Alignment.BottomCenter) { Image(painterResource(r), null, Modifier.size(if (color == i) 28.dp else 20.dp, if (color == i) 70.dp else 52.dp), contentScale = ContentScale.FillBounds) } } }
    val n = pages.toIntOrNull() ?: 0; val here = at.toIntOrNull() ?: 0; val again = b?.state == Book.DONE && state == Book.READING
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("book_save"), enabled = title.isNotBlank() && n > 0 && here < n && (!again || at.isNotBlank())) {
        if (!saved) {
            saved = true; val o = b ?: Book(Ids.next(), "", "", 0, 0, 0, state)
            // a book that turns out longer than it was is not finished after all, unless it already stands on the shelf
            val page = if (state == Book.DONE || again) n else if (at.isNotBlank()) here else o.page.coerceAtMost(n)
            app.saveBook(o.copy(title = title.trim(), author = author.trim(), pages = n, page = page, color = color, state = state, startedDay = if (state != Book.WANT && o.startedDay == 0L) m.today else o.startedDay, doneDay = if (state == Book.DONE) end else 0)); if (again) app.readTo(o, here, m.today); close()
        }
    }
    if (b != null) { var sure by remember { mutableStateOf(false) }; TextButton({ sure = true }, Modifier.fillMaxWidth().testTag("book_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذف الكتاب", style = t.labelLarge, color = c.error) }
        if (sure) Ask("تحذف «${b.title}»؟", "ينحذف مع الصفحات اللي سجلتها له.", "احذفه", { sure = false }) { app.dropBook(b); close(); say("انحذف «${b.title}»", null) {} } }
}
