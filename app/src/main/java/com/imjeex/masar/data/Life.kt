package com.imjeex.masar.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate

/** Something in his week. [day]: the calendar's day. [minute]: when it begins, or -1 when it only belongs to a [part] of the day. [weekly]: comes back every week, until [until] when that is not 0. */
@Entity(tableName = "event")
data class Event(@PrimaryKey val id: Long, val title: String, val day: Long, val part: Int, val minute: Int = -1, val weekly: Boolean = false, val color: Int = 0, val until: Long = 0) {
    fun on(d: Long) = if (weekly) d >= day && (d - day) % 7 == 0L && (until == 0L || d <= until) else d == day
    /** For putting a day in order: what has no time stands at the head of its part. */
    val order get() = if (minute >= 0) minute * 2 + 1 else partStart(part) * 2
}
val partNames = listOf("صباح", "ظهر", "مساء")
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

@Entity(tableName = "book")
data class Book(@PrimaryKey val id: Long, val title: String, val author: String, val pages: Int, val page: Int, val color: Int, val state: Int, val startedDay: Long = 0, val doneDay: Long = 0) {
    val share get() = if (pages <= 0) 0f else (page.toFloat() / pages).coerceIn(0f, 1f)
    companion object { const val WANT = 0; const val READING = 1; const val DONE = 2 }
}
/** Pages read at one sitting. */
@Entity(tableName = "reading", indices = [Index("day")])
data class Reading(@PrimaryKey val id: Long, val book: Long, val day: Long, val pages: Int)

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
) {
    fun on(day: Long) = events.filter { it.on(day) }.sortedBy { it.order }
    fun isDone(e: Event, day: Long) = EventDone(e.id, day) in eventsDone
    fun focusOn(day: Long) = focus.filter { it.day == day }
    fun journalOn(day: Long) = journal.firstOrNull { it.day == day }
    fun review(week: Long) = reviews.firstOrNull { it.week == week }
    fun stepsOf(a: Aim) = steps.filter { it.aim == a.id }
    /** Days on which something here was done. An activity stands on the calendar's day; before the hour at which his day begins it still belongs to the day before. */
    fun activeDays(dayStart: Int): Set<Long> {
        val by = events.associateBy { it.id }; val went = eventsDone.map { d -> val m = by[d.event]?.let { if (it.minute >= 0) it.minute else partHour[it.part] * 60 } ?: dayStart; if (m < dayStart) d.day - 1 else d.day }
        return (readings.map { it.day } + journal.filter { !it.empty }.map { it.day } + focus.filter { it.done }.map { it.day } + went).toSet()
    }
}

