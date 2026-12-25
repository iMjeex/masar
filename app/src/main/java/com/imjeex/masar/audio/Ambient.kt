package com.imjeex.masar.audio

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.imjeex.masar.R
import com.imjeex.masar.app
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.sin

/** Quiet sounds behind reading. Two players hand over to each other with a fade, so the loop has no seam. */
object Ambient {
    val sounds = listOf(
        Triple("rain", "مطر", R.raw.rain), Triple("fireplace", "نار حطب", R.raw.fireplace), Triple("waves", "بحر", R.raw.waves),
        Triple("birds", "عصافير", R.raw.birds), Triple("night", "ليل", R.raw.summer_night), Triple("wind", "ريح", R.raw.wind),
    )
    /** The sound chosen now, or null. */
    val playing = MutableStateFlow<String?>(null)
    private const val FADE = 2500
    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var cur: MediaPlayer? = null
    private var next: MediaPlayer? = null
    private var held = false

    fun play(ctx: Context, id: String) {
        stop(); app = ctx.applicationContext; held = false
        cur = open(id) ?: return
        playing.value = id
        cur?.start(); main.post(tick)
        if (!plugged) { plugged = true; androidx.core.content.ContextCompat.registerReceiver(app!!, unplugged, android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED) }
    }
    /** Headphones pulled out: the rain does not go on from the speaker. */
    private val unplugged = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: android.content.Intent) = stop() }
    private var plugged = false
    fun stop() {
        main.removeCallbacks(tick)
        listOf(cur, next).forEach { p -> runCatching { p?.release() } }
        cur = null; next = null; playing.value = null
        if (plugged) { plugged = false; runCatching { app?.unregisterReceiver(unplugged) } }
    }
    /** The reader left the screen: silent, and back when it returns. */
    fun hold() { if (cur != null && !held) { held = true; main.removeCallbacks(tick); listOf(cur, next).forEach { p -> runCatching { p?.pause() } } } }
    fun resume() { if (cur != null && held) { held = false; listOf(cur, next).forEach { p -> runCatching { p?.start() } }; main.post(tick) } }

    private fun open(id: String) = runCatching { MediaPlayer.create(app, sounds.first { it.first == id }.third).apply { setVolume(0f, 0f) } }.getOrNull()

    private val tick = object : Runnable {
        override fun run() {
            val c = cur ?: return; val ctx = app ?: return
            runCatching {
                // the voice reading comes first: the sound drops under it
                val level = ctx.app.all.value.read.soundVolume * (if (Voice.state.value?.playing == true) 0.35f else 1f)
                val left = c.duration - c.currentPosition
                if (left <= FADE && next == null) next = playing.value?.let { open(it) }?.also { it.start() }
                fun curve(x: Float) = sin(x.coerceIn(0f, 1f) * PI.toFloat() / 2f)
                val v = level * (if (next == null) curve((c.currentPosition + 100) / FADE.toFloat()) else curve(left / FADE.toFloat()))
                c.setVolume(v, v)
                next?.let { n -> val u = level * curve(n.currentPosition / FADE.toFloat()); n.setVolume(u, u) }
                if (next != null && (left <= 60 || !c.isPlaying)) { c.release(); cur = next; next = null }
            }
            main.postDelayed(this, 60)
        }
    }
}
