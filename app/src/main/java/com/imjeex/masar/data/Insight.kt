package com.imjeex.masar.data

import java.time.LocalDate

const val GOOD_MOOD = 4
/** Fewer days with a mood than this say little about a month. */
const val MOODS_NEEDED = 14

/** A month that is over. [month]: its first day. */
data class Report(val month: Long, val faces: List<Int>, val habits: Int, val learned: Int, val candles: Int, val pages: Int) {
    val moods get() = faces.sum(); val good get() = faces.drop(GOOD_MOOD - 1).sum()
}
fun monthOf(day: Long): Long = LocalDate.ofEpochDay(day).withDayOfMonth(1).toEpochDay()
/** What the month that began on [month] held; null while it goes on, or when he wrote down too little in it to say anything. */
fun report(all: All, month: Long, today: Long): Report? {
    val last = LocalDate.ofEpochDay(month).plusMonths(1).toEpochDay() - 1; if (today <= last) return null; val span = month..last
    val moods = all.moods.filter { it.day in span }; if (moods.size < 5) return null
    val s = all.sessions.filter { it.day in span }
    return Report(month, (1..5).map { l -> moods.count { it.level == l } }, all.done.count { it.day in span }, s.sumOf { it.seconds }, s.count { it.candle }, all.life.readings.filter { it.day in span }.sumOf { it.pages })
}

/** Days of a habit at which he is met by a medal. The last is where, in the review of 2024 in Healthcare, half of those followed had made it a habit (59 to 66 days). */
val stations = listOf(7, 30, 66)
fun stationAt(days: Int): Int = stations.lastOrNull { days >= it } ?: 0
fun stationNext(days: Int): Int? = stations.firstOrNull { days < it }
