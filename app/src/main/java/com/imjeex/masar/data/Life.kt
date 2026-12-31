package com.imjeex.masar.data

import androidx.room3.ColumnInfo
import androidx.room3.ColumnTypeConverter
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate

/** Something in his week. [day]: the calendar's day. [minute]: when it begins, or -1 when it only belongs to a [part] of the day.
 *  [again]: it comes back, until [until] when that is not 0; how, says [every]. [sound]: the address of its tone, "" for the phone's own. [loud]: it is heard in the quiet hours too.
 *  [date]: the day of the month it was made for, when [day] is another one: what belongs to the 31st and was changed in February is still for the 31st; of a weekly one, its weekdays as bits from Sunday on, when they are more than the one of [day]. [link]: the one it goes on from, when he gave that another time or day.
 *  [before]: the reminders he wants ahead of it, as bits; when it begins it is always told. [alarm]: then it rings until he answers, not once. */
@Entity(tableName = "event")
data class Event(@PrimaryKey val id: Long, val title: String, val day: Long, val part: Int, val minute: Int = -1, @ColumnInfo(name = "weekly") val again: Boolean = false, val color: Int = 0, val until: Long = 0,
    @ColumnInfo(defaultValue = "0") val every: Int = WEEK, @ColumnInfo(defaultValue = "") val sound: String = "", @ColumnInfo(defaultValue = "0") val loud: Boolean = false, @ColumnInfo(defaultValue = "0") val date: Int = 0, @ColumnInfo(defaultValue = "0") val link: Long = 0,
    @ColumnInfo(defaultValue = "1") val before: Int = HALF, @ColumnInfo(defaultValue = "0") val alarm: Boolean = false) {
    fun on(d: Long): Boolean = if (!again) d == day else d >= day && (until == 0L || d <= until) && when (every) {
        DAY -> true
        // the 31st falls on the last day of a shorter month
        MONTH -> LocalDate.ofEpochDay(d).let { it.dayOfMonth == minOf(anchor, it.lengthOfMonth()) }
        else -> days and bitOf(d) != 0
    }
    val anchor get() = if (date > 0) date else LocalDate.ofEpochDay(day).dayOfMonth
    /** The weekdays of a weekly one, as bits. */
    val days get() = if (again && every == WEEK && date > 0) date else bitOf(day)
    /** The first time it comes after [d]. */
    fun after(d: Long): Long? = maxOf(d + 1, day).let { from -> (from..from + 31).firstOrNull { on(it) } }
    /** For putting a day in order: what has no time stands at the head of its part. */
    val order get() = if (minute >= 0) minute * 2 + 1 else partStart(part) * 2
    /** How many minutes ahead it is told, and at its own time. */
    val leads get() = listOfNotNull(30.takeIf { before and HALF != 0 }, 15.takeIf { before and QUARTER != 0 }, 0)
    companion object { const val HALF = 1; const val QUARTER = 2; const val WEEK = 0; const val DAY = 1; const val MONTH = 2 }
}
/** The hour a part stands for when none is given. */
val partHour = listOf(9, 15, 20)
fun partStart(part: Int) = listOf(0, 12 * 60, 18 * 60)[part]
fun partOf(minute: Int) = if (minute < 12 * 60) 0 else if (minute < 18 * 60) 1 else 2

@Entity(tableName = "event_done", primaryKeys = ["event", "day"])
data class EventDone(val event: Long, val day: Long)

/** One of the day's three things. */
@Entity(tableName = "focus", indices = [Index("day")])
data class Focus(@PrimaryKey val id: Long, val day: Long, val text: String, val done: Boolean = false)

/** The look back at a week. [week]: its Sunday. */
@Entity(tableName = "review")
data class Review(@PrimaryKey val week: Long, val good: String, val later: String, val next: String)

/** One book. Its file (PDF or EPUB) and its cover are files in a folder of its own; a book he had typed in by hand waits for its file ([hash] is empty).
 *  [page]: the page he is on, counted from 1, or 0 when it was never opened. [text]: whether its words could be taken out of the file. */
