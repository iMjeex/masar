package com.imjeex.masar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import kotlinx.coroutines.launch

suspend fun App.lifeNow() = Life(dao.eventList(), dao.eventDoneList().toSet(), dao.focusList(), dao.reviewList(), dao.bookList(), dao.readingList(), dao.journalList(), dao.aimList(), dao.stepList(), dao.sleepList())

// ---------------------------------------------------------------- the week
/** What was said about it no longer holds. */
private fun App.hush(e: Event) = getSystemService(NotificationManager::class.java).cancel("event", noticeId(e))
private fun noticeId(e: Event) = (e.id % 1_000_000_007).toInt()
fun App.saveEvent(e: Event) = write { dao.putEvents(listOf(e)); hush(e); ringEvents() }
fun App.dropEvent(e: Event) = write { dao.dropEvent(e.id); hush(e); ringEvents() }
/** Ends what comes back every week, with the week of [from]; the weeks that were stay. */
fun stopped(e: Event, from: Long) = e.copy(until = weekOf(from) - 1)
fun App.toggleEvent(e: Event, day: Long) = write { if (dao.undoEvent(e.id, day) == 0) dao.putEventsDone(listOf(EventDone(e.id, day))); hush(e); ringEvents() }

/** What is to be written when [e] is carried to another day or part. One that has come back for weeks keeps those weeks: it ends there, and goes on from its new place. */
fun moved(e: Event, seen: Long, day: Long, part: Int): List<Event> {
    val minute = if (e.minute < 0 || partOf(e.minute) == part) e.minute else partHour[part] * 60
    val new = e.copy(day = day, part = part, minute = minute); val week = weekOf(seen)
    return if (e.weekly && e.day < week) listOf(e.copy(until = week - 1), new.copy(id = Ids.next())) else listOf(new)
}
/** What is to be written when a weekly one, opened in the week of [seen], is given another time or day: the weeks before stay as they were. */
fun changed(e: Event, seen: Long, new: Event): List<Event> {
    val week = weekOf(seen); val same = new.weekly && new.day == seen && new.minute == e.minute && new.part == e.part
    val on = new.copy(until = if (!new.weekly || e.until < new.day) 0 else e.until)
    return if (!e.weekly) listOf(new.copy(until = 0)) else if (same) listOf(on.copy(day = e.day, until = e.until)) else if (e.day < week) listOf(stopped(e, seen), on.copy(id = Ids.next())) else listOf(on)
}
fun App.putBack(old: Event, written: List<Event>) = write { written.filter { it.id != old.id }.forEach { dao.dropEvent(it.id) }; dao.putEvents(listOf(old)); ringEvents() }
fun App.putEvents(l: List<Event>) = write { dao.putEvents(l); l.forEach { hush(it) }; ringEvents() }

fun App.saveFocus(f: Focus) = write { dao.putFocus(listOf(f)) }
/** Three a day, and none twice. */
fun App.carryFocus(text: String, day: Long) = write { val l = dao.focusList().filter { it.day == day }; if (l.size < 3 && l.none { it.text == text }) dao.putFocus(listOf(Focus(Ids.next(), day, text))) }
fun App.dropFocus(f: Focus) = write { dao.dropFocus(f.id) }
fun App.saveReview(r: Review) = write { dao.putReviews(listOf(r)) }

// ---------------------------------------------------------------- books
fun App.saveBook(b: Book) = write { dao.putBooks(listOf(b)) }
fun App.dropBook(b: Book) = write { dao.dropBook(b.id); dao.dropReadings(b.id) }
/** He is at [page] now. The last page ends the book. */
fun App.readTo(b: Book, page: Int, day: Long) = write {
    val now = dao.bookList().firstOrNull { it.id == b.id } ?: return@write; val at = page.coerceIn(0, now.pages); val more = at - now.page
    if (more > 0) dao.putReadings(listOf(Reading(Ids.next(), b.id, day, more)))
    // a page corrected downwards takes back what was written too much, the last first
    if (more < 0) { var back = -more; for (r in dao.readingList().filter { it.book == b.id }.sortedByDescending { it.id }) { if (back <= 0) break; val cut = minOf(back, r.pages); back -= cut; if (cut == r.pages) dao.dropReading(r.id) else dao.putReadings(listOf(r.copy(pages = r.pages - cut))) } }
    dao.putBooks(listOf(now.copy(page = at, state = if (at >= now.pages) Book.DONE else Book.READING, startedDay = if (now.startedDay == 0L) day else now.startedDay, doneDay = if (at >= now.pages) (if (now.state == Book.DONE) now.doneDay else day) else 0)))
}