/** The Sunday a day's week began on. */
fun weekOf(day: Long): Long = day - Math.floorMod(day - 3, 7L)     // 1970-01-04 was a Sunday
fun eventMs(day: Long, minute: Int): Long = LocalDate.ofEpochDay(day).atStartOfDay(Clock.zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

/** How he usually sleeps, when there are enough nights to say it. */
data class Nights(val minutes: Int, val from: Int, val to: Int)
fun nights(l: List<Sleep>): Nights? {
    // a night he forgot to end says nothing about the others
    val last = l.filter { it.minutes <= 16 * 60 }.sortedBy { it.start }.takeLast(14); if (last.size < 5) return null
    // a mean of times goes around the clock: 23:50 and 00:10 make midnight
    fun mean(ms: List<Long>): Int { var x = 0.0; var y = 0.0; ms.forEach { val a = Clock.minuteOfDay(it) / 1440.0 * 2 * Math.PI; x += Math.cos(a); y += Math.sin(a) }; return Math.floorMod(Math.round(Math.atan2(y, x) / (2 * Math.PI) * 1440), 1440L).toInt() }
    return Nights(last.sumOf { it.minutes } / last.size, mean(last.map { it.start }), mean(last.map { it.stop }))
}

/** What the year holds up to a day. After today it is a guess at the pace so far; [guess] says which. */
data class YearSoFar(val active: Int, val books: Int, val pages: Int, val learned: Int, val lines: Int, val habits: Int, val guess: Boolean)
/** Days on which something was done bring the tree up; a missed one takes nothing away. */
val treeSteps = listOf(0, 3, 21, 60, 140, 250)
fun treeStage(active: Int) = treeSteps.indexOfLast { active >= it }
fun yearAt(all: All, day: Long, today: Long): YearSoFar {
    val first = LocalDate.ofEpochDay(day).withDayOfYear(1).toEpochDay(); val until = minOf(day, today); val span = first..until; val l = all.life
    val days = all.everyActiveDay.filter { it in span }
    fun real() = YearSoFar(days.size, l.books.count { it.state == Book.DONE && it.doneDay in span }, l.readings.filter { it.day in span }.sumOf { it.pages }, all.sessions.filter { it.day in span }.sumOf { it.seconds }, l.journal.filter { it.day in span }.sumOf { it.lines }, all.done.count { it.day in span }, false)
    val r = real(); if (day <= today) return r
    val began = days.minOrNull() ?: return r.copy(guess = true); val gone = today - began + 1; val ahead = day - today
    // a few days say little about a year: the pace is taken over a month at least
    fun g(n: Int) = (n + n.toDouble() / maxOf(gone, 30) * ahead).toInt()
    return YearSoFar(minOf((r.active + r.active.toDouble() / maxOf(gone, 7) * ahead).toInt(), r.active + ahead.toInt()), g(r.books), g(r.pages), g(r.learned), g(r.lines), g(r.habits), true)
}

data class Badge(val title: String, val pic: String, val now: Int, val need: Int) { val got get() = now >= need }
fun badges(all: All): List<Badge> {
    val l = all.life; val candles = all.sessions.count { it.candle }; val done = l.books.count { it.state == Book.DONE }; val hours = all.sessions.sumOf { it.seconds } / 3600; val good = l.journal.sumOf { it.goods.size }
    return listOf(
        Badge("أول شمعة", "candle", candles, 1), Badge("25 شمعة", "candle", candles, 25), Badge("100 شمعة", "candle", candles, 100),
        Badge("10 ساعات تعلّم", "hours", hours, 10), Badge("50 ساعة تعلّم", "hours", hours, 50),
        Badge("7 أيام إنجاز", "days", all.activeDays, 7), Badge("30 يوم إنجاز", "days", all.activeDays, 30), Badge("100 يوم إنجاز", "days", all.activeDays, 100), Badge("200 يوم إنجاز", "days", all.activeDays, 200),
        Badge("أول كتاب", "book", done, 1), Badge("5 كتب", "book", done, 5), Badge("12 كتاب", "book", done, 12),
        Badge("30 شي حلو", "good", good, 30), Badge("4 مراجعات أسبوع", "week", l.reviews.size, 4),
        Badge("هدف تحقق", "goal", l.aims.count { it.doneDay > 0 }, 1), Badge("دين انتهى", "debt", all.money.plans.count { it.kind == Due.DEBT && !it.hidden && it.target > 0 && all.money.reached(it) >= it.target }, 1),
    )
}

private fun n(n: Int, one: String, two: String, few: String, many: String) = when { n == 1 -> one; n == 2 -> two; n % 100 in 3..10 -> "$n $few"; else -> "$n $many" }
fun booksCount(x: Int) = if (x == 0) "ولا كتاب" else n(x, "كتاب واحد", "كتابين", "كتب", "كتاب")
fun pagesCount(x: Int) = if (x == 0) "0 صفحة" else n(x, "صفحة وحدة", "صفحتين", "صفحات", "صفحة")
fun eventsCount(x: Int) = n(x, "نشاط واحد", "نشاطين", "أنشطة", "نشاط")
fun stepsCount(x: Int) = if (x == 0) "بدون خطوات" else n(x, "خطوة وحدة", "خطوتين", "خطوات", "خطوة")
fun hours(minutes: Int): String = time(minutes * 60)
