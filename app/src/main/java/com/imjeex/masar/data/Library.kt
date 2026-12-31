package com.imjeex.masar.data

import android.app.ApplicationExitInfo
import android.content.Context
import androidx.room3.withWriteTransaction
import com.imjeex.masar.epub.Epub
import com.imjeex.masar.epub.EpubPages
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.pdf.PlainCopy
import com.imjeex.masar.pdf.TextLayer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import java.io.File
import kotlin.math.abs

/** Everything that is done with books. Each change is one transaction: it happens whole or not at all. */
class Library(private val db: MasarDb, val filesDir: File) {
    val dao = db.booksDao()

    // ---------- files
    fun folder(id: Long) = File(File(filesDir, "books"), "$id")
    /** The book itself: a PDF, or an EPUB. */
    fun file(id: Long) = File(folder(id), "book.epub").takeIf { it.exists() } ?: File(folder(id), "book.pdf")
    fun cover(id: Long) = File(folder(id), "cover.png")

    // ---------- books
    suspend fun updateBook(id: Long, change: (Book) -> Book) = db.withWriteTransaction { dao.book(id)?.let { dao.putBook(change(it)) }; Unit }

    /** Removes the book with its text, marks and words. The days it was read stay in the year's count. */
    suspend fun deleteBook(id: Long) {
        db.withWriteTransaction { dao.dropBook(id); dao.dropPages(id); dao.dropHighlights(id); dao.dropWords(id); dao.dropFixes("$FIXES$id") }
        folder(id).deleteRecursively()
    }

    /** He opened it: from now on it is a book he is reading. */
    suspend fun opened(id: Long, day: Long) = updateBook(id) { val b = it.copy(lastOpenedAt = Clock.now()); if (b.state == Book.WANT) b.copy(state = Book.READING, startedDay = if (b.startedDay == 0L) day else b.startedDay) else b }
    suspend fun setState(id: Long, state: Int, day: Long) = updateBook(id) { b -> if (b.state == state) b else b.copy(state = state, startedDay = if (state != Book.WANT && b.startedDay == 0L) day else b.startedDay, doneDay = if (state == Book.DONE) day else 0) }

    // ---------- shelves
    suspend fun addShelf(name: String): Long = db.withWriteTransaction { val l = dao.shelfList(); l.firstOrNull { it.name == name }?.id ?: Ids.next().also { dao.putShelves(listOf(Shelf(it, name, (l.maxOfOrNull { s -> s.position } ?: -1) + 1))) } }
    /** The shelves in the order he put them in. Those that were not in sight keep their places among them. */
    suspend fun orderShelves(ids: List<Long>) = db.withWriteTransaction { val list = dao.shelfList(); val by = list.associateBy { it.id }; dao.putShelves(placed(list.map { it.id }, ids).mapIndexed { i, id -> by.getValue(id).copy(position = i) }) }
    /** His books in his own order: [all] as they stand now, [ids] those of them he has moved among each other. */
    suspend fun orderBooks(all: List<Long>, ids: List<Long>) = db.withWriteTransaction {
        val have = db.dao().bookList().associateBy { it.id }; val list = all.filter { it in have }; db.dao().putBooks(placed(list + have.keys.filter { it !in list }, ids.filter { it in have }).mapIndexed { i, id -> have.getValue(id).copy(position = i) })
        prefs { it.copy(order = Order.MINE) }
    }
    /** Back to how they were ordered before. */
    suspend fun orderBack(was: Order, positions: Map<Long, Int>) = db.withWriteTransaction { db.dao().putBooks(db.dao().bookList().mapNotNull { b -> positions[b.id]?.let { b.copy(position = it) } }); prefs { it.copy(order = was) } }
    suspend fun dropShelf(id: Long) = db.withWriteTransaction { dao.offShelf(id); dao.deleteShelf(id) }

    // ---------- a book he only looks into
    /** Its number is below zero: it stands on no shelf, counts nowhere, and goes when he leaves it. */
    suspend fun dropGuests(but: Long = 0) { dao.guests().filter { it.id != but }.forEach { deleteBook(it.id); dao.dropReadings(it.id) }; File(filesDir, "books").listFiles { x -> x.name.startsWith("-") && x.name != "$but" }?.forEach { it.deleteRecursively() } }
    /** He keeps it: it is a book of his from now on, with all that he did in it. */
    suspend fun keepGuest(id: Long, shelfId: Long): Book? { val to = -id
        if (!folder(id).renameTo(folder(to))) { folder(id).copyRecursively(folder(to), true); folder(id).deleteRecursively() }
        return db.withWriteTransaction { val b = dao.book(id) ?: return@withWriteTransaction null; val now = b.copy(id = to, shelfId = shelfId, addedAt = Clock.now(), position = front()); dao.putBook(now); dao.dropBook(id)
            dao.movePages(id, to); dao.moveHighlights(id, to); dao.moveWords(id, to); dao.moveReadings(id, to); now } }
    /** A new book stands before the others. */
    suspend fun front() = (db.dao().bookList().minOfOrNull { it.position } ?: 1) - 1

