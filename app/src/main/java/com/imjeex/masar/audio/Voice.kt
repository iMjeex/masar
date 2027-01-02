package com.imjeex.masar.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.imjeex.masar.MainActivity
import com.imjeex.masar.R
import com.imjeex.masar.app
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/** What the voice is saying: a piece [start, end) of a book page's text, empty while it gets ready. [voice]: who reads, "" for the phone's own voice. */
data class Speaking(val bookId: Long, val page: Int, val start: Int, val end: Int, val playing: Boolean, val voice: String = "")

/** The sleep timer: the voice stops at [at] (the phone's time since it was started), or, when that is 0, where the chapter being read ends: at [page], [offset]. */
data class Sleep(val at: Long, val page: Int = Int.MAX_VALUE, val offset: Int = 0, val minutes: Int = 0)

/** The pieces of a book from one place on. */
class Pieces(private val texts: List<String>, private var page: Int, private var at: Int) {
    fun next(): Say? {
        while (page < texts.size) {
            val t = texts[page]; val r = Voice.piece(t, at)
            if (r == null) { page++; at = 0; continue }
            at = r.last + 1
            // is this the last thing the book says?
            val more = Voice.piece(t, at) != null || (page + 1 until texts.size).any { Voice.piece(texts[it], 0) != null }
            val raw = t.substring(r.first, r.last + 1); val said = Spoken.of(raw, t)
            if (said.none { it.isLetterOrDigit() }) continue
            val whole = said.length < 60 && at >= t.trimEnd().length && Voice.piece(t, 0)?.first == r.first       // a short line alone on its page
            val ends = raw.endsWith('\n') || t.getOrNull(at) == '\n' || whole
            // a title has no mark at its end: it is given a full stop, so that the voice comes down and rests after it. A sentence
            // that goes on, on the next page or after a cut, is given a comma: the voice stays up
            val open = said.lastOrNull()?.isLetterOrDigit() == true
            val pause = when { open && ends -> 750; ends -> 550; said.lastOrNull() in listOf('.', '!', '?', '؟') -> 280; said.lastOrNull() == '؛' -> 200; else -> 60 }
            return Say(page, r.first, r.last + 1, if (!open) said else if (ends || !more) "$said." else "$said،", !more, pause)
        }
        return null
    }
}

/** Reads a book aloud, sentence after sentence and page after page, offline: an Arabic book with one of the natural voices, or with the phone's own. */
object Voice {
    val state = MutableStateFlow<Speaking?>(null)
    /** Set when it could not start: "voice" (no voice for this language on the phone), "engine" (no speech engine), "space" (no room to unpack the natural voice). */
    val problem = MutableStateFlow<String?>(null)
    /** Null: it reads until it is stopped. */
    val sleep = MutableStateFlow<Sleep?>(null)
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var run = 0                      // each start is a new run; late callbacks of an old one are ignored
    private var pieces: Pieces? = null
    private var player: PhononPlayer? = null
    private lateinit var app: Context
    private var texts: List<String> = emptyList()      // the book being read, page by page
    private var title = ""; private var english = false
    private var focus: AudioFocusRequest? = null

    /** The next piece to say from [at]: up to a sentence end, at most [max] letters, cut at a space. Null at the page's end. */
    fun piece(t: String, at: Int, max: Int = 280): IntRange? {
        var s = at.coerceAtLeast(0)
        while (s < t.length && !t[s].isLetterOrDigit()) s++
        if (s >= t.length) return null
        var e = s
        while (e < t.length && e - s < max) {
            val c = t[e]; e++
            if (c == '\n' || c in "!?؟؛" || (c == '.' && (e >= t.length || t[e].isWhitespace() && !short(t, e - 1)))) return s until e
        }
        if (e < t.length) { val comma = maxOf(t.lastIndexOf('،', e - 1), t.lastIndexOf(',', e - 1)); val cut = if (comma > s + max / 2) comma else t.lastIndexOf(' ', e); if (cut > s) e = cut + 1 }
        return s until e
    }

    /** Is the full stop at [i] that of a short form (د. أحمد, ق. م, J. Tixier), and not the end of a sentence? */
    private fun short(t: String, i: Int) = i > 0 && t[i - 1].isLetter() && (i == 1 || !t[i - 2].isLetterOrDigit() && t[i - 2] !in '\u064B'..'\u0652') && t.getOrNull(i + 1) != '\n'

