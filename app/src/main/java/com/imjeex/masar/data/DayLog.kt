package com.imjeex.masar.data

import com.imjeex.masar.logic.Days

/** One line of what a day held. */
data class DayLine(val kind: Kind, val title: String, val names: String = "") { enum class Kind { FOCUS, EVENT, HABIT, LEARN, READ, REACHED, SPENT, PAID } }

/** Everything he did on a day, for looking back at it. Counted from the rows, and nothing in it can be changed from there. */
fun dayLog(all: All, day: Long): List<DayLine> {
    val l = all.life; val b = all.money; val start = all.prefs.dayStart; fun List<String>.said() = joinToString("، ")
    val focus = l.focusOn(day).filter { it.done }.map { it.text }; val went = l.eventsDone.filter { it.day == day }.mapNotNull { d -> l.events.firstOrNull { it.id == d.event }?.title }
    val habits = all.everyHabit.filter { all.isDone(it, day) }.map { it.name }; val learned = all.sessions.filter { it.day == day }; val read = l.readings.filter { it.day == day && (it.pages > 0 || it.seconds >= 60) }
    val reached = l.books.filter { it.state == Book.DONE && it.doneDay == day }.map { "كتاب ${it.title}" } + all.courses.filter { it.finished && it.goneDay == day }.map { "كورس ${it.name}" } + l.aims.filter { it.doneDay == day }.map { "هدف ${it.title}" }
    val spends = b.spends.filter { Days.of(it.at, start) == day }; val spent = spends.sumOf { it.amount }; val paid = b.dues.filter { it.paidAt != null && Days.of(it.paidAt, start) == day }
    return listOfNotNull(
        if (reached.isEmpty()) null else DayLine(DayLine.Kind.REACHED, "خلصت", reached.said()),
        if (focus.isEmpty()) null else DayLine(DayLine.Kind.FOCUS, "مهامك", focus.said()),
        if (went.isEmpty()) null else DayLine(DayLine.Kind.EVENT, "مواعيدك", went.said()),
        if (habits.isEmpty()) null else DayLine(DayLine.Kind.HABIT, "عاداتك", habits.said()),
        if (learned.isEmpty()) null else DayLine(DayLine.Kind.LEARN, "تعلمت ${time(learned.sumOf { it.seconds })}", learned.map { it.field }.distinct().said()),
        if (read.isEmpty()) null else DayLine(DayLine.Kind.READ, read.sumOf { it.pages }.let { if (it > 0) "قريت ${pagesCount(it)}" else "سمعت ${time(read.sumOf { x -> x.seconds }.toInt())}" }, read.mapNotNull { r -> l.books.firstOrNull { it.id == r.book }?.title }.distinct().said()),
        if (spends.isEmpty()) null else DayLine(DayLine.Kind.SPENT, if (spent >= 0) "صرفت ${money(spent)} ريال" else "رجع لك ${money(-spent)} ريال", spends.sortedBy { it.at }.map { s -> s.note.ifBlank { b.nameOf(s.category, s.item) } }.filter { it.isNotBlank() }.distinct().said()),
        if (paid.isEmpty()) null else DayLine(DayLine.Kind.PAID, "دفعت ${money(paid.sumOf { it.amount })} ريال", paid.map { it.name }.distinct().said()),
    )
}