    // ---------- choices and what was read
    suspend fun prefs(change: (ReadPrefs) -> ReadPrefs) = db.withWriteTransaction {
        val old = ReadPrefs.of(db.dao().settingList()); val was = old.rows().toSet(); db.dao().putSettings(change(old).rows().filter { it !in was })
    }
    suspend fun addReading(bookId: Long, seconds: Long, pages: Int, day: Long) {
        if (seconds <= 0 && pages <= 0) return
        // one that he has just kept has its new number already
        db.withWriteTransaction { val id = if (bookId < 0 && dao.book(bookId) == null) (if (dao.book(-bookId) == null) return@withWriteTransaction else -bookId) else bookId; val old = dao.readingOn(day, id); dao.putReading(old?.copy(seconds = old.seconds + seconds, pages = old.pages + pages) ?: Reading(Ids.next(), id, day, pages, seconds)) }
    }

    // ---------- marks
    /** Highlights [start, end). Over words already highlighted it joins them into one instead of stacking a second. */
    suspend fun highlight(bookId: Long, page: Int, start: Int, end: Int, note: String = "", words: String? = null): Highlight? = db.withWriteTransaction {
        val text = dao.pageText(bookId, page) ?: return@withWriteTransaction null
        val at = if (words == null) start else place(text, words, start).also { if (it < 0) return@withWriteTransaction null }
        var s = at.coerceIn(0, text.length); var e = (at + end - start).coerceIn(s, text.length)
        while (s < e && text[s].isWhitespace()) s++
        while (e > s && text[e - 1].isWhitespace()) e--
        if (e == s) return@withWriteTransaction null
        val under = dao.highlightsOn(bookId, page).filter { it.start < e && it.end > s && it.end <= text.length && text.substring(it.start, it.end) == it.text }
        s = minOf(s, under.minOfOrNull { it.start } ?: s); e = maxOf(e, under.maxOfOrNull { it.end } ?: e)
        under.drop(1).forEach { dao.deleteHighlight(it.id) }
        val base = under.firstOrNull() ?: Highlight(Ids.next(), bookId, page, s, e, "")
        base.copy(start = s, end = e, text = text.substring(s, e), tags = under.flatMap { it.tags }.distinct(), note = (under.map { it.note } + note).filter { it.isNotBlank() }.distinct().joinToString("\n")).also { dao.putHighlights(listOf(it)) }
    }

    /** Where the [words] he touched stand: a word may have been corrected while the page was on the screen. -1 when they are gone. */
    private fun place(text: String, words: String, at: Int): Int =
        if (text.startsWith(words, at)) at else generateSequence(text.indexOf(words)) { i -> text.indexOf(words, i + 1) }.takeWhile { it >= 0 }.minByOrNull { abs(it - at) } ?: -1

    /** The same words as they stand on a page that is read more truly now, and where: [words] themselves, or with what is mended in them. */
    private fun found(text: String, words: String, at: Int): Pair<Int, String>? = sequenceOf(words, words.split('\n').joinToString("\n", transform = TextLayer::mend)).distinct().map { place(text, it, at) to it }.firstOrNull { it.first >= 0 }
    /** Where [words] begin; when not all of them stand there any more, their first ones say it. */
    private fun begins(text: String, words: String, at: Int): Int = (found(text, words, at) ?: found(text, words.take(20), at).takeIf { words.length > 20 })?.first ?: -1

    suspend fun setNail(bookId: Long, nail: Nail?) = updateBook(bookId) { it.copy(nail = nail) }
    /** Drops the nail on a word of the text. */
    suspend fun nailText(bookId: Long, page: Int, offset: Int, words: String = "") {
        val text = dao.pageText(bookId, page).orEmpty()       // a page with a picture only holds the nail too
        val at = (if (words.isEmpty()) offset else place(text, words, offset).takeIf { it >= 0 } ?: offset).coerceIn(0, text.length)
        setNail(bookId, Nail(page, true, at, 0f, text.drop(at).take(NAIL_WORDS), Clock.now()))
    }

