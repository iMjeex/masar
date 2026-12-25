package com.imjeex.masar.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Build
import android.os.PowerManager
import android.system.Os
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.abs

/** One thing to say: a piece [start, end) of a book page's text. [pause]: the silence after it, in milliseconds. */
class Say(val page: Int, val start: Int, val end: Int, val text: String, val last: Boolean, val pause: Int)

/**
 * The natural Arabic voices: the Phonon model (Gradium, CC BY-NC 4.0, so this app is not to be sold with it), run on the
 * phone with no internet. It comes inside the app and is unpacked the first time it speaks.
 */
object Phonon {
    class Person(val id: String, val name: String, val about: String)
    val people = listOf(
        Person("ammar", "عمّار", "صوت رجل، دافئ وهادي"), Person("bilal", "بلال", "صوت رجل، رزين ومهذّب"), Person("suhaib", "صهيب", "صوت رجل، خشن وودود"),
        Person("asma", "أسماء", "صوت امرأة، واضح ومشرق"), Person("zainab", "زينب", "صوت امرأة، عميق ومطمئن"), Person("tala", "تالا", "صوت امرأة، مبحوح شوي وودود"))
    /** Said when a voice is chosen with no book being read. */
    const val HELLO = "كان الضوء يسقط على الرف كل مساء. هل سمعت هذا الصوت؟ يا لها من ليلة جميلة!"

    private const val DIR = "phonon"
    private const val ROOM = 150_000_000L
    private val lock = Any()
    private var tts: PhononTTS? = null
    @Volatile private var broken = false
    private var inside: Boolean? = null

    /** False on a phone whose processor lacks what the engine was built for: there the phone's own voice reads. */
    private val able: Boolean by lazy {
        if (Build.SUPPORTED_64_BIT_ABIS.firstOrNull() != "arm64-v8a") Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        else runCatching { File("/proc/cpuinfo").readLines().first { it.startsWith("Features") }.split(' ', '\t').let { "asimddp" in it && "asimdhp" in it } }.getOrDefault(false)
    }
    fun available(ctx: Context) = !broken && able && (inside ?: runCatching { "model.q8.gguf" in ctx.assets.list(DIR).orEmpty() }.getOrDefault(false).also { inside = it })
    /** The phone has no room for the unpacked voice. */
    class NoRoom : java.io.IOException("no room for the voice")

    /** The model is slow to load: it is kept for the next sentence, and let go by [release]. Blocks; one caller at a time. */
    fun <T> use(ctx: Context, voice: String, work: (PhononTTS) -> T): T = synchronized(lock) {
        val t = tts ?: unpack(ctx).let { dir -> try {
            // two threads read faster than they speak and leave the rest of the phone alone
            Os.setenv("RAYON_NUM_THREADS", "${(Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)}", true)
            PhononTTS(dir.path, "ar").also { tts = it }
        } catch (e: Throwable) { broken = true; throw e } }
        t.setVoice(voice.takeIf { it in t.voices } ?: people[0].id)
        work(t)
    }
    fun release() = synchronized(lock) { tts?.close(); tts = null }

    private fun unpack(ctx: Context): File {
        val dir = File(ctx.filesDir, DIR); val done = File(dir, "done")
        val stamp = "${ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime}"
        if (done.exists() && done.readText() == stamp) return dir
        fun copy(from: String, to: File) {
            val inside = ctx.assets.list(from).orEmpty()
            if (inside.isNotEmpty()) { to.mkdirs(); inside.forEach { copy("$from/$it", File(to, it)) } }
            else ctx.assets.open(from).use { i -> to.outputStream().use { i.copyTo(it, 1 shl 18) } }
        }
        dir.deleteRecursively(); if (ctx.filesDir.usableSpace < ROOM) throw NoRoom()
        try { copy(DIR, dir); done.writeText(stamp) } catch (e: Throwable) { dir.deleteRecursively(); throw e }
        return dir
    }
}

/** Says one thing after another: one thread makes the sound a little ahead, the other plays it. */
class PhononPlayer(private val ctx: Context, private val voice: String, private val speed: Float, private val next: () -> Say?,
                   private val onStart: (Say) -> Unit, private val onEnd: () -> Unit, private val onFail: (Throwable) -> Unit) {
    @Volatile private var stopped = false
    private val ahead = LinkedBlockingQueue<Any>()             // Say: its sound follows; FloatArray: sound; END
    @Volatile private var track: AudioTrack? = null
    private val waiting = AtomicLong()                         // samples made and not yet played
    /** Before the first word, and if the making falls behind, no sound keeps the phone awake with its screen off: this does. */
    private val awake = ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "masar:voice").apply { setReferenceCounted(false) }

    private fun put(x: Any): Boolean {
        while (!stopped && waiting.get() > RATE * AHEAD) Thread.sleep(100)
        if (stopped) return false
        if (x is FloatArray) waiting.addAndGet(x.size.toLong())
        ahead.add(x); return true
    }

    fun start() {
        awake.acquire(TEN_MINUTES)
        thread(name = "phonon-make") {
            try {
                Phonon.use(ctx, voice) { tts ->
                    while (!stopped) {
                        val s = next() ?: break
                        if (!put(s)) break
                        // the model ends with up to a second and a half of silence: ours is measured
                        val quiet = ArrayList<FloatArray>()
                        tts.speak(s.text) { pcm ->
                            if (pcm.none { abs(it) > 0.012f }) quiet.add(pcm) else { quiet.forEach { put(it) }; quiet.clear(); put(pcm) }
                            !stopped
                        }
                        put(FloatArray(RATE / 1000 * s.pause))
                    }
                }
                put(END)
            } catch (e: Throwable) { if (!stopped) { stopped = true; onFail(e) } }
        }
        thread(name = "phonon-play") {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            var out: AudioTrack? = null
            try {
                val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
                val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min * 2, RATE * 4 / 4)).build()
                out = t; track = t
                runCatching { t.playbackParams = PlaybackParams().allowDefaults().setSpeed(speed).setPitch(1f) }
                var written = 0L
                while (!stopped) {
                    val x = ahead.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    when (x) {
                        is Say -> { awake.acquire(TEN_MINUTES); onStart(x) }
                        is FloatArray -> {
                            waiting.addAndGet(-x.size.toLong()); var at = 0
                            while (at < x.size && !stopped) { val n = t.write(x, at, x.size - at, AudioTrack.WRITE_BLOCKING); if (n < 0) error("the sound stopped ($n)"); at += n; written += n; if (t.playState != AudioTrack.PLAYSTATE_PLAYING && !stopped) t.play() }
                        }
                        else -> {
                            t.stop()          // what is written is still played to its end
                            var was = -1L
                            while (!stopped) { val h = t.playbackHeadPosition.toLong() and 0xffffffffL; if (h >= written || h == was) break; was = h; Thread.sleep(250) }
                            if (!stopped) { stopped = true; onEnd() }
                        }
                    }
                }
            } catch (e: Throwable) { if (!stopped) { stopped = true; onFail(e) } }
            finally { track = null; runCatching { out?.release() }; runCatching { awake.release() } }
        }
    }

    fun stop() { stopped = true; ahead.clear(); runCatching { track?.pause(); track?.flush() } }

    private companion object { const val RATE = 24_000; const val AHEAD = 25L /* seconds */; const val TEN_MINUTES = 600_000L; val END = Any() }
}
