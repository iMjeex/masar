package com.imjeex.masar

import android.media.RingtoneManager
import android.media.AudioAttributes
import kotlinx.coroutines.flow.onEach
import android.app.AlarmManager
import android.app.Application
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
import com.imjeex.masar.pdf.Chapter
import com.imjeex.masar.pdf.ChapterFinder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val Context.app get() = applicationContext as App

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { MasarDb.open(this) }
    val dao get() = db.dao()
    val library by lazy { Library(db, filesDir) }
    val importer by lazy { BookImporter(this, library) }
    private val writing = Mutex()

    val all: StateFlow<All> by lazy {
        val life = combine(dao.habits(), dao.done(), dao.sessions(), dao.moods(), dao.settings()) { h, d, s, m, p -> All(true, Prefs.of(p), h, d.toSet(), s, m, read = ReadPrefs.of(p)) }
        val plans = combine(dao.months(), dao.incomes(), dao.dues(), dao.plans()) { m, i, d, p -> Money(m, i, d, p) }
        val money = combine(plans, dao.categories(), dao.items(), dao.spends()) { m, c, i, s -> m.copy(everyCategory = c, everyItem = i, spends = s) }
        val week = combine(dao.events(), dao.eventsDone(), dao.focus(), dao.reviews()) { e, d, f, r -> Life(e, d.toSet(), f, r) }
        val pages = combine(dao.books(), dao.readings(), dao.journal()) { b, r, j -> Life(books = b, readings = r, journal = j) }
        val more = combine(week, pages, dao.aims(), dao.steps(), dao.sleeps()) { w, p, a, s, z -> w.copy(books = p.books, readings = p.readings, journal = p.journal, aims = a, steps = s, sleeps = z) }
        val shelf = combine(library.dao.shelves(), library.dao.highlights(), library.dao.words(), ::Triple)
        combine(life, money, more, shelf, dao.courses()) { l, m, o, (s, h, w), k -> val (aside, own) = o.books.partition { it.guest }; val (its, marks) = h.partition { it.bookId < 0 }; val (new, words) = w.partition { it.bookId < 0 }
            l.copy(money = m, life = o.copy(books = own, shelves = s, marks = marks, words = words), courses = k, aside = Life(books = aside, marks = its, words = new)) }
            .onEach { Days.h24 = it.prefs.h24 }.stateIn(scope, SharingStarted.Eagerly, All())
    }

    /** Every change goes through here, one after the other, in the order he made them. */
    fun write(f: suspend App.() -> Unit) = scope.launch(start = CoroutineStart.UNDISPATCHED) { writing.withLock { f() } }
    suspend fun prefsNow() = Prefs.of(dao.settingList()).also { Days.h24 = it.h24 }
    suspend fun prefs(f: (Prefs) -> Prefs) = dao.putSettings(f(prefsNow()).rows())
    suspend fun today() = Days.of(Clock.now(), prefsNow().dayStart)

    // ---------------------------------------------------------------- books
    /** A change in the library, in line with every other. */
    fun shelve(f: suspend Library.() -> Unit) = write { library.f() }

    override fun onCreate() { super.onCreate(); val now = System.currentTimeMillis(); scope.launch(Dispatchers.IO) { cacheDir.listFiles { x -> x.name.startsWith("import-") && x.lastModified() < now - 60_000 }?.forEach { it.delete() } } }     // copies that an import cut short left behind
    /** Pages already counted: book, day and page. However often a page is opened in a day, it is one page read. */
    val seenPages: MutableSet<Triple<Long, Long, Int>> = ConcurrentHashMap.newKeySet()

    private val taking = Mutex()
    /** Books that came in and were not looked at yet, or whose look was cut off: their words are taken out of the file, one book after the other. */
    fun takeTexts() = scope.launch(Dispatchers.IO) { taking.withLock {
        library.settle(dao.bookList())
        (library.dao.guests() + dao.bookList()).filter { (it.text < Book.TEXT || library.anew(it.id).exists()) && library.file(it.id).exists() }.sortedByDescending { it.addedAt }.forEach { b -> runCatching { library.takeText(this@App, b.id) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; android.util.Log.w("masar", "text of a book", it) } }
    } }

    private val finder by lazy { ChapterFinder(this, library) }
    private val looking = ConcurrentHashMap<String, Deferred<List<Chapter>>>()
    /** The book's chapters. They are looked for once, and it goes on when the screen is left. */
    suspend fun chapters(b: Book): List<Chapter> {
        val key = "${b.id}:${b.text}:${b.language}"; val job = looking.getOrPut(key) { scope.async(Dispatchers.IO) { finder.find(b) } }
        job.invokeOnCompletion { looking.remove(key, job) }
        return job.await()
    }

    // ---------------------------------------------------------------- habits
    fun toggle(h: Habit, day: Long) = write { if (dao.undo(h.id, day) == 0) dao.putDone(listOf(Done(h.id, day))) }
    fun saveHabit(h: Habit?, name: String, icon: String) = write {
        val l = dao.habitList(); val old = h ?: l.firstOrNull { it.hidden && it.name == name }     // one he had removed comes back with its days
        dao.putHabits(listOf(old?.copy(name = name, icon = icon, hidden = false) ?: Habit((l.maxOfOrNull { it.id } ?: 0) + 1, name, icon, (l.maxOfOrNull { it.position } ?: 0) + 1, today())))
    }
    /** Those he moved, in their new order; the others keep their places. */
    fun orderHabits(ids: List<Long>) = write { val l = dao.habitList(); val by = l.associateBy { it.id }; dao.putHabits(Library.placed(l.map { it.id }, ids.filter { it in by }).mapIndexed { i, id -> by.getValue(id).copy(position = i) }) }
    fun hideHabit(h: Habit, hidden: Boolean) = write { dao.putHabits(listOf(h.copy(hidden = hidden))) }
    /** A line that an older version kept beside the face stays with it. */
    fun moodLevel(day: Long, level: Int) = write { dao.putMoods(listOf(Mood(day, level, dao.moodList().firstOrNull { it.day == day }?.note.orEmpty()))) }
    fun clearMood(day: Long) = write { dao.clearMood(day) }

    // ---------------------------------------------------------------- learning sessions
    fun startSession(field: String, seconds: Int) = write {
        if (prefsNow().run != null) return@write
        val now = Clock.now(); prefs { it.copy(run = Run(now, field, seconds, now + seconds * 1000L)) }; ring(now + seconds * 1000L)
    }
    fun pauseSession() = write {
        val r = prefsNow().run ?: return@write; if (r.pausedLeft != null) return@write
        val left = r.left(Clock.now()); if (left == 0) { close(r); return@write }     // stopped in its last instant: it is finished
        prefs { it.copy(run = r.copy(pausedLeft = left)) }; ring(null)
    }
    fun resumeSession() = write {
        val r = prefsNow().run ?: return@write; val left = r.pausedLeft ?: return@write
        val end = Clock.now() + left * 1000L; prefs { it.copy(run = r.copy(endAt = end, pausedLeft = null)) }; ring(end)
    }
    /** Ended by hand: the time that was learned is kept, the candle is for a session taken to its end. */
    fun stopSession() = write { end(prefsNow().run ?: return@write) }

    /** Closes a session whose time is up, however the app came to notice; once begun it is not left half done. */
    suspend fun finishIfDue() = withContext(NonCancellable) { writing.withLock { prefsNow().run?.let { if (it.pausedLeft == null && Clock.now() >= it.endAt) close(it) } } }
    /** After a restart of the phone the alarm is gone: finish what is due, or set it again. */
    suspend fun rearm() { finishIfDue(); writing.withLock { prefsNow().run?.let { if (it.pausedLeft == null) ring(it.endAt) }; settle(); freshen(); remind(); sayLate(); catchUp(); ringEvents() } }
    /** He is back in the app. */
    fun back() = write { settle(); sayLate(); catchUp(); ringEvents() }
    private suspend fun close(r: Run) { end(r); if (Clock.now() - r.endAt < 600_000) tellDone(r) }     // hours later it is no news
    private suspend fun end(r: Run) {
        // it belongs to the day on which it was begun, however late it ends
        val left = r.left(Clock.now()); val s = Session(r.startedAt, Days.of(r.startedAt, prefsNow().dayStart), r.field, r.total - left, left == 0)
        if (s.seconds >= 60 || s.candle) dao.putSessions(listOf(s))
        prefs { it.copy(run = null) }; ring(null); if (s.candle) candleLit.tryEmit(s)
    }
    /** Said once for every candle, for the open screen. */
    val candleLit = MutableSharedFlow<Session>(extraBufferCapacity = 1)

    /** Rings at a session's end, and shows it while it runs; null: there is none running. */
    private suspend fun ring(at: Long?) {
        val pi = PendingIntent.getBroadcast(this, 1, Intent(this, SessionReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (at == null) getSystemService(AlarmManager::class.java).cancel(pi) else wakeUp(at, pi)
        SessionService.show(this, if (at == null) null else prefsNow().run)
    }

    /** The app is in front of him. */
    @Volatile var seen = false
    /** Said from the top of the screen, also while the app is open: he may be on another page of it. */
    private fun tellDone(r: Run) {
        val nm = getSystemService(NotificationManager::class.java)
        // his phone holds the notices back: then the open app rings by itself
        if (seen && !nm.areNotificationsEnabled()) { runCatching { RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.apply { audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build() }?.play() }; return }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "نهاية جلسة التعلّم", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(1, NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_flame).setContentTitle("نورت شمعة بطريقك")
            .setContentText("خلصت ${length(r.total / 60)} في ${r.field}").setContentIntent(open).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build())
    }

    // ---------------------------------------------------------------- backup
    suspend fun backup(): String = writing.withLock { Backup.write(BackupData(dao.habitList(), dao.doneList(), dao.sessionList(), dao.moodList(), dao.settingList(), moneyNow(), lifeNow(), dao.courseList())) }
    suspend fun restore(b: BackupData) = writing.withLock {
        val had = dao.settingList().filter { it.name.startsWith(Library.FIXES) }.toSet(); val come = b.settings.filter { it.name.startsWith(Library.FIXES) }.toSet()
        db.replaceAll(b.copy(settings = Prefs.of(b.settings).copy(onboarded = true, run = null, asleepAt = 0, summed = Clock.now(), since = Clock.now(), later = emptyList(), turn = 0, rung = Clock.now()).rows() + ReadPrefs.of(b.settings).rows() + come))
        // words were corrected since, or not yet: such a book's text is taken out of its file anew, with the corrections of the backup
        ((had - come) + (come - had)).mapNotNull { it.name.removePrefix(Library.FIXES).toLongOrNull() }.toSet().forEach { library.dao.dropPages(it) }
        dao.bookList().forEach { library.anchor(it.id) }; takeTexts(); ring(null); settle(); freshen(); remind(); ringEvents() }

    companion object { private const val CHANNEL = "session" }
}

/** Rings when a session's time is up, also when the app is closed; and wakes after a restart to set the alarm again. */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val wait = goAsync(); val app = ctx.app
        app.scope.launch { try { app.rearm() } finally { wait.finish() } }
    }
}