    // ---------- the text of a book
    /** The text of every page, "" where there is none. */
    suspend fun texts(bookId: Long): List<String> {
        val count = dao.book(bookId)?.pages ?: return emptyList(); val by = dao.pages(bookId).associate { it.page to it.text }
        return List(count) { by[it].orEmpty() }
    }

    /** Replaces [word], where it stands as a whole word, on every page. Returns how many places changed. */
    suspend fun replaceWord(bookId: Long, word: String, with: String): Int = db.withWriteTransaction {
        dao.pagesWith(bookId, word).sumOf { p -> val edits = TextEdits.ofWord(p.text, word, with); if (edits.count > 0) edit(p, edits); edits.count }
            .also { n -> if (n > 0) db.dao().putSettings(listOf(Setting("$FIXES$bookId", (fixes(bookId) + (word to with)).fold(JSONArray()) { a, (x, y) -> a.put(JSONArray(listOf(x, y))) }.toString()))) }
    }
    /** The words he corrected, in the order he did: the text is taken out of the file again after a backup, and they are corrected in it again. */
    private suspend fun fixes(bookId: Long): List<Pair<String, String>> = db.dao().settingList().firstOrNull { it.name == "$FIXES$bookId" }?.let { s -> runCatching { JSONArray(s.value).let { a -> List(a.length()) { i -> a.getJSONArray(i).let { it.getString(0) to it.getString(1) } } } }.getOrNull() }.orEmpty()

    /** Puts marks, nail and place back on their words, where the page under them is not the one they were made on. */
    suspend fun anchor(bookId: Long) = db.withWriteTransaction {
        val b = dao.book(bookId) ?: return@withWriteTransaction; val pages = dao.pages(bookId).associate { it.page to it.text }; if (pages.isEmpty()) return@withWriteTransaction
        dao.putHighlights(dao.highlightList().filter { it.bookId == bookId && it.text.isNotEmpty() }.mapNotNull { h -> val t = pages[h.page] ?: return@mapNotNull null; found(t, h.text, h.start)?.let { (at, w) -> h.copy(start = at, end = at + w.length, text = w) }?.takeIf { it != h } })
        val nail = b.nail?.let { n -> val t = pages[n.page]; if (!n.inText || t == null || n.snippet.isEmpty()) n else begins(t, n.snippet, n.offset).let { if (it >= 0) n.copy(offset = it) else n } }
        // the snippet is kept on one line: spaces stand where the page has line ends
        val at = pages[b.lastPage]?.let { t -> if (b.lastSnippet.isBlank()) -1 else begins(t.replace('\n', ' '), b.lastSnippet.replace('\n', ' '), b.lastOffset) } ?: -1
        val now = b.copy(nail = nail, lastOffset = if (at >= 0) at else b.lastOffset); if (now != b) dao.putBook(now)
    }

    /** Text, highlights, nail and the place he is at move together. */
    private suspend fun edit(p: PageText, edits: TextEdits) {
        val text = edits.apply(p.text); dao.putPages(listOf(p.copy(text = text)))
        dao.putHighlights(dao.highlightsOn(p.bookId, p.page).map {
            // a highlight whose words are not on the page any more keeps the words it was made with
            val onItsWords = it.end <= p.text.length && it.start <= it.end && p.text.substring(it.start, it.end) == it.text
            val s = edits.start(it.start).coerceAtMost(text.length); val e = edits.end(it.end).coerceIn(s, text.length)
            it.copy(start = s, end = e, text = if (onItsWords) text.substring(s, e) else it.text)
        })
        val b = dao.book(p.bookId) ?: return
        dao.putBook(b.copy(lastOffset = if (b.lastPage == p.page) edits.start(b.lastOffset) else b.lastOffset,
            nail = b.nail?.let { n -> if (!n.inText || n.page != p.page) n else edits.start(n.offset).let { at -> n.copy(offset = at, snippet = text.drop(at).take(NAIL_WORDS)) } }))
    }

