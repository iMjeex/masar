package com.imjeex.masar.data

import java.time.LocalDate

/** One activity whole. Given another time or day it goes on as a new piece, which holds from its day on, and the piece before it ends; all of them are tied by the first. [done]: what he has ticked of it. [now]: the piece the last change was about. */
data class Series(val events: List<Event>, val done: Set<EventDone> = emptySet(), val now: Event? = null)

private val Event.first get() = if (link != 0L) link else id
fun Life.series(e: Event) = events.filter { it.first == e.first }.let { l -> Series(l, eventsDone.filter { d -> l.any { it.id == d.event } }.toSet()) }

private fun ended(e: Event, last: Long) = if (e.until in 1..last) e else e.copy(until = last)
/** A weekly one changes with its whole week, a monthly one with its month. */
private fun span(day: Long, every: Int) = when (every) { Event.DAY -> day; Event.WEEK -> weekOf(day); else -> LocalDate.ofEpochDay(day).withDayOfMonth(1).toEpochDay() }
private fun spanEnd(day: Long, every: Int) = when (every) { Event.DAY -> day; Event.WEEK -> weekOf(day) + 6; else -> LocalDate.ofEpochDay(day).let { it.withDayOfMonth(it.lengthOfMonth()).toEpochDay() } }
/** Which day of the month it is for, when it is not the day it now begins on: that is kept as long as he leaves the day alone. */
fun dateOf(e: Event?, seen: Long, day: Long, every: Int): Int = if (e != null && e.again && e.every == Event.MONTH && every == Event.MONTH && day == seen) e.anchor else 0

/** [days] as they are kept with an activity that begins on [day]: only when they are more than that one. */
fun daysOf(days: Int, day: Long): Int = if (days == bitOf(day)) 0 else days

/** Nothing of it comes from [from] on. What was before stays. */
fun Series.stopped(from: Long): Series { val l = events.filter { it.day < from }.map { if (it.again) ended(it, from - 1) else it }; return Series(l, done.filter { d -> l.any { it.id == d.event && (!it.again || it.on(d.day)) } }.toSet()) }
/** [e] goes, and what it was to go on as. What he did on its days stays done. */
fun Series.without(e: Event): Series = if (e.again) stopped(e.day).copy(done = done) else Series(events.filter { it.id != e.id }, done)

/** [e] is carried to another day or part of the week. What comes every day has no other day to go to. */
fun Series.moved(e: Event, seen: Long, day: Long, part: Int, today: Long): Series =
    changed(e, seen, e.copy(day = if (e.again && e.every == Event.DAY) seen else day, part = part, minute = if (e.minute < 0 || partOf(e.minute) == part) e.minute else partHour[part] * 60,
        // of several weekdays, only the one he carried is another now
        date = if (e.again && e.every == Event.WEEK) daysOf(e.days and bitOf(seen).inv() or bitOf(day), day) else e.date), today, true)

