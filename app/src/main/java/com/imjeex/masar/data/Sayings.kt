package com.imjeex.masar.data

import android.content.Context
import com.imjeex.masar.R
import java.time.LocalDate

/** [halves]: a sentence, or the two halves of a verse. */
class Saying(val halves: List<String>, val by: String, val book: String)

/** Verses as their collections have them, and clear sayings (the Western ones put into Arabic from their books). */
object Sayings {
    private var kept: List<Saying>? = null
    fun all(ctx: Context): List<Saying> = kept ?: ctx.resources.openRawResource(R.raw.sayings).bufferedReader().useLines { l -> l.map { line -> val (s, by, book) = line.split('|'); Saying(s.split(" / "), by, book) }.toList() }.also { kept = it }
    /** They go round without a break, and begin with the year 2027. */
    fun of(ctx: Context, day: Long): Saying = all(ctx).let { it[Math.floorMod(day - LocalDate.of(2027, 1, 1).toEpochDay(), it.size)] }
}