    /** Takes the words out of the book's own file, all its pages at once. A book of pictures keeps its pages as they are. */
    suspend fun takeText(ctx: Context, id: Long) {
        val file = file(id); if (!file.exists()) return; if (Epub.isOne(file)) return takeEpub(ctx, id, file)
        // the reader of files is not ours, and could bring the app down with it: a file that did so twice is left as pictures. An app that he closed did not fall
        val tries = File(folder(id), "tries"); val before = runCatching { tries.readText().toInt() }.getOrDefault(0).let { if (it > 0 && !fell(ctx)) it - 1 else it }
        // a book whose words he has already keeps them until the new ones are there, and when none come
        val has = dao.book(id)?.text == Book.TEXT
        if (before >= 2 && has) { tries.delete(); anew(id).delete(); return }
        if (before >= 2) { tries.delete(); gaveUp(id).createNewFile(); return updateBook(id) { it.copy(text = Book.PICTURES) } }
        tries.writeText("${before + 1}")
        val texts = try { if (!TextLayer.bookHasText(ctx, file)) null else { if (!has) updateBook(id) { it.copy(text = Book.TAKING) }; words(ctx, file) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { android.util.Log.w("masar", "no text", e); if (!has) gaveUp(id).createNewFile(); null }
        tries.delete(); if (texts == null && has) { anew(id).delete(); return }
        db.withWriteTransaction {
            val b = dao.book(id) ?: return@withWriteTransaction          // deleted meanwhile
            val fixes = fixes(id); dao.dropPages(id); if (texts != null) dao.putPages(texts.mapIndexed { p, t -> PageText(id, p, fixes.fold(t) { x, (word, with) -> TextEdits.ofWord(x, word, with).apply(x) }) })
            dao.putBook(b.copy(text = if (texts == null) Book.PICTURES else Book.TEXT)); anchor(id)
        }
        anew(id).delete()
    }
    /** The words of an EPUB are written in it as they are. */
    private suspend fun takeEpub(ctx: Context, id: Long, file: File) {
        val (count, texts) = EpubPages.open(ctx, file).use { it.count to it.texts.takeIf { _ -> it.hasText } }
        db.withWriteTransaction { val b = dao.book(id) ?: return@withWriteTransaction; val fixes = fixes(id); dao.dropPages(id)
            if (texts != null) dao.putPages(texts.mapIndexed { p, t -> PageText(id, p, fixes.fold(t) { x, (word, with) -> TextEdits.ofWord(x, word, with).apply(x) }) })
            dao.putBook(b.copy(pages = count, page = b.page.coerceAtMost(count), text = if (texts == null) Book.PICTURES else Book.TEXT)); anchor(id) }
        anew(id).delete()
    }
    /** There when the words he has are to be taken out of the file once more. */
    fun anew(id: Long) = File(folder(id), "anew")
    /** There when the words of a file were given up, though it may have some: he can ask for them again. */
    fun gaveUp(id: Long) = File(folder(id), "gave-up")
    suspend fun tryAgain(id: Long) { gaveUp(id).delete(); updateBook(id) { it.copy(text = Book.NOT_LOOKED) } }
    /** Did the app itself fall the last time it was open? A phone before Android 11 does not tell. */
    private fun fell(ctx: Context) = android.os.Build.VERSION.SDK_INT < 30 || runCatching { ctx.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 1).firstOrNull() }.getOrNull()?.let { x ->
        x.reason == ApplicationExitInfo.REASON_CRASH || x.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || (x.reason in listOf(ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_SIGNALED) && x.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) } == true

    private suspend fun words(ctx: Context, file: File): List<String> {
        val job = currentCoroutineContext(); val copy = File(ctx.cacheDir, "plain-${System.nanoTime()}.pdf")
        try {
            val plain = if (runCatching { PlainCopy.make(file, copy) }.getOrDefault(false)) runCatching { TextLayer(ctx, copy) }.getOrNull() else null
            return plain.use { TextLayer(ctx, file).use { l -> TextLayer.bookText(l, plain) { job.ensureActive() } } }
        } finally { copy.delete() }
    }

    /** What the files on this phone say about every book: after a backup came back, a book may be without its file, or its file without its text. */
    suspend fun settle(books: List<Book>) = books.forEach { b ->
        val file = file(b.id).exists(); val should = if (!file) Book.NOT_LOOKED else if (b.text == Book.TEXT && dao.pagesOf(b.id) == 0) Book.NOT_LOOKED else b.text
        if (should != b.text) updateBook(b.id) { it.copy(text = should) }
    }

    companion object {
        const val NAIL_WORDS = 60
        /** [all] with [moved] in their new order, in the places these held before. */
        fun placed(all: List<Long>, moved: List<Long>): List<Long> { val set = moved.toSet(); val next = moved.iterator(); return all.map { if (it in set) next.next() else it } }
        /** The settings that hold the words he corrected begin so. */
        const val FIXES = "fixes_"
    }
}
