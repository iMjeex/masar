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
import java.time.LocalDate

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
fun stopped(e: Event, from: Long) = ended(e, begins(e, from) - 1)
private fun ended(e: Event, last: Long) = e.copy(until = if (e.until > 0) minOf(last, e.until) else last)
/** What [e] goes on as, when that is still to come. */
fun Life.next(e: Event, today: Long): Event? = if (!e.again || e.until == 0L) null else events.firstOrNull { it.link == e.id && it.day > maxOf(today, e.until) }
/** All of it goes, also what it was to go on as. */
fun App.dropEvents(l: List<Event>) = write { l.forEach { dao.dropEvent(it.id); hush(it) }; ringEvents() }
fun App.stopEvent(e: Event, from: Long, next: Event?) = write { dao.putEvents(listOf(stopped(e, from))); next?.let { dao.dropEvent(it.id) }; hush(e); ringEvents() }
fun App.toggleEvent(e: Event, day: Long) = write { if (dao.undoEvent(e.id, day) == 0) dao.putEventsDone(listOf(EventDone(e.id, day))); hush(e); ringEvents() }

/** Which day of the month it is for, when it is not the day it now begins on: that is kept as long as he leaves the day alone. */
fun dateOf(e: Event?, seen: Long, day: Long, every: Int): Int = if (e != null && e.again && e.every == Event.MONTH && every == Event.MONTH && day == seen) e.anchor else 0
/** What is to be written when [e] is carried to another day or part. One that has come back before keeps that: it ends there, and goes on from its new place. What comes every day has no other day to go to. */
fun moved(e: Event, seen: Long, day: Long, part: Int): List<Event> {
    val minute = if (e.minute < 0 || partOf(e.minute) == part) e.minute else partHour[part] * 60
    val new = e.copy(day = if (e.again && e.every == Event.DAY) seen else day, part = part, minute = minute, date = dateOf(e, seen, day, e.every))
    val cut = if (e.every == Event.DAY) seen else minOf(seen, day)
    return if (e.again && e.day < begins(e, cut)) listOf(stopped(e, cut), new.copy(id = Ids.next(), link = e.id)) else listOf(new)
}
/** What is to be written when one that comes back, opened on [seen], is given another time or day: what was before stays as it was. Given a later week, month or day, it goes on as it is until then. */
fun changed(e: Event, seen: Long, new: Event, next: Event? = null): List<Event> {
    val same = new.again && new.every == e.every && new.day == seen && new.minute == e.minute && new.part == e.part; val kind = new.again && new.every == e.every
    val on = new.copy(until = if (!new.again || e.until < new.day) 0 else e.until, date = if (new.again) dateOf(e, seen, new.day, new.every) else 0)
    if (!e.again) return listOf(new.copy(until = 0, date = 0)); if (same) return listOf(on.copy(day = e.day, until = e.until, date = e.date))
    // it ends by itself, and what it goes on as is what he means
    if (next != null && new.day > e.until) return listOf(e, on.copy(id = next.id, link = e.id, until = next.until))
    val later = LocalDate.ofEpochDay(new.day).withDayOfMonth(1) > LocalDate.ofEpochDay(seen).withDayOfMonth(1)
    val cut = if (!new.again || kind && e.every == Event.MONTH && !later) minOf(seen, new.day) else new.day; val last = if (kind) begins(e, cut) - 1 else cut - 1
    return if (e.day <= last) listOf(ended(e, last), on.copy(id = Ids.next(), link = e.id)) else listOf(on)
}
/** Writes what [moved] or [changed] gave for [old], opened on [seen]. What he has ticked goes along with it: to the one it goes on as, or to its new day in the same week. */
fun App.putEvents(l: List<Event>, old: Event? = null, seen: Long = 0) = write { dao.putEvents(l); ticks(l, old, seen)?.let { (to, from, till, by) -> dao.carryTicks(old!!.id, to, from, till, by) }; l.forEach { hush(it) }; ringEvents() }
fun App.putBack(old: Event, written: List<Event>, seen: Long, next: Event? = null) = write {
    ticks(written, old, seen)?.let { (to, from, till, by) -> dao.carryTicks(to, old.id, if (to == old.id) from + by else Long.MIN_VALUE, if (to == old.id && till != Long.MAX_VALUE) till + by else Long.MAX_VALUE, -by) }
    written.filter { it.id != old.id }.forEach { dao.dropEvent(it.id) }; dao.putEvents(listOfNotNull(old, next)); ringEvents()
}
private data class Ticks(val to: Long, val from: Long, val till: Long, val by: Long)
private fun ticks(l: List<Event>, old: Event?, seen: Long): Ticks? {
    if (old == null || !old.again || l.first() == old) return null; val new = l.last(); val cut = l.first().until + 1; val kind = new.again && new.every == old.every
    fun inWeek(d: Long) = d - weekOf(d)
    val by = if (!kind || old.every == Event.DAY) 0 else if (old.every == Event.WEEK) inWeek(new.day) - inWeek(seen) else new.day - seen
    return if (l.size > 1) { if (kind && old.every == Event.MONTH && cut > seen) null else if (!new.again) (if (new.day == seen) Ticks(new.id, seen, seen, 0) else null) else Ticks(new.id, cut, Long.MAX_VALUE, by) }
    else if (kind && new.day != old.day && weekOf(new.day) == weekOf(old.day)) Ticks(old.id, old.day, Long.MAX_VALUE, by) else null
}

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
/** Every reminder that is to come: when, for what, and when that begins. In the quiet hours only what he marked is heard. When he asked to be reminded [later], that comes, and what would have rung before it does not. */
fun reminders(l: Life, now: Long, q: Quiet = Quiet(), later: List<Later> = emptyList()): List<Triple<Long, Event, Long>> = times(l, now).flatMap { x ->
    val asked = later.lastOrNull { it.event == x.e.id && it.start == x.at }?.at
    (LEADS.map { x.at - it * 60_000L }.filter { (x.e.loud || !q.has(it)) && (asked == null || it > asked + 120_000L) } + listOfNotNull(asked)).map { Triple(it, x.e, x.at) }
}.filter { it.first > now }.sortedBy { it.first }
/** What began in the quiet hours, or just at their end, so that its last reminder was not heard: it is told when they end. */
fun missed(l: Life, now: Long, q: Quiet, later: List<Later> = emptyList(), since: Long = 0): Map<Long, List<Event>> = unheard(l, now, q, later, since).groupBy({ q.end(it.at - 60_000L) }, { it.e })
/** Of the times around [now], those whose last reminder the quiet hours hold back, but for what he asked to hear later and did. */
private fun unheard(l: Life, now: Long, q: Quiet, later: List<Later>, since: Long) = times(l, now).filter { x -> x.at > since && !x.e.loud && q.has(x.at - 60_000L) && later.none { it.told && it.event == x.e.id && it.start == x.at } }.sortedBy { it.at }