@Entity(tableName = "book", indices = [Index("shelfId"), Index("hash")])
data class Book(@PrimaryKey val id: Long, val title: String, val author: String, val pages: Int, val page: Int, val color: Int, val state: Int, val startedDay: Long = 0, val doneDay: Long = 0,
    @ColumnInfo(defaultValue = "ar") val language: String = "ar", @ColumnInfo(defaultValue = "0") val shelfId: Long = 0, @ColumnInfo(defaultValue = "") val tags: List<String> = emptyList(),
    @ColumnInfo(defaultValue = "") val hash: String = "", @ColumnInfo(defaultValue = "0") val addedAt: Long = 0, @ColumnInfo(defaultValue = "0") val customCover: Boolean = false, @ColumnInfo(defaultValue = "0") val coverAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val lastOpenedAt: Long = 0, @ColumnInfo(defaultValue = "0") val lastOffset: Int = 0, @ColumnInfo(defaultValue = "") val lastSnippet: String = "",
    @ColumnInfo(defaultValue = "0") val text: Int = NOT_LOOKED, @Embedded(prefix = "nail_") val nail: Nail? = null,
    /** In his own order: the smaller, the earlier. */ @ColumnInfo(defaultValue = "0") val position: Int = 0) {
    val share get() = if (state == DONE) 1f else if (pages <= 0) 0f else (page.toFloat() / pages).coerceIn(0f, 1f)
    val percent get() = if (state == DONE) 100 else if (pages <= 0) 0 else if (page <= 0) 0 else (page * 100 / pages).coerceIn(1, 100)
    /** Counted from 0, as the readers count. */
    val lastPage get() = (page - 1).coerceAtLeast(0)
    val started get() = page > 0
    val hasFile get() = hash.isNotEmpty()
    /** He looks into it, and has not put it among his books. */
    val guest get() = id < 0
    val hasText get() = text == TEXT
    /** He read on past his nail, or back before it: going on means one of two places. */
    val nailApart get() = started && nail != null && nail.page != lastPage
    companion object { const val WANT = 0; const val READING = 1; const val DONE = 2; const val NOT_LOOKED = 0; const val TAKING = 1; const val TEXT = 2; const val PICTURES = 3 }
}
/** The stop mark: on a word ([inText], [offset]) or at a height of the original page ([fraction]). */
data class Nail(val page: Int, val inText: Boolean, val offset: Int, val fraction: Float, val snippet: String, val at: Long)
/** A shelf of the library, under the name he gave it. */
@Entity(tableName = "shelf")
data class Shelf(@PrimaryKey val id: Long, val name: String, val position: Int)
@Entity(tableName = "page_text", primaryKeys = ["bookId", "page"])
data class PageText(val bookId: Long, val page: Int, val text: String)
@Entity(tableName = "highlight", indices = [Index("bookId", "page")])
data class Highlight(@PrimaryKey val id: Long, val bookId: Long, val page: Int, val start: Int, @ColumnInfo(name = "endAt") val end: Int, val text: String, val tags: List<String> = emptyList(), val note: String = "", val createdAt: Long = Clock.now())
@Entity(tableName = "word", indices = [Index("bookId")])
data class Word(@PrimaryKey val id: Long, val bookId: Long, val word: String, val sentence: String, val meaning: String, val page: Int, val createdAt: Long = Clock.now())
class Lists {
    @ColumnTypeConverter fun toText(l: List<String>): String = l.joinToString("\n")
    @ColumnTypeConverter fun toList(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split("\n")
}
/** What was read in a book on a day. */
@Entity(tableName = "reading", indices = [Index("day")])
data class Reading(@PrimaryKey val id: Long, val book: Long, val day: Long, val pages: Int, @ColumnInfo(defaultValue = "0") val seconds: Long = 0)

/** What he wrote on a day, and its three good things. */
@Entity(tableName = "journal")
data class Journal(@PrimaryKey val day: Long, val text: String = "", val good1: String = "", val good2: String = "", val good3: String = "") {
    val empty get() = text.isBlank() && goods.isEmpty()
    val goods get() = listOf(good1, good2, good3).filter { it.isNotBlank() }
    val lines get() = text.lines().count { it.isNotBlank() } + goods.size
}

/** A goal pinned to the board: with steps, or with a saving goal of the money part ([plan]). */
@Entity(tableName = "aim")
data class Aim(@PrimaryKey val id: Long, val title: String, val icon: String, val pin: Int, val plan: Long = 0, val doneDay: Long = 0, val hidden: Boolean = false)
@Entity(tableName = "step", indices = [Index("aim")])
data class Step(@PrimaryKey val id: Long, val aim: Long, val text: String, val done: Boolean = false)

@Entity(tableName = "sleep")
data class Sleep(@PrimaryKey val start: Long, val stop: Long) { val minutes get() = ((stop - start) / 60_000).toInt() }

/** Everything of the third stage. */
data class Life(
    val events: List<Event> = emptyList(), val eventsDone: Set<EventDone> = emptySet(), val focus: List<Focus> = emptyList(), val reviews: List<Review> = emptyList(),
    val books: List<Book> = emptyList(), val readings: List<Reading> = emptyList(), val journal: List<Journal> = emptyList(),
    val aims: List<Aim> = emptyList(), val steps: List<Step> = emptyList(), val sleeps: List<Sleep> = emptyList(),
    val shelves: List<Shelf> = emptyList(), val marks: List<Highlight> = emptyList(), val words: List<Word> = emptyList(),
) {
    fun on(day: Long) = events.filter { it.on(day) }.sortedBy { it.order }
    fun isDone(e: Event, day: Long) = EventDone(e.id, day) in eventsDone
    fun focusOn(day: Long) = focus.filter { it.day == day }
    fun journalOn(day: Long) = journal.firstOrNull { it.day == day }
    fun review(week: Long) = reviews.firstOrNull { it.week == week }
    fun stepsOf(a: Aim) = steps.filter { it.aim == a.id }
    /** What he went to, each with the day of his it belongs to: one before the hour at which his day begins is of the day before. */
    fun wentOn(dayStart: Int): List<Pair<Event?, Long>> { val by = events.associateBy { it.id }; return eventsDone.map { d -> val e = by[d.event]; val m = e?.let { if (it.minute >= 0) it.minute else partHour[it.part] * 60 } ?: dayStart; e to if (m < dayStart) d.day - 1 else d.day } }
    /** Days on which something here was done. */
    fun activeDays(dayStart: Int): Set<Long> {
        val went = wentOn(dayStart).map { it.second }
        return (readings.filter { if (it.seconds > 0) it.seconds >= 60 else it.pages > 0 }.map { it.day } + journal.filter { !it.empty }.map { it.day } + focus.filter { it.done }.map { it.day } + went).toSet()
    }
}

/** The bit of a day among the seven, Sunday the first. */
fun bitOf(day: Long): Int = 1 shl Math.floorMod(day - 3, 7L).toInt()
/** The Sunday a day's week began on. */
fun weekOf(day: Long): Long = day - Math.floorMod(day - 3, 7L)     // 1970-01-04 was a Sunday
fun eventMs(day: Long, minute: Int): Long = LocalDate.ofEpochDay(day).atStartOfDay(Clock.zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

/** What the year has held until today. */
data class YearSoFar(val active: Int, val books: Int, val pages: Int, val learned: Int, val lines: Int, val habits: Int)
fun yearSoFar(all: All, today: Long): YearSoFar {
    val span = LocalDate.ofEpochDay(today).withDayOfYear(1).toEpochDay()..today; val l = all.life
    return YearSoFar((all.everyActiveDay.count { it in span } - (all.prefs.base["active"] ?: 0)).coerceAtLeast(0), l.books.count { it.state == Book.DONE && it.doneDay in span }, l.readings.filter { it.day in span }.sumOf { it.pages }, all.sessions.filter { it.day in span }.sumOf { it.seconds }, l.journal.filter { it.day in span }.sumOf { it.lines }, all.done.count { it.day in span })
}

private fun n(n: Int, one: String, two: String, few: String, many: String) = when { n == 1 -> one; n == 2 -> two; n % 100 in 3..10 -> "$n $few"; else -> "$n $many" }
fun booksCount(x: Int) = if (x == 0) "ولا كتاب" else n(x, "كتاب واحد", "كتابين", "كتب", "كتاب")
fun pagesCount(x: Int) = if (x == 0) "0 صفحة" else n(x, "صفحة وحدة", "صفحتين", "صفحات", "صفحة")
fun eventsCount(x: Int) = n(x, "نشاط واحد", "نشاطين", "أنشطة", "نشاط")
fun stepsCount(x: Int) = if (x == 0) "بدون خطوات" else n(x, "خطوة وحدة", "خطوتين", "خطوات", "خطوة")
fun hours(minutes: Int): String = time(minutes * 60)
