package com.imjeex.masar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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
/** From where a change made on [seen] holds: a weekly one changes with its whole week, the others from that day. */
private fun begins(e: Event, seen: Long) = if (e.every == Event.WEEK) weekOf(seen) else seen
/** Ends what comes back, from [from] on; what was before stays. */
fun stopped(e: Event, from: Long) = e.copy(until = begins(e, from) - 1)
fun App.toggleEvent(e: Event, day: Long) = write { if (dao.undoEvent(e.id, day) == 0) dao.putEventsDone(listOf(EventDone(e.id, day))); hush(e); ringEvents() }

/** What is to be written when [e] is carried to another day or part. One that has come back before keeps that: it ends there, and goes on from its new place. What comes every day has no other day to go to. */
fun moved(e: Event, seen: Long, day: Long, part: Int): List<Event> {
    val minute = if (e.minute < 0 || partOf(e.minute) == part) e.minute else partHour[part] * 60
    val new = e.copy(day = if (e.again && e.every == Event.DAY) seen else day, part = part, minute = minute)
    return if (e.again && e.day < begins(e, seen)) listOf(stopped(e, seen), new.copy(id = Ids.next())) else listOf(new)
}
/** What is to be written when one that comes back, opened on [seen], is given another time or day: what was before stays as it was. */
fun changed(e: Event, seen: Long, new: Event): List<Event> {
    val same = new.again && new.every == e.every && new.day == seen && new.minute == e.minute && new.part == e.part
    val on = new.copy(until = if (!new.again || e.until < new.day) 0 else e.until)
    return if (!e.again) listOf(new.copy(until = 0)) else if (same) listOf(on.copy(day = e.day, until = e.until)) else if (e.day < begins(e, seen)) listOf(stopped(e, seen), on.copy(id = Ids.next())) else listOf(on)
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
private const val SOON = 10     // minutes of "remind me later"

/** Hours in which nothing rings. */
data class Quiet(val on: Boolean = false, val from: Int = 0, val to: Int = 0) {
    fun has(ms: Long): Boolean { val m = Clock.minuteOfDay(ms); return on && from != to && (if (from < to) m in from until to else m >= from || m < to) }
    /** When the quiet around [ms] is over. */
    fun end(ms: Long): Long { val day = Days.of(ms, 0); return eventMs(if (Clock.minuteOfDay(ms) < to) day else day + 1, to) }
}
val Prefs.hush get() = Quiet(quiet, quietFrom, quietTo)

/** One time something begins. */
private data class Time(val e: Event, val day: Long, val at: Long)
/** What begins from yesterday until eight days from now, and the first time after that of what lies further. */
private fun times(l: Life, now: Long): List<Time> {
    val today = Days.of(now, 0); val list = l.events.filter { it.minute >= 0 }
    return list.flatMap { e -> ((today - 1..today + 8).filter { e.on(it) } + listOfNotNull(e.after(today + 8))).filter { !l.isDone(e, it) }.map { Time(e, it, eventMs(it, e.minute)) } }
}
/** Every reminder that is to come: when, for what, and when that begins. In the quiet hours only what he marked is heard. */
fun reminders(l: Life, now: Long, q: Quiet = Quiet()): List<Triple<Long, Event, Long>> =
    times(l, now).flatMap { x -> LEADS.map { Triple(x.at - it * 60_000L, x.e, x.at) } }.filter { it.first > now && (it.second.loud || !q.has(it.first)) }.sortedBy { it.first }
/** What began in the quiet hours and was not announced at all, by the end of those hours. */
fun missed(l: Life, now: Long, q: Quiet): Map<Long, List<Event>> =
    times(l, now).filter { x -> !x.e.loud && q.has(x.at) && LEADS.all { q.has(x.at - it * 60_000L) } }.sortedBy { it.at }.groupBy({ q.end(it.at) }, { it.e })

private fun App.eventWait(at: Long) = PendingIntent.getBroadcast(this, 5, Intent(this, EventReceiver::class.java).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
private fun App.wakeAt(ms: Long, what: PendingIntent) { val am = getSystemService(AlarmManager::class.java); try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, what) } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, what) } }
/** Sets the next reminder, or the end of the quiet hours when there is something to tell then, or none. */
suspend fun App.ringEvents() {
    val now = Clock.now(); val l = lifeNow(); val q = prefsNow().hush
    val next = listOfNotNull(reminders(l, now, q).firstOrNull()?.first, missed(l, now, q).keys.filter { it > now }.minOrNull()).minOrNull()
    if (next == null) getSystemService(AlarmManager::class.java).cancel(eventWait(0)) else wakeAt(next, eventWait(next))
}
/** Says what was due at [at]. Each appointment has one notice, and the next one takes its place. */
suspend fun App.sayEvents(at: Long) {
    val now = Clock.now(); val l = lifeNow(); val q = prefsNow().hush
    reminders(l, at - 1, q).filter { it.first == at && it.third > now }.forEach { (_, e, start) -> tell(e, start) }
    missed(l, at - 1, q)[at]?.let { tellMissed(it) }
}
private fun App.week(code: Int) = PendingIntent.getActivity(this, code, Intent(this, MainActivity::class.java).putExtra("tab", "WEEK"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/** A channel's tone cannot be changed once it is there, so every tone he picks has a channel of its own. */
private fun App.channelOf(sound: String): String {
    val id = if (sound.isEmpty()) CHANNEL else "${CHANNEL}_${sound.hashCode().toUInt().toString(16)}"; val name = if (sound.isEmpty()) "المواعيد" else "المواعيد: ${toneName(sound)}"
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(true); if (sound.isNotEmpty()) setSound(Uri.parse(sound), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
    }); return id
}
fun Context.toneName(sound: String): String = if (sound.isEmpty()) "صوت الجوال" else runCatching { RingtoneManager.getRingtone(this, Uri.parse(sound))?.getTitle(this) }.getOrNull() ?: "صوت مختار"
private fun App.act(e: Event, start: Long, what: String) = PendingIntent.getBroadcast(this, noticeId(e), Intent(this, EventReceiver::class.java).setAction(what).putExtra("event", e.id).putExtra("start", start), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
private fun App.tell(e: Event, start: Long) {
    val now = Clock.now(); val left = ((start - now + 59_999) / 60_000).toInt()
    getSystemService(NotificationManager::class.java).notify("event", noticeId(e), NotificationCompat.Builder(this, channelOf(e.sound)).setSmallIcon(R.drawable.ic_flame).setContentTitle(e.title)
        .setContentText(if (left > 0) "بعد ${minutes(left)}، الساعة ${Days.clock(e.minute)}" else "بدأ الساعة ${Days.clock(e.minute)}").setContentIntent(week(6)).setAutoCancel(true)
        .addAction(0, "تم", act(e, start, DONE)).addAction(0, "ذكرني بعد $SOON دقايق", act(e, start, LATER))
        .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setTimeoutAfter((start - now).coerceAtLeast(0) + 15 * 60_000L).build())
}
private fun App.tellMissed(l: List<Event>) {
    val lines = l.map { "${it.title}، ${Days.clock(it.minute)}" }
    getSystemService(NotificationManager::class.java).notify(3, NotificationCompat.Builder(this, channelOf("")).setSmallIcon(R.drawable.ic_flame).setContentTitle("فاتك في وقت الهدوء").setContentText(lines.joinToString("، "))
        .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } }).setContentIntent(week(7)).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build())
}
private const val DONE = "done"
private const val LATER = "later"
private const val AGAIN = "again"
/** What he pressed under a notice, or the time he asked for has come. */
suspend fun App.answer(what: String, id: Long, start: Long) {
    val l = lifeNow(); val e = l.events.firstOrNull { it.id == id } ?: return; val day = Days.of(start, 0)
    when (what) {
        DONE -> { write { dao.putEventsDone(listOf(EventDone(id, day))); hush(e); ringEvents() }.join() }
        LATER -> { hush(e); wakeAt(Clock.now() + SOON * 60_000L, act(e, start, AGAIN)) }
        // unless it was done, moved or stopped meanwhile
        AGAIN -> if (!l.isDone(e, day) && e.on(day) && e.minute >= 0 && eventMs(day, e.minute) == start) tell(e, start)
    }
}
class EventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val wait = goAsync(); val app = ctx.app; val what = intent.action
        app.scope.launch { try { if (what != null) app.answer(what, intent.getLongExtra("event", 0), intent.getLongExtra("start", 0)) else { app.sayEvents(intent.getLongExtra("at", 0)); app.ringEvents() } } finally { wait.finish() } }
    }
}
