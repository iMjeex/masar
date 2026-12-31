package com.imjeex.masar.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.imjeex.masar.app
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days

private enum class Kind { MARKS, WORDS, NAILS }

/** Everything he kept while reading: highlights, words and nails, from all his books or from one of them ([id]). */
@Composable
fun KeptPage(id: Long, all: Shelves, nav: Nav, say: Say) {
    val ctx = LocalContext.current; val of = id.takeIf { it != 0L }; var kind by rememberSaveable { mutableStateOf(Kind.MARKS) }
    val title = if (of == null) "المحفوظات" else all.book(id)?.title.orEmpty()
    Column(Modifier.fillMaxSize().testTag("kept")) {
        TopBar(title, { nav.back() }) {
            val text = when (kind) { Kind.MARKS -> Export.highlights(all, of); Kind.WORDS -> Export.words(all, of); Kind.NAILS -> "" }
            if (text.isNotEmpty()) IconBtn(Icons.Share2, "شاركها", Modifier.testTag("kept_share"), c.secondary) { shareText(ctx, (if (kind == Kind.MARKS) "تظليلات" else "مفردات") + if (of == null) " كتبي" else " $title", text) }
        }
        Segments(listOf(Kind.MARKS to "التظليلات", Kind.WORDS to "المفردات", Kind.NAILS to "المسامير"), kind, "kept", Modifier.fillMaxWidth().padding(EDGE, 8.dp)) { kind = it }
        when (kind) { Kind.MARKS -> MarksList(all, of, nav, say); Kind.WORDS -> WordsList(all, of, nav, say); Kind.NAILS -> NailsList(all, of, nav, say) }
    }
}

private val margins = PaddingValues(EDGE, 8.dp, EDGE, 24.dp)

@Composable
private fun MarksList(all: Shelves, of: Long?, nav: Nav, say: Say) {
    var tag by rememberSaveable { mutableStateOf<String?>(null) }; var edit by remember { mutableStateOf<Highlight?>(null) }; var card by remember { mutableStateOf<Highlight?>(null) }; var q by rememberSaveable { mutableStateOf("") }; val today = Days.of(Clock.now(), 0)
    val mine = all.highlights.filter { if (of == null) it.bookId > 0 else it.bookId == of }; val tags = mine.flatMap { it.tags }.distinct().sorted(); val on = tag?.takeIf { it in tags }
    // the book highlighted last comes first; inside a book, in the order of its pages
    val groups = mine.filter { (on == null || on in it.tags) && (q.isBlank() || it.text.contains(q.trim(), true) || it.note.contains(q.trim(), true)) }.groupBy { it.bookId }.toList().sortedByDescending { (_, l) -> l.maxOf { it.createdAt } }
    if (mine.isEmpty()) return Empty(Icons.Highlighter, "ما ظلّلت شي للحين", "وأنت تقرأ، شغّل قلم التظليل ومرّر إصبعك على السطر.")
    if (mine.size > 8) Field(q, { q = it }, "ابحث في تظليلاتك", "mark_search", Modifier.padding(horizontal = EDGE).padding(bottom = 8.dp))
    if (tags.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(8.dp)) { item { Chip("الكل", on == null) { tag = null } }; items(tags) { x -> Chip(x, on == x, Modifier.testTag("tag_$x")) { tag = if (on == x) null else x } } }
    LazyColumn(contentPadding = margins, verticalArrangement = Arrangement.spacedBy(GAP)) { groups.forEach { (book, l) ->
        val b = all.book(book) ?: return@forEach
        if (of == null) item(key = "head_$book") { Row(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("marks_of_${b.title}"), verticalAlignment = Alignment.CenterVertically) { CardTitle(b.title, Modifier.weight(1f)); Text(marksCount(l.size), style = t.bodySmall, color = c.onSurfaceVariant) } }
        items(l.sortedWith(compareBy({ it.page }, { it.start })), key = { it.id }) { h -> Card(Modifier.fillMaxWidth().testTag("mark"), { nav.goTo(b, h.page, h.start, h.end - h.start) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("صفحة ${h.page + 1}، ${agoLabel(h.createdAt, today)}", Modifier.weight(1f), style = t.bodySmall, color = c.onSurfaceVariant)
                Row(Modifier.offset(x = 12.dp)) { IconBtn(Icons.Quote, "بطاقة اقتباس", Modifier.testTag("quote"), c.onSurfaceVariant) { card = h }; IconBtn(Icons.Pencil, "ملاحظة ووسوم", Modifier.testTag("edit_mark"), c.onSurfaceVariant) { edit = h } }
            }
            Text(buildAnnotatedString { withStyle(SpanStyle(background = Color(MARKER).copy(alpha = .75f), color = Color(0xFF1A1A1A))) { append(h.text.trim()) } }, style = t.bodyLarge.copy(lineHeight = t.bodyLarge.lineHeight * 1.15f))
            if (h.note.isNotBlank()) Text(h.note, Modifier.padding(top = 8.dp), style = t.bodyMedium); if (h.tags.isNotEmpty()) Text(h.tags.joinToString("، "), Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant)
        } }
    } }
    edit?.let { MarkSheet(it, { edit = null }, say) }; card?.let { h -> QuoteSheet(h, all.book(h.bookId)) { card = null } }
}

