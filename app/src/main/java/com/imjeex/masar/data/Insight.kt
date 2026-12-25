package com.imjeex.masar.data

import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** The long sleep of every day he woke on. A nap says nothing about when he sleeps, nor does one he forgot to end. */
fun mainNights(l: List<Sleep>): List<Sleep> = l.filter { it.minutes in 1..16 * 60 }.groupBy { Days.of(it.stop, 0) }.map { (_, x) -> x.maxBy { it.minutes } }.sortedBy { it.start }
/** Minutes from [from] to [to] by the shorter way around the clock, below 0 when it is earlier. */
fun around(from: Int, to: Int): Int = Math.floorMod(to - from + 720, 1440) - 720

/** The middle of times of the day. It goes around the clock: 23:50 and 00:10 make midnight. */
fun clockMean(minutes: List<Int>): Int { var x = 0.0; var y = 0.0; minutes.forEach { val a = it / 1440.0 * 2 * Math.PI; x += Math.cos(a); y += Math.sin(a) }; return Math.floorMod(Math.round(Math.atan2(y, x) / (2 * Math.PI) * 1440), 1440L).toInt() }

/** How far the time he falls asleep strays from his usual one, in minutes: the standard deviation, which is what the study of 2020 in JACC measured (30, 60 and 90 minutes are its steps). */
fun spread(nights: List<Sleep>): Int? {
    if (nights.size < 5) return null
    val at = nights.map { Clock.minuteOfDay(it.start) }; val rough = clockMean(at); val off = at.map { around(rough, it).toDouble() }; val mean = off.average()
    return sqrt(off.sumOf { (it - mean) * (it - mean) } / (off.size - 1)).let { Math.round(it / 5) * 5 }.toInt()
}

/** Steady but for one odd day: without the one farthest from the others he would be so. */
fun oddOne(nights: List<Sleep>): Boolean = nights.size > 5 && (spread(nights) ?: 0) > 30 && nights.indices.any { i -> (spread(nights.filterIndexed { k, _ -> k != i }) ?: 99) <= 30 }

/** Of the days with something ([of1]) and those without it ([of0]), on how many his mood was good. [key]: "sleep", "learn", or "habit:" and its number. */
data class Link(val key: String, val good1: Int, val of1: Int, val good0: Int, val of0: Int, val clear: Boolean = false) {
    val with = good1.toFloat() / of1; val without = good0.toFloat() / of0
    /** So few days can differ by chance. Fisher's exact test says how easily, whichever way they differ. */
    val chance: Double by lazy { minOf(1.0, 2 * tail(if (with >= without) good1 else of1 - good1, of1, if (with >= without) good0 else of0 - good0, of0)) }
    /** It leans that way, and is not yet sure. */
    val leans get() = !clear && chance <= .05
}
private fun choose(n: Int, k: Int): Double { var s = 0.0; for (i in 1..k) s += ln((n - k + i).toDouble()) - ln(i.toDouble()); return s }
/** How likely [a] of [n] or more would be, if the [a] + [b] had fallen on all [n] + [m] days by chance. */
private fun tail(a: Int, n: Int, b: Int, m: Int): Double = (a..minOf(n, a + b)).sumOf { exp(choose(n, it) + choose(m, a + b - it) - choose(n + m, a + b)) }

const val GOOD_MOOD = 4
const val ENOUGH_SLEEP = 7 * 60
/** Days with a mood that a comparison needs, and how many of them each side needs. */
const val MOODS_NEEDED = 14
const val SIDE_NEEDED = 5

/** Moods of the last ninety days up to [last], by the day. */
fun moodDays(all: All, last: Long): Map<Long, Int> = all.moods.filter { it.day in last - 89..last }.associate { it.day to it.level }
/** What came with his good days in the ninety days up to [last], the surest first. The more is compared, the easier something differs by chance: so what is called clear has to stand against all of them together (Holm). */
fun links(all: All, last: Long): List<Link> {
    val moods = moodDays(all, last); if (moods.size < MOODS_NEEDED) return emptyList()
    val slept = all.life.sleeps.filter { it.minutes in 1..16 * 60 }.groupBy { wokeOn(it, all.prefs.dayStart) }.mapValues { (_, l) -> l.sumOf { it.minutes } }; val lit = all.sessions.filter { it.candle }.map { it.day }.toSet()
    fun link(key: String, has: (Long) -> Boolean?): Link? {
        val (a, b) = moods.keys.filter { has(it) != null }.partition { has(it) == true }; if (a.size < SIDE_NEEDED || b.size < SIDE_NEEDED) return null
        return Link(key, a.count { moods.getValue(it) >= GOOD_MOOD }, a.size, b.count { moods.getValue(it) >= GOOD_MOOD }, b.size)
    }
    // a habit is asked about only from when it was there
    val l = (listOf(link("sleep") { d -> slept[d]?.let { it >= ENOUGH_SLEEP } }, lit.minOrNull()?.let { from -> link("learn") { d -> if (d < from) null else d in lit } }) +
        all.habits.map { h -> val on = all.done.filter { it.habitId == h.id }.map { it.day }.toSet(); val from = minOf(h.createdDay, on.minOrNull() ?: h.createdDay); link("habit:${h.id}") { d -> if (d < from) null else d in on } })
        .filterNotNull().sortedBy { it.chance }
    val sure = l.withIndex().takeWhile { (i, x) -> x.chance <= .05 / (l.size - i) }.size
    return l.mapIndexed { i, x -> x.copy(clear = i < sure) }
}
/** The day a sleep was for: the one he woke into, also when his day only begins after he wakes. */
private fun wokeOn(s: Sleep, dayStart: Int) = Days.of(s.stop, if (dayStart >= 12 * 60) 0 else dayStart)

/** A month that is over. [month]: its first day. */
data class Report(val month: Long, val faces: List<Int>, val nights: Int, val slept: Int, val spread: Int?, val habits: Int, val learned: Int, val candles: Int, val pages: Int, val links: List<Link>) {
    val moods get() = faces.sum(); val good get() = faces.drop(GOOD_MOOD - 1).sum()
    val best: Link? get() = links.firstOrNull { it.clear }
}
fun monthOf(day: Long): Long = LocalDate.ofEpochDay(day).withDayOfMonth(1).toEpochDay()
/** What the month that began on [month] held; null while it goes on, or when he wrote down too little in it to say anything. */
fun report(all: All, month: Long, today: Long): Report? {
    val last = LocalDate.ofEpochDay(month).plusMonths(1).toEpochDay() - 1; if (today <= last) return null; val span = month..last
    val moods = all.moods.filter { it.day in span }; val nights = mainNights(all.life.sleeps).filter { wokeOn(it, all.prefs.dayStart) in span }; if (moods.size < 5 && nights.size < 5) return null
    val s = all.sessions.filter { it.day in span }
    return Report(month, (1..5).map { l -> moods.count { it.level == l } }, nights.size, if (nights.isEmpty()) 0 else nights.sumOf { it.minutes } / nights.size, spread(nights), all.done.count { it.day in span }, s.sumOf { it.seconds }, s.count { it.candle }, all.life.readings.filter { it.day in span }.sumOf { it.pages }, links(all, last))
}

/** Days of a habit at which he is met by a medal. The last is where, in the review of 2024 in Healthcare, half of those followed had made it a habit (59 to 66 days). */
val stations = listOf(7, 30, 66)
fun stationAt(days: Int): Int = stations.lastOrNull { days >= it } ?: 0
fun stationNext(days: Int): Int? = stations.firstOrNull { days < it }
