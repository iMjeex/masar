package com.imjeex.masar

import com.imjeex.masar.data.*

/** Brings over what an older version left: its fields become courses, the day begins at midnight, and the medals he already has are not announced again. */
suspend fun App.settle() {
    val p = prefsNow(); val today = com.imjeex.masar.logic.Days.of(com.imjeex.masar.logic.Clock.now(), if (p.ver < 4 && p.dayStart == 900) 0 else p.dayStart)
    if (p.fields.isNotEmpty()) {
        val known = dao.courseList().filter { it.open }.map { it.name }; val sessions = dao.sessionList()
        dao.putCourses(p.fields.distinct().filter { it !in known }.map { f -> val from = sessions.filter { it.field == f }.minOfOrNull { it.day } ?: today; Course(Ids.next(), f, "study", 0, from, from) })
    }
    if (p.fields.isNotEmpty() || p.ver < 4) prefs { it.copy(fields = emptyList(), ver = 4, dayStart = if (it.ver < 4 && it.dayStart == 900) 0 else it.dayStart) }
    if (p.medals == null) { val now = All(true, prefsNow(), dao.habitList(), dao.doneList().toSet(), dao.sessionList(), dao.moodList(), moneyNow(), lifeNow(), dao.courseList()); prefs { it.copy(medals = earned(now).toSet()) } }
}

/** A new one, or [old] with another name, icon or length. Its sessions follow its name. */
fun App.saveCourse(old: Course?, name: String, icon: String, length: Int) = write {
    val l = dao.courseList(); if (l.any { it.open && it.name == name && it.id != old?.id }) return@write
    if (old == null) { val d = today(); dao.putCourses(listOf(Course(Ids.next(), name, icon, length, d, d))) }
    else {
        if (old.name != name) { dao.renameField(old.name, name); prefs { p -> p.copy(run = p.run?.let { if (it.field == old.name) it.copy(field = name) else it }) }; dao.putCourses(l.filter { it.name == old.name && it.id != old.id }.map { it.copy(name = name) }) }
        dao.putCourses(listOf((l.firstOrNull { it.id == old.id } ?: old).copy(name = name, icon = icon, length = length)))
    }
}
fun App.finishCourse(x: Course) = write { dao.putCourses(listOf(x.copy(doneDay = today()))) }
/** Back on the list. The days in between were not his to learn it: it counts for the day again from today. */
fun App.reopenCourse(x: Course) = write {
    val d = today(); prefs { it.copy(medals = it.medals?.minus("of:${x.id}")) }
    if (x.doneDay == d) dao.putCourses(listOf(x.copy(doneDay = 0))) else dao.putCourses(listOf(x.copy(doneDay = 0, goneDay = x.doneDay + 1), x.copy(id = Ids.next(), day = d, doneDay = 0)))
}
/** Off the list; the time learned stays. */
fun App.dropCourse(x: Course) = write { dao.putCourses(listOf(x.copy(goneDay = today()))) }
fun App.putCourse(x: Course) = write { dao.putCourses(listOf(x)) }
/** He has seen that he earned it. */
fun App.seenMedal(key: String) = write { prefs { it.copy(medals = it.medals.orEmpty() + key) } }