/** Note and tags of a highlight. */
@Composable
fun MarkSheet(h: Highlight, close: () -> Unit, say: Say, onNew: ((note: String, tags: List<String>) -> Unit)? = null) {
    val app = LocalContext.current.app; var note by remember { mutableStateOf(h.note) }; var tags by remember { mutableStateOf(h.tags.joinToString("، ")) }
    Sheet(close, "mark_sheet", if (onNew != null) "ملاحظة جديدة" else "التظليل") {
        Text("«${oneLine(h.text)}»", style = t.bodyLarge, color = c.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Field(note, { note = it }, "ملاحظتك", "mark_note", lines = 3); Field(tags, { tags = it }, "وسوم، بينها فاصلة", "mark_tags")
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("mark_save")) {
            val l = tags.split(',', '،').map { oneLine(it) }.filter { it.isNotEmpty() }.distinct()
            if (onNew != null) onNew(note.trim(), l) else app.shelve { dao.highlight(h.id)?.let { now -> dao.putHighlights(listOf(now.copy(note = note.trim(), tags = l))) } }; close()
        }
        if (onNew == null) ActionRow(Icons.Trash2, "احذف التظليل", Modifier.testTag("mark_delete"), danger = true) { app.shelve { dao.deleteHighlight(h.id) }; close(); say("انحذف التظليل", "تراجع") { app.shelve { dao.putHighlights(listOf(h)) } } }
    }
}

@Composable
private fun WordsList(all: Shelves, of: Long?, nav: Nav, say: Say) {
    var edit by remember { mutableStateOf<Word?>(null) }; var q by rememberSaveable { mutableStateOf("") }; val mine = all.words.filter { if (of == null) it.bookId > 0 else it.bookId == of }
    if (mine.isEmpty()) return Empty(Icons.NotebookPen, "دفتر المفردات فاضي", "وأنت تقرأ، اضغط مطوّل على كلمة واختر «مفردة»، وتنحفظ هنا مع جملتها.")
    if (mine.size > 8) Field(q, { q = it }, "ابحث في مفرداتك", "word_search", Modifier.padding(horizontal = EDGE))
    LazyColumn(contentPadding = margins, verticalArrangement = Arrangement.spacedBy(GAP)) { items(mine.filter { q.isBlank() || it.word.contains(q.trim(), true) || it.meaning.contains(q.trim(), true) }, key = { it.id }) { w -> Card(Modifier.fillMaxWidth().testTag("word"), { edit = w }) {
        CardTitle(w.word); Text(w.meaning.ifBlank { "اكتب معناها" }, style = t.bodyLarge, color = if (w.meaning.isBlank()) c.onSurfaceVariant else c.onSurface)
        if (w.sentence.isNotBlank()) Text("«${oneLine(w.sentence)}»", Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant); Text("${all.book(w.bookId)?.title.orEmpty()}، صفحة ${w.page + 1}", Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant)
    } } }
    edit?.let { w -> WordSheet(w, { edit = null }, say) { all.book(w.bookId)?.let { nav.goTo(it, w.page) } } }
}

@Composable
fun WordSheet(w: Word, close: () -> Unit, say: Say, onGo: (() -> Unit)? = null) {
    val app = LocalContext.current.app; var word by remember { mutableStateOf(w.word) }; var meaning by remember { mutableStateOf(w.meaning) }
    Sheet(close, "word_sheet", if (onGo == null) "مفردة جديدة" else "المفردة") {
        val draft = LocalDraft.current; Field(word, { word = it }, "الكلمة", "word_word"); Field(meaning, { meaning = it }, "معناها", "word_meaning", lines = 2)
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("word_save")) { app.shelve { dao.putWords(listOf(w.copy(word = word.trim().ifBlank { w.word }, meaning = meaning.trim()))) }; close() }
        if (onGo != null) Column { ActionRow(Icons.BookOpen, "روح لصفحتها", Modifier.testTag("word_go")) { if (draft?.touched == true) draft.asking = true else { close(); onGo() } }; ActionRow(Icons.Trash2, "احذفها", Modifier.testTag("word_delete"), danger = true) { app.shelve { dao.deleteWord(w.id) }; close(); say("انحذفت «${w.word}»", "تراجع") { app.shelve { dao.putWords(listOf(w)) } } } }
    }
}

@Composable
private fun NailsList(all: Shelves, of: Long?, nav: Nav, say: Say) {
    val app = LocalContext.current.app; val nailed = (all.books + all.guests.filter { it.id == of }).filter { it.nail != null && (of == null || it.id == of) }.sortedByDescending { it.nail!!.at }
    if (nailed.isEmpty()) return Empty(Icons.Pin, "ما فيه مسامير", "ثبّت مسمار على السطر اللي وقفت عنده، وترجع له بضغطة.")
    LazyColumn(contentPadding = margins, verticalArrangement = Arrangement.spacedBy(GAP)) { items(nailed, key = { it.id }) { b -> val n = b.nail!!
        InfoCard(Icons.Pin, b.title, "صفحة ${n.page + 1}" + if (n.inText && n.snippet.isNotBlank()) "، «${oneLine(n.snippet)}»" else "", Modifier.testTag("nail"), 2, {
            IconBtn(Icons.X, "شيل المسمار", Modifier.offset(x = 17.dp).testTag("nail_out"), c.onSurfaceVariant) { app.shelve { setNail(b.id, null) }; say("شلت المسمار", "تراجع") { app.shelve { setNail(b.id, n) } } }
        }) { nav.carryOn(b) }
    } }
}