    /** [plain]: with the phone's own voice, because the natural one failed just now. */
    fun start(ctx: Context, bookId: Long, page: Int, offset: Int, plain: Boolean = false) {
        app = ctx.applicationContext
        problem.value = null
        val mine = ++run
        silence()
        // a timer that ran out while the voice was paused, or a chapter left behind meanwhile, does not stop what is asked for now
        sleep.value?.let { if (over(it, page, offset)) wakeUp() }
        val who = app.app.all.value.read.voice
        state.value = Speaking(bookId, page, offset, offset, true, state.value?.voice.orEmpty())
        app.app.scope.launch {
            val lib = app.app.library
            val book = lib.dao.book(bookId); val whole = lib.texts(bookId)
            // the notes at the foot of a page are passed over, unless he put the voice on one himself: then that page is read to its end
            val pages = whole.mapIndexed { i, x -> if (i == page && offset >= Notes.at(x)) x else Notes.without(x) }
            withContext(Dispatchers.Main) {
                if (mine != run) return@withContext
                if (book == null) return@withContext stop()
                texts = pages; title = book.title; english = book.language == "en"; pieces = Pieces(pages, page, offset)
                val natural = !plain && !english && who.isNotEmpty() && Phonon.available(app)
                state.value = state.value?.copy(voice = if (natural) who else "")
                if (natural) return@withContext natural(mine, who)
                if (ready) begin(mine) else {
                    tts?.shutdown()
                    tts = TextToSpeech(app) { ok -> main.post {
                        if (mine != run) { if (ok == TextToSpeech.SUCCESS) ready = true; return@post }
                        if (ok == TextToSpeech.SUCCESS) { ready = true; begin(mine) } else fail("engine")
                    } }
                }
            }
        }
    }

    /** Reads with one of the natural voices. */
    private fun natural(mine: Int, who: String) {
        main.removeCallbacks(letGo)
        val from = pieces ?: return
        player = PhononPlayer(app, who, app.app.all.value.read.voiceSpeed, from::next,
            onStart = { s -> main.post { if (mine == run) saying(s) } },
            onEnd = { main.post { if (mine == run) finished() } },
            // it does not run: the book goes on with the phone's own voice
            onFail = { e -> android.util.Log.e("masar", "natural voice", e); main.post { if (mine == run) { if (e is Phonon.NoRoom) fail("space") else state.value?.let { start(app, it.bookId, it.page, it.start, plain = true) } } } }).also { it.start() }
        attend()
    }
    /** A moment of the voice, to choose by, when no book is being read. */
    fun hello(ctx: Context, who: String) {
        app = ctx.applicationContext; val mine = ++run; silence(); main.removeCallbacks(letGo)
        val one = mutableListOf(Say(0, 0, 0, Phonon.HELLO, true, 0))
        player = PhononPlayer(app, who, 1f, { one.removeFirstOrNull() }, {}, { main.post { if (mine == run) quiet() } },
            { e -> android.util.Log.e("masar", "natural voice", e); main.post { if (mine == run) { quiet(); if (e is Phonon.NoRoom) problem.value = "space" } } }).also { it.start() }
        takeSound(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    }
    /** The model holds a hundred megabytes: it goes when nothing has been read for a while. */
    private val letGo = Runnable { kotlin.concurrent.thread { Phonon.release() } }
    fun quiet() { if (state.value?.playing != true && player != null) { run++; silence(); release() } }
    private fun silence() { heardAt = 0; tts?.stop(); if (player != null) { player?.stop(); player = null; main.removeCallbacks(letGo); main.postDelayed(letGo, 120_000) } }

    private fun fail(why: String) {
        stop(); problem.value = why
        // the next try starts a fresh engine: it may have been updated, replaced or given a new voice meanwhile
        runCatching { tts?.shutdown() }; tts = null; ready = false
    }

    /** Headphones pulled out: the book is not read to the whole room. */
    private val unplugged = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = pause() }
    private var listening = false

