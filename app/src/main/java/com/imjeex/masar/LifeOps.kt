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

suspend fun App.lifeNow() = Life(dao.eventList(), dao.eventDoneList().toSet(), dao.focusList(), dao.reviewList(), dao.bookList(), dao.readingList(), dao.journalList(), dao.aimList(), dao.stepList(), dao.sleepList(), library.dao.shelfList(), library.dao.highlightList(), library.dao.wordList())

// ---------------------------------------------------------------- the week
/** What was said about it no longer holds. */
private fun App.hush(e: Event) { RingService.quiet(e.id); getSystemService(NotificationManager::class.java).cancel("event", noticeId(e)) }
private fun noticeId(e: Event) = (e.id % 1_000_000_007).toInt()
fun App.saveEvent(e: Event) = Clock.now().let { since -> write { dao.putEvents(listOf(e)); hush(e); changed(since) } }
fun App.dropEvent(e: Event) = write { dao.dropEvent(e.id); hush(e); ringEvents() }
/** Something changed at [since], perhaps moments before it begins: what has begun by now is told, but not what was over when he changed it. */
private suspend fun App.changed(since: Long) { val now = Clock.now(); sayEvents(since + 1, now); ringEvents(now) }
/** What he has made of an activity takes the place of what it was; the other way round it is taken back. */
fun App.swap(old: Series, new: Series) = Clock.now().let { since -> write { db.swap(old, new); old.events.forEach { hush(it) }; changed(since) } }
fun App.toggleEvent(e: Event, day: Long) = write { if (dao.undoEvent(e.id, day) == 0) dao.putEventsDone(listOf(EventDone(e.id, day))); hush(e); ringEvents() }

fun App.saveReview(r: Review) = write { dao.putReviews(listOf(r)) }

// ---------------------------------------------------------------- journal and goals
fun App.saveJournal(j: Journal) = write { if (j.empty) dao.dropJournal(j.day) else dao.putJournal(listOf(j)) }
fun App.saveAim(a: Aim, steps: List<Step>) = write { dao.putAims(listOf(a)); val keep = steps.map { it.id }.toSet(); dao.stepList().filter { it.aim == a.id && it.id !in keep }.forEach { dao.dropStep(it.id) }; dao.putSteps(steps.map { it.copy(aim = a.id) }) }
fun App.hideAim(a: Aim, hidden: Boolean) = write { dao.putAims(listOf(a.copy(hidden = hidden))) }
fun App.tickStep(s: Step) = write { dao.putSteps(listOf(s.copy(done = !s.done))) }

// ---------------------------------------------------------------- an appointment: when it begins, and before it as he chose
private const val CHANNEL = "events"
const val SOON = 10     // minutes of "remind me later"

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
    (x.e.leads.map { x.at - it * 60_000L }.filter { (x.e.loud || !q.has(it)) && (asked == null || it > asked + 120_000L) } + listOfNotNull(asked)).map { Triple(it, x.e, x.at) }
}.filter { it.first > now }.sortedBy { it.first }
/** What began in the quiet hours, so that it was not heard: it is told when they end. */
fun missed(l: Life, now: Long, q: Quiet, later: List<Later> = emptyList(), since: Long = 0): Map<Long, List<Event>> = unheard(l, now, q, later, since).groupBy({ q.end(it.at) }, { it.e })
/** Of the times around [now], those that the quiet hours hold back, but for what he asked to hear later and did. */
private fun unheard(l: Life, now: Long, q: Quiet, later: List<Later>, since: Long) = times(l, now).filter { x -> x.at > since && !x.e.loud && q.has(x.at) && later.none { it.told && it.event == x.e.id && it.start == x.at } }.sortedBy { it.at }