private fun App.eventWait(at: Long) = PendingIntent.getBroadcast(this, 5, Intent(this, EventReceiver::class.java).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
private fun App.wakeAt(ms: Long, what: PendingIntent) { val am = getSystemService(AlarmManager::class.java); try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, what) } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, what) } }
/** Sets the next reminder, or the end of the quiet hours when there is something to tell then, or none. */
suspend fun App.ringEvents(now: Long = Clock.now()) {
    val l = lifeNow(); val p = prefsNow(); val q = p.hush
    val next = listOfNotNull(reminders(l, now, q, p.later).firstOrNull()?.first, missed(l, now, q, p.later, p.since).keys.filter { it > now }.minOrNull()).minOrNull()
    if (next == null) getSystemService(AlarmManager::class.java).cancel(eventWait(0)) else wakeAt(next, eventWait(next))
}
/** Says what was due from [at] until [now], for the phone may wake late. Each appointment has one notice, and the next one takes its place. */
suspend fun App.sayEvents(at: Long, now: Long = Clock.now()) {
    val l = lifeNow(); val p = prefsNow(); val q = p.hush
    reminders(l, at - 1, q, p.later).filter { x -> x.first <= now && (x.third > now || p.later.any { it.at == x.first && it.event == x.second.id }) }.associateBy { it.second.id }.values.forEach { (_, e, start) -> tell(e, start) }
    val told = p.later.map { if (it.at in at..now) it.copy(told = true) else it }; if (told != p.later) prefs { it.copy(later = told) }
    val late = missed(l, at - 1, q, told, p.since).filterKeys { it in maxOf(at, p.summed + 1)..now }; if (late.isNotEmpty()) { tellMissed(late.values.flatten()); prefs { it.copy(summed = now) } }
}
/** The quiet hours ended while the phone was off: what he missed in them is told now. */
suspend fun App.sayLate() {
    val now = Clock.now(); val p = prefsNow(); if (!p.quiet) return
    missed(lifeNow(), now, p.hush, p.later, p.since).filterKeys { it > p.summed && it <= now && now - it < 12 * 3_600_000L }.values.flatten().let { if (it.isNotEmpty()) tellMissed(it) }
    prefs { it.copy(summed = now) }
}
/** Other quiet hours. What the ones he is in have held back until now is told first; the new ones begin with nothing behind them. */
fun App.setQuiet(f: (Prefs) -> Prefs) = write {
    val now = Clock.now(); val p = prefsNow(); if (p.hush.has(now)) held(lifeNow(), now, p.hush, p.later, p.since).let { if (it.isNotEmpty()) tellMissed(it) }
    prefs { f(it).copy(summed = now, since = now) }; remind(); ringEvents()
}
/** What has begun in the quiet hours that go on at [now], and was not heard. */
fun held(l: Life, now: Long, q: Quiet, later: List<Later> = emptyList(), since: Long = 0): List<Event> = unheard(l, now, q, later, since).filter { x -> x.at <= now && q.end(x.at - 60_000L) == q.end(now) }.map { it.e }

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
/** With its own tone; and when the phone does not take that one, with its usual one: a reminder must come. */
private fun App.tell(e: Event, start: Long) { if (runCatching { tell(e, start, channelOf(e.sound)) }.isFailure) runCatching { tell(e, start, channelOf("")) } }
private fun App.tell(e: Event, start: Long, channel: String) {
    val now = Clock.now(); val left = ((start - now + 59_999) / 60_000).toInt()
    getSystemService(NotificationManager::class.java).notify("event", noticeId(e), NotificationCompat.Builder(this, channel).setSmallIcon(R.drawable.ic_flame).setContentTitle(e.title)
        .setContentText(if (left > 0) "بعد ${minutes(left)}، الساعة ${Days.clock(e.minute)}" else "بدأ الساعة ${Days.clock(e.minute)}").setContentIntent(week(6)).setAutoCancel(true)
        .addAction(0, "تم", act(e, start, DONE)).addAction(0, "ذكّرني بعد $SOON دقايق", act(e, start, LATER))
        .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setTimeoutAfter((start - now).coerceAtLeast(0) + 15 * 60_000L).build())
}
private fun App.tellMissed(l: List<Event>) {
    val lines = l.map { "${it.title}، ${Days.clock(it.minute)}" }
    getSystemService(NotificationManager::class.java).notify(3, NotificationCompat.Builder(this, channelOf("")).setSmallIcon(R.drawable.ic_flame).setContentTitle("مواعيد وقت الهدوء").setContentText(lines.joinToString("، "))
        .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } }).setContentIntent(week(7)).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build())
}
private const val DONE = "done"
private const val LATER = "later"
/** What he pressed under a notice. */
fun App.answer(what: String, id: Long, start: Long) = write {
    val e = dao.eventList().firstOrNull { it.id == id } ?: return@write; hush(e)
    if (what == DONE) dao.putEventsDone(listOf(EventDone(id, Days.of(start, 0))))
    else { val now = Clock.now(); prefs { p -> p.copy(later = p.later.filter { it.at > now - 3_600_000L && !(it.event == id && it.start == start) } + Later(id, start, now + SOON * 60_000L)) } }
    ringEvents()
}
class EventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val wait = goAsync(); val app = ctx.app; val what = intent.action
        val told = if (what != null) app.answer(what, intent.getLongExtra("event", 0), intent.getLongExtra("start", 0)) else app.write { val now = Clock.now(); try { sayEvents(intent.getLongExtra("at", 0), now) } finally { ringEvents(now) } }
        app.scope.launch { try { told.join() } finally { wait.finish() } }
    }
}
