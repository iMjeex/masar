package com.imjeex.masar

import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.Subjects

/** Brings over what an older version left: its fields become courses, the day begins at midnight, and the medals he already has are not announced again. */
suspend fun App.settle() {
    val p = prefsNow(); val now = Clock.now()
    if (p.ver < 4) {
        // his day began at three in the afternoon. The new rule takes over when both give the same day, so nothing of an evening is cut off or done twice
        val turn = if (p.dayStart != OLD_START) now else if (p.turn > 0) p.turn else if (Clock.minuteOfDay(now) >= OLD_START) now else eventMs(Days.of(now, 0), OLD_START)
        prefs { if (now >= turn) it.copy(ver = 4, turn = 0, dayStart = if (it.dayStart == OLD_START) 0 else it.dayStart) else it.copy(turn = turn) }
    }
    if (p.fields.isNotEmpty()) {
        val today = today(); val known = dao.courseList().filter { it.open }.map { it.name }; val sessions = dao.sessionList()
        dao.putCourses(p.fields.distinct().filter { it !in known }.map { f -> val from = sessions.filter { it.field == f }.minOfOrNull { it.day } ?: today; Course(Ids.next(), f, Subjects.icon(f), 0, from, from) }); prefs { it.copy(fields = emptyList()) }
    }
    if (p.medals == null) { val all = allNow(); prefs { it.copy(medals = earned(all).toSet()) } }
    // the stations of habits came later: those he had already reached are his without a word
    if (prefsNow().ver == 4) { val all = allNow(); prefs { it.copy(ver = 5, medals = it.medals.orEmpty() + earned(all).filter { k -> k.startsWith("habit:") }) } }
    // the words of typeset books are read more truly now: they are taken out of their files once more, and his marks find their places again. Until then he reads the ones he has
    if (prefsNow().ver == 5) { dao.bookList().filter { it.hasText && library.file(it.id).exists() }.forEach { runCatching { library.anew(it.id).createNewFile() } }; prefs { it.copy(ver = 6) }; takeTexts() }
    // a look into a file that failed was taken for "pictures", and nothing looked again: every such book is looked at once more
    if (prefsNow().ver == 6) { dao.bookList().filter { it.text == Book.PICTURES && library.file(it.id).exists() }.forEach { library.tryAgain(it.id) }; prefs { it.copy(ver = 7) } }
    // words are found by where their letters stand now: every text is taken once more, and his marks find their places again
    if (prefsNow().ver == 7 || prefsNow().ver == 8) { dao.bookList().filter { it.hasText && library.file(it.id).exists() }.forEach { runCatching { library.anew(it.id).createNewFile() } }; prefs { it.copy(ver = 9) }; takeTexts() }
    // every subject had the graduation cap unless he chose otherwise: now it has the sign its name asks for. One he chose is left alone
    if (prefsNow().ver == 9) { dao.putCourses(dao.courseList().filter { it.icon == "study" }.map { it.copy(icon = Subjects.icon(it.name)) }); prefs { it.copy(ver = 10) } }
    // letters that a font hid under other numbers are read now, and none stands in its neighbour's place: every text is taken once more, and his marks find their places again
    if (prefsNow().ver == 10) { dao.bookList().filter { it.hasText && library.file(it.id).exists() }.forEach { runCatching { library.anew(it.id).createNewFile() } }; prefs { it.copy(ver = 11) }; takeTexts() }
    openMonth()
}
private const val OLD_START = 15 * 60

/** A day on which he has already learned is not made smaller by what he adds to his list: that counts from the next one. */
private suspend fun App.begin(d: Long) = if (dao.sessionList().any { it.day == d && it.candle } || dao.courseList().any { it.doneDay == d }) d + 1 else d
suspend fun App.allNow() = All(true, prefsNow(), dao.habitList(), dao.doneList().toSet(), dao.sessionList(), dao.moodList(), moneyNow(), lifeNow(), dao.courseList())

/** A new one, or [old] with another name, icon or length. Its own sessions follow its name. */
fun App.saveCourse(old: Course?, name: String, icon: String, length: Int) = write {
    val l = dao.courseList(); if (l.any { it.open && it.name == name && it.id != old?.id }) return@write
    if (old == null) { val d = today(); dao.putCourses(listOf(Course(Ids.next(), name, icon, length, begin(d), if (dao.sessionList().any { it.day == d && it.field == name }) d + 1 else d))) }     // what one of the same name was learned today is not its own
    else {
        if (old.name != name) { dao.renameField(old.name, name, old.since, Long.MAX_VALUE); prefs { p -> p.copy(run = p.run?.let { if (it.field == old.name) it.copy(field = name) else it }) }; dao.putCourses(l.filter { it.name == old.name && it.since == old.since && it.id != old.id }.map { it.copy(name = name) }) }
        dao.putCourses(listOf((l.firstOrNull { it.id == old.id } ?: old).copy(name = name, icon = icon, length = length)))
    }
}
fun App.finishCourse(x: Course) = write { dao.putCourses(listOf(x.copy(doneDay = today()))) }
/** Back on the list. On the day it was finished that is taken back whole; later, what finishing it gave the tree stays, and it counts for the day's learning again from now on. */
fun App.reopenCourse(x: Course) = write {
    if (dao.courseList().any { it.open && it.name == x.name }) return@write
    val d = today(); if (x.doneDay == d) dao.putCourses(listOf(x.copy(doneDay = 0))) else dao.putCourses(listOf(x.copy(goneDay = x.doneDay + 1), x.copy(id = Ids.next(), day = begin(d), doneDay = 0)))
    // what is his no longer is announced again when it comes back
    prefs { it.copy(base = it.base - "of:${x.id}") }
    val have = earned(allNow()).toSet(); prefs { it.copy(medals = it.medals?.filter { k -> k in have || !(k.startsWith("of:") || k.startsWith("course:") || k.startsWith("tree:")) }?.toSet()) }
}
/** Off the list; the time learned stays, and so does today when he has learned it today. One he had finished before is that finished one again, with its medal. */
fun App.dropCourse(x: Course) = write {
    val d = today(); val before = again(x)
    if (before != null) prefs { it.copy(medals = it.medals?.plus("of:${before.id}")) }
    dao.putCourses(listOfNotNull(x.copy(goneDay = if (dao.sessionList().any { it.day == d && it.candle && x.has(it) }) d + 1 else d), before?.copy(goneDay = 0)))
}
fun App.putCourse(x: Course) = write { if (dao.courseList().none { it.open && it.name == x.name && it.id != x.id }) { val before = again(x); dao.putCourses(listOfNotNull(x, before?.copy(goneDay = before.doneDay + 1))) } }
/** The same course, as he finished it the time before. */
private suspend fun App.again(x: Course) = dao.courseList().filter { it.id != x.id && it.name == x.name && it.since == x.since && it.doneDay > 0 }.maxByOrNull { it.doneDay }
/** He has seen that he earned it. */
fun App.seenMedal(key: String) = write { prefs { it.copy(medals = it.medals.orEmpty() + key) } }