private fun App.eventWait(at: Long) = PendingIntent.getBroadcast(this, 5, Intent(this, EventReceiver::class.java).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/** Sets the next reminder, or the end of the quiet hours when there is something to tell then, or none. */
suspend fun App.ringEvents(now: Long = Clock.now()) {
    val l = lifeNow(); val p = prefsNow(); val q = p.hush
    val next = listOfNotNull(reminders(l, now, q, p.later).firstOrNull()?.first, missed(l, now, q, p.later, p.since).keys.filter { it > now }.minOrNull()).minOrNull()
    if (next == null) getSystemService(AlarmManager::class.java).cancel(eventWait(0)) else wakeUp(next, eventWait(next))
}
/** Says what was due from [at] until [now], for the phone may wake late. Each appointment has one notice, and the next one takes its place. */
suspend fun App.sayEvents(at: Long, now: Long = Clock.now()) {
    val l = lifeNow(); val p = prefsNow(); val q = p.hush
    // of one that has begun only that is told, and not when it is long over
    reminders(l, at - 1, q, p.later).filter { x -> x.first <= now && (x.third > now || x.first >= x.third && now - x.first < LATE) }.associateBy { it.second.id }.values.forEach { (due, e, start) -> tell(e, start, due) }
    val told = p.later.map { if (it.at in at..now) it.copy(told = true) else it }; prefs { it.copy(later = told, rung = now) }
    val late = missed(l, at - 1, q, told, p.since).filterKeys { it in maxOf(at, p.summed + 1)..now }; if (late.isNotEmpty()) { tellMissed(late.values.flatten()); prefs { it.copy(summed = now) } }
}
/** The phone was off, or had closed the app for good, when something began: it is told when he is back. */
suspend fun App.catchUp() { val now = Clock.now(); val p = prefsNow(); if (p.rung == 0L) prefs { it.copy(rung = now) } else sayEvents(maxOf(p.rung + 1, now - LATE), now) }
/** An hour after it began it is no news. */
private const val LATE = 60 * 60_000L
/** The quiet hours ended while the phone was off: what he missed in them is told now. */
suspend fun App.sayLate() {
    val now = Clock.now(); val p = prefsNow(); if (!p.quiet) return
    missed(lifeNow(), now, p.hush, p.later, p.since).filterKeys { it > p.summed && it <= now && now - it < 12 * 3_600_000L }.values.flatten().let { if (it.isNotEmpty()) tellMissed(it) }
    prefs { it.copy(summed = now) }
}
/** Other quiet hours. What the ones he is in have held back until now is told first; the new ones begin with nothing behind them. */
fun App.setQuiet(f: (Prefs) -> Prefs) = write {
    val now = Clock.now(); val p = prefsNow(); if (p.hush.has(now)) held(lifeNow(), now, p.hush, p.later, p.since).let { if (it.isNotEmpty()) tellMissed(it) }
    prefs { f(it).copy(summed = now, since = now, rung = now) }; remind(); ringEvents()
}
/** What has begun in the quiet hours that go on at [now], and was not heard. */
fun held(l: Life, now: Long, q: Quiet, later: List<Later> = emptyList(), since: Long = 0): List<Event> = unheard(l, now, q, later, since).filter { x -> x.at <= now && q.end(x.at) == q.end(now) }.map { it.e }

private fun App.week(code: Int) = PendingIntent.getActivity(this, code, Intent(this, MainActivity::class.java).putExtra("tab", "WEEK"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/** A channel's tone cannot be changed once it is there, so every tone he picks has a channel of its own. */
private fun App.channelOf(sound: String): String {
    val id = if (sound.isEmpty()) CHANNEL else "${CHANNEL}_${sound.hashCode().toUInt().toString(16)}"; val name = if (sound.isEmpty()) "المواعيد" else "المواعيد: ${toneName(sound)}"
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(true); if (sound.isNotEmpty()) setSound(Uri.parse(sound), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
    }); return id
}
fun Context.toneName(sound: String): String = if (sound.isEmpty()) "صوت الجوال" else runCatching { RingtoneManager.getRingtone(this, Uri.parse(sound))?.getTitle(this) }.getOrNull() ?: "صوت مختار"
fun App.act(e: Event, start: Long, what: String) = PendingIntent.getBroadcast(this, noticeId(e), Intent(this, EventReceiver::class.java).setAction(what).putExtra("event", e.id).putExtra("start", start), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/** [due]: when it was to be told. At its time an alarm rings; what comes before that, or late, is a notice. */
private fun App.tell(e: Event, start: Long, due: Long) { if (!(e.alarm && due >= start && Clock.now() - due < 2 * 60_000L && Heard.allowed(this) && RingService.ring(this, e, start))) notice(e, start, if (e.alarm) "" else e.sound) }
/** It rang and nobody answered. */
fun App.tellBegun(e: Event, start: Long) = notice(e, start, "")
/** With its own tone; and when the phone does not take that one, with its usual one: a reminder must come. */
private fun App.notice(e: Event, start: Long, sound: String) { if (runCatching { post(e, start, channelOf(sound)) }.isFailure) runCatching { post(e, start, channelOf("")) } }
private fun App.post(e: Event, start: Long, channel: String) {
    val now = Clock.now(); val left = ((start - now + 59_999) / 60_000).toInt()
    getSystemService(NotificationManager::class.java).notify("event", noticeId(e), NotificationCompat.Builder(this, channel).setSmallIcon(R.drawable.ic_flame).setContentTitle(e.title)
        .setContentText(if (left > 0) "بعد ${minutes(left)}، الساعة ${Days.clock(e.minute)}" else if (now - start < 60_000L) "بدأ الحين، الساعة ${Days.clock(e.minute)}" else "بدأ الساعة ${Days.clock(e.minute)}").setContentIntent(week(6)).setAutoCancel(true)
        .addAction(0, "تم", act(e, start, DONE)).addAction(0, "ذكّرني بعد $SOON دقايق", act(e, start, LATER))
        .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setTimeoutAfter((start - now).coerceAtLeast(0) + 6 * 3_600_000L).build())
}
private fun App.tellMissed(l: List<Event>) {
    val lines = l.map { "${it.title}، ${Days.clock(it.minute)}" }
    getSystemService(NotificationManager::class.java).notify(3, NotificationCompat.Builder(this, channelOf("")).setSmallIcon(R.drawable.ic_flame).setContentTitle("مواعيد وقت الهدوء").setContentText(lines.joinToString("، "))
        .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } }).setContentIntent(week(7)).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build())
}
private const val DONE = "done"
const val LATER = "later"
const val STOP = "stop"
/** What he pressed under a notice. Of alarms that ring together the answer is for all. */
fun App.answer(what: String, id: Long, start: Long) = write {
    val ringing = RingService.now.value.map { it.event.id to it.start }; val all = if (ringing.any { it.first == id }) ringing else listOf(id to start)
    all.forEach { (k, at) ->
        val e = dao.eventList().firstOrNull { it.id == k } ?: return@forEach RingService.quiet(k); hush(e)
        if (what == DONE) dao.putEventsDone(listOf(EventDone(k, Days.of(at, 0))))
        else if (what == LATER) { val now = Clock.now(); prefs { p -> p.copy(later = p.later.filter { it.at > now - 3_600_000L && !(it.event == k && it.start == at) } + Later(k, at, now + SOON * 60_000L)) } }
    }
    ringEvents()
}
class EventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val wait = goAsync(); val app = ctx.app; val what = intent.action
        if (what == Heard.TRY) { Heard.tried(app); return wait.finish() }
        val told = if (what != null) app.answer(what, intent.getLongExtra("event", 0), intent.getLongExtra("start", 0)) else app.write { val now = Clock.now(); try { sayEvents(intent.getLongExtra("at", 0), now) } finally { ringEvents(now) } }
        app.scope.launch { try { told.join() } finally { wait.finish() } }
    }
}