    private fun begin(mine: Int) {
        val t = tts ?: return
        val lang = t.setLanguage(Locale.forLanguageTag(if (english) "en-US" else "ar"))
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) return fail("voice")
        t.setSpeechRate(app.app.all.value.read.voiceSpeed)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) { main.post { said(id) } }
            override fun onDone(id: String) { main.post { if (id.startsWith("$run:") && id.endsWith(":last")) finished() } }
            @Deprecated("old name") override fun onError(id: String) { main.post { if (id.startsWith("$run:")) fail("engine") } }
        })
        // one piece waits behind the one being said, so there is no gap
        if (!queue(mine)) return stop()
        queue(mine)
        attend()
    }

    /** Takes the phone's sound, listens for the headphones, and shows the notification. */
    private fun attend() {
        takeSound(AudioManager.AUDIOFOCUS_GAIN)
        runCatching { app.startForegroundService(Intent(app, ListenService::class.java).putExtra("title", title)) }
    }
    private fun takeSound(gain: Int) {
        val am = app.getSystemService(AudioManager::class.java)
        focus?.let { am.abandonAudioFocusRequest(it) }      // else our own earlier request is told it lost, and pauses us
        focus = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause() }, main).build()
            .also { am.requestAudioFocus(it) }
        if (!listening) {
            listening = true
            androidx.core.content.ContextCompat.registerReceiver(app, unplugged, android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun queue(mine: Int): Boolean {
        val s = pieces?.next() ?: return false
        waiting["$mine:${s.page}:${s.start}"] = s
        tts?.speak(s.text, TextToSpeech.QUEUE_ADD, null, "$mine:${s.page}:${s.start}:" + if (s.last) "last" else "more")
        return true
    }
    private val waiting = HashMap<String, Say>()

    private fun said(id: String) {
        if (!id.startsWith("$run:")) return
        saying(waiting.remove(id.substringBeforeLast(':')) ?: return)
        queue(run)
    }

    private fun saying(p: Say) {
        val s = state.value ?: return
        sleep.value?.let { if (over(it, p.page, p.start)) return fallAsleep() }
        state.value = s.copy(page = p.page, start = p.start, end = p.end, playing = true); count(s.bookId, p.page)
        // the place in the book follows the voice even with the screen off
        app.app.shelve { dao.setPlace(s.bookId, com.imjeex.masar.logic.Clock.now(), p.page, p.start, texts.getOrElse(p.page) { "" }.drop(p.start).take(90)) }
    }

    private var heardAt = 0L; private var heard = 0L
    /** With the screen off the reader's own clock stands still: what is listened to then is counted here, sentence by sentence. */
    private fun count(book: Long, page: Int) {
        val now = SystemClock.elapsedRealtime(); val a = app.app; if (heardAt > 0 && !a.seen) heard += minOf(now - heardAt, 120_000); heardAt = now; if (a.seen) return
        val s = heard / 1000; heard %= 1000; val day = com.imjeex.masar.logic.Days.of(com.imjeex.masar.logic.Clock.now(), a.all.value.prefs.dayStart); val n = if (a.seenPages.add(Triple(book, day, page))) 1 else 0
        if (s > 0 || n > 0) a.write { library.addReading(book, s, n, day) }
    }

    /** The sleep timer: after some [minutes]. */
    fun sleepAfter(minutes: Int) { wakeUp(); sleep.value = Sleep(SystemClock.elapsedRealtime() + minutes * 60_000L, minutes = minutes); main.postDelayed(asleep, minutes * 60_000L) }
    /** The sleep timer: where the next chapter begins; null when this is the last one. */
    fun sleepBefore(next: com.imjeex.masar.pdf.Chapter?) { wakeUp(); sleep.value = if (next == null) Sleep(0) else Sleep(0, next.page, next.offset) }
    fun wakeUp() { main.removeCallbacks(asleep); sleep.value = null }
    private fun over(s: Sleep, page: Int, at: Int) = if (s.at > 0) SystemClock.elapsedRealtime() >= s.at else page > s.page || (page == s.page && at >= s.offset)
    private val asleep = Runnable { fallAsleep() }
    /** The time is over: the voice rests at its place in the book, and the sound behind it stops too. */
    private fun fallAsleep() { wakeUp(); pause(); Ambient.stop() }

    fun pause() {
        val s = state.value ?: return quiet()
        run++; silence(); state.value = s.copy(playing = false); release()
    }
    fun resume() { val s = state.value ?: return; start(app, s.bookId, s.page, s.start) }
    /** The sentence after the one being said, or before it. */
    fun step(on: Boolean) {
        val s = state.value ?: return; if (texts.isEmpty()) return
        if (on) { var p = s.page; var from = maxOf(s.end, s.start + 1); while (p < texts.size) { val r = piece(texts[p], from); if (r != null) return start(app, s.bookId, p, r.first); p++; from = 0 }; return }
        var p = s.page; var before = s.start
        while (p >= 0) { var last = -1; var r = piece(texts.getOrElse(p) { "" }, 0); while (r != null && r.first < before) { last = r.first; r = piece(texts[p], r.last + 1) }; if (last >= 0) return start(app, s.bookId, p, last); p--; before = Int.MAX_VALUE }
        start(app, s.bookId, s.page, s.start)
    }
    /** A new speed takes hold from the sentence being said. */
    fun restart() { if (state.value?.playing == true) resume() }
    /** The book is read to its end. */
    private fun finished() { val timed = sleep.value != null; stop(); if (timed) Ambient.stop() }
    fun stop() { run++; wakeUp(); silence(); waiting.clear(); state.value = null; if (::app.isInitialized) release() }

    private fun release() {
        if (listening) { listening = false; runCatching { app.unregisterReceiver(unplugged) } }
        focus?.let { app.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }; focus = null
        // not at once: a service told to start must show its notification before it may be stopped
        main.postDelayed({ if (state.value?.playing != true) app.stopService(Intent(app, ListenService::class.java)) }, 1500)
    }
}

/** Keeps the voice going with the screen off; its notification stops it. */
class ListenService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { Voice.pause(); stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("listen", "الاستماع للكتاب", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, ListenService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, "listen").setSmallIcon(R.drawable.ic_stat_book)
            .setContentTitle(intent?.getStringExtra("title") ?: "مسار").setContentText("يقرأ لك الكتاب").setOngoing(true)
            .setContentIntent(open).addAction(0, "وقّف", stop).build()
        ServiceCompat.startForeground(this, 8, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        if (Voice.state.value?.playing != true) stopSelf()
        return START_NOT_STICKY
    }
    override fun onTaskRemoved(rootIntent: Intent?) { Voice.stop() }
}