/** [e], opened on [seen], is now [new]. A new name, colour or tone is one for all of it. Another time or day holds from that day on, and what was before stays as it was; given a later week, month or day, it goes on as it is until then. */
fun Series.changed(e: Event, seen: Long, to: Event, today: Long, carried: Boolean = false): Series {
    // one of several weekdays begins again with the first of them that is not over in the week he changes; when what it goes on as begins before his day, only the one he touched is carried over it
    val new = if (e.again && e.every == Event.WEEK && to.again && to.every == Event.WEEK && to.day > seen && to.day <= weekOf(seen) + 6) if (events.any { it.again && it.day in seen + 1..to.day }) to.copy(date = 0) else (seen..to.day).first { to.days and bitOf(it) != 0 }.let { to.copy(day = it, date = daysOf(to.days, it)) } else to
    if (!e.again && !new.again) { val x = new.copy(link = e.link, until = 0, date = 0); return Series(events.map { if (it.id == e.id) x else it }, done, x) }
    val after = events.filter { it.id != e.id && it.day > e.day }.sortedBy { it.day }; val kind = e.again && new.again && new.every == e.every
    /** What a later piece had as [e] has it, it goes on having as he has it now. */
    fun like(p: Event) = p.copy(title = if (p.title == e.title) new.title else p.title, color = if (p.color == e.color) new.color else p.color, sound = if (p.sound == e.sound) new.sound else p.sound, loud = if (p.loud == e.loud) new.loud else p.loud, before = if (p.before == e.before) new.before else p.before, alarm = if (p.alarm == e.alarm) new.alarm else p.alarm).let { if (p.minute == e.minute && p.part == e.part) it.copy(minute = new.minute, part = new.part) else it }
    if (kind && new.day == seen && (e.every != Event.WEEK || new.days == e.days) && new.minute == e.minute && new.part == e.part) { val x = new.copy(day = e.day, until = e.until, date = e.date, link = e.link); return Series(events.map { if (it.id == e.id) x else if (it in after) like(it) else it }, done, x) }

    // his day is past the end of this piece: he means the one that holds then, and says anew what was only to come
    val near = carried || kind && span(new.day, e.every) == span(seen, e.every); val own = !e.again || e.until == 0L || new.day <= e.until || near && (carried || after.none { it.again && it.day <= new.day })
    val gone = if (kind && own) emptyList() else if (!e.again) after else after.filter { it.day > today }; val begun = after - gone.toSet()
    val base = if (own || !new.again) e else begun.lastOrNull { it.day <= new.day } ?: begun.firstOrNull() ?: e; val rest = if (new.again) begun.filter { it.day > base.day } else emptyList(); val open = gone.isNotEmpty() && rest.isEmpty()
    val last = when {
        base.id != e.id -> new.day - 1
        !new.again -> done.filter { it.day in seen until new.day }.maxOfOrNull { it.day } ?: (minOf(seen, new.day) - 1)     // what he has done stays
        near -> minOf(seen, new.day) - 1
        kind && new.day > seen -> span(new.day, e.every) - 1
        else -> new.day - 1
    }
    val kept = (events - gone.toSet()).mapNotNull { p -> if (p in rest) like(p) else if (p.day > last) null else if (!p.again) p else if (open && p.id == base.id) ended(p.copy(until = 0), minOf(last, (after.filter { it !in gone && it.day in p.day + 1..last }.minOfOrNull { it.day } ?: (last + 1)) - 1)) else ended(p, last) }
    val then = rest.firstOrNull { it.again && it.day > new.day }?.day ?: 0; val stays = kept.any { it.id == base.id }
    // one that ends goes on ending in the same week or month, whatever its day there
    val end = if (!kind || base.until == 0L) base.until else spanEnd((base.until downTo base.day).first { base.on(it) }, base.every).let { if (then > new.day) minOf(it, then - 1) else it }
    val now = new.copy(id = if (stays) Ids.next() else base.id, link = if (stays) e.first else base.link, date = if (!new.again) 0 else if (new.every == Event.WEEK) daysOf(new.days, new.day) else dateOf(e, seen, new.day, new.every),
        until = if (!new.again || open) 0 else if (then > new.day && base.until < new.day) then - 1 else if (base.until == 0L || !own && new.day > base.until) 0 else maxOf(end, new.day))
    // what he has ticked goes along: to the same day, or to the new day of its week or month
    fun to(p: Event, d: Long): Long? = (if (p.again && now.again && now.every == Event.WEEK && now.on(d)) d else if (p.id == e.id && d == seen && (near || new.day <= seen)) to.day else if (!p.again || !now.again || p.every != now.every || now.every == Event.DAY) d else span(d, now.every).let { s -> (s..s + 30).firstOrNull { now.on(it) && span(it, now.every) == s } })?.takeIf { now.on(it) }
    val ticks = done.mapNotNull { t -> val k = kept.firstOrNull { it.id == t.event }; if (k != null && k.on(t.day)) t else events.first { it.id == t.event }.takeIf { it !in gone && it.on(t.day) }?.let { p -> to(p, t.day) }?.let { EventDone(now.id, it) } }.toSet()
    val l = kept + now; val goes = { x: List<Event> -> x.any { it.again && it.until == 0L } }; if (!new.again || !goes(events) || goes(l)) return Series(l, ticks, now)
    // what went on without an end does not get one by being moved about
    val far = l.filter { it.again }.maxBy { it.day }.let { it.copy(until = 0) }; return Series(l.map { if (it.id == far.id) far else it }, ticks, if (far.id == now.id) far else now)
}