/** The book and its days as they were before the last line. */
fun App.unread(b: Book, days: List<Reading>) = write { dao.dropReadings(b.id); dao.putReadings(days); dao.putBooks(listOf(b)) }

// ---------------------------------------------------------------- journal, goals, sleep
fun App.saveJournal(j: Journal) = write { if (j.empty) dao.dropJournal(j.day) else dao.putJournal(listOf(j)) }
fun App.saveAim(a: Aim, steps: List<Step>) = write { dao.putAims(listOf(a)); val keep = steps.map { it.id }.toSet(); dao.stepList().filter { it.aim == a.id && it.id !in keep }.forEach { dao.dropStep(it.id) }; dao.putSteps(steps.map { it.copy(aim = a.id) }) }
fun App.hideAim(a: Aim, hidden: Boolean) = write { dao.putAims(listOf(a.copy(hidden = hidden))) }
fun App.tickStep(s: Step) = write { dao.putSteps(listOf(s.copy(done = !s.done))) }
fun App.goToSleep() = write { prefs { it.copy(asleepAt = Clock.now()) } }
fun App.wakeUp(save: Boolean = true) = write { val from = prefsNow().asleepAt; val now = Clock.now(); if (save && from > 0 && now - from >= 60_000) dao.putSleeps(listOf(Sleep(from, now))); prefs { it.copy(asleepAt = 0) } }
fun App.saveSleep(old: Sleep?, new: Sleep) = write { if (old != null && old.start != new.start) dao.dropSleep(old.start); dao.putSleeps(listOf(new)) }
fun App.dropSleep(s: Sleep) = write { dao.dropSleep(s.start) }

// ---------------------------------------------------------------- before an appointment: half an hour, 20 minutes, 10, and one
val LEADS = listOf(30, 20, 10, 1)
private const val CHANNEL = "events"
private fun App.eventWait(at: Long) = PendingIntent.getBroadcast(this, 5, Intent(this, EventReceiver::class.java).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** Every reminder of the next eight days, and of the first day of what lies further: when, for what, and when that begins. */
fun reminders(l: Life, now: Long): List<Triple<Long, Event, Long>> {
    val today = Days.of(now, 0)
    return ((today..today + 8) + l.events.map { it.day }.filter { it > today + 8 }).distinct().flatMap { d -> l.on(d).filter { it.minute >= 0 && !l.isDone(it, d) }.flatMap { e -> val at = eventMs(d, e.minute); LEADS.map { Triple(at - it * 60_000L, e, at) } } }.filter { it.first > now }.sortedBy { it.first }
}
/** Sets the next reminder, or none. */
suspend fun App.ringEvents() {
    val am = getSystemService(AlarmManager::class.java); val next = reminders(lifeNow(), Clock.now()).firstOrNull()?.first
    if (next == null) { am.cancel(eventWait(0)); return }
    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, eventWait(next)) } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, eventWait(next)) }
}
/** Says what was due at [at]. Each appointment has one notice, and the next one takes its place. */
suspend fun App.sayEvents(at: Long) {
    val now = Clock.now(); val nm = getSystemService(NotificationManager::class.java)
    reminders(lifeNow(), at - 1).filter { it.first == at && it.third > now }.forEach { (_, e, start) ->
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "المواعيد", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        val left = ((start - now + 59_999) / 60_000).toInt(); val open = PendingIntent.getActivity(this, 6, Intent(this, MainActivity::class.java).putExtra("tab", "WEEK"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify("event", noticeId(e), NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_flame).setContentTitle(e.title).setContentText("بعد ${minutes(left)}، الساعة ${Days.clock(e.minute)}").setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setTimeoutAfter(start - now + 15 * 60_000L).build())
    }
}
class EventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { val wait = goAsync(); val app = ctx.app; val at = intent.getLongExtra("at", 0); app.scope.launch { try { app.sayEvents(at); app.ringEvents() } finally { wait.finish() } } }
}
