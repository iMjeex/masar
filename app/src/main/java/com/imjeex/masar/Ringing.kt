package com.imjeex.masar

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
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.imjeex.masar.data.Event
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.ui.*
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

/** An appointment that rings like an alarm clock: on and on, over a locked screen, until he answers it. */
class RingService : Service() {
    private val main = Handler(Looper.getMainLooper()); private var player: MediaPlayer? = null; private var focus: AudioFocusRequest? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        live = this; val l = now.value
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "المنبه وهو يرن", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC })
        val n = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_flame).setContentTitle(l.joinToString("، ") { it.event.title }.ifEmpty { "موعد" }).setOngoing(true).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        l.lastOrNull()?.let { r ->
            val open = PendingIntent.getActivity(this, 12, Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            n.setContentText("الساعة ${Days.clock(r.event.minute)}").setContentIntent(open).setFullScreenIntent(open, true).addAction(0, "وقّفه", app.act(r.event, r.start, STOP)).addAction(0, "ذكّرني بعد $SOON دقايق", app.act(r.event, r.start, LATER))
        }
        val stands = runCatching { ServiceCompat.startForeground(this, NOTICE, n.build(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0) }.isSuccess
        // answered before it stood here
        if (l.isEmpty() || !stands) { end(); return START_NOT_STICKY }
        sound(l.last().event.sound); main.removeCallbacksAndMessages(null); main.postDelayed({ unanswered() }, LONGEST)
        return START_NOT_STICKY
    }
    private fun sound(tone: String) {
        if (player != null) return
        val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        // what was playing waits
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(how).build().also { getSystemService(AudioManager::class.java).requestAudioFocus(it) }
        // the one he picked may be gone from the phone: then its usual one
        for (u in listOfNotNull(tone.takeIf { it.isNotEmpty() }?.let(Uri::parse), RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))) {
            val p = MediaPlayer(); if (runCatching { p.setAudioAttributes(how); p.setDataSource(this, u); p.isLooping = true; p.prepare(); p.start() }.isSuccess) { player = p; break } else p.release()
        }
        @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), how)
    }
    /** Nobody is there: it stops, and what it was for stays among the notices. */
    private fun unanswered() { val l = now.value; now.value = emptyList(); end(); l.forEach { app.tellBegun(it.event, it.start) } }
    private fun end() { main.removeCallbacksAndMessages(null); player?.let { runCatching { it.stop() }; it.release() }; player = null; getSystemService(Vibrator::class.java)?.cancel(); focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }; focus = null; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { end(); if (live === this) live = null; super.onDestroy() }

    data class Ring(val event: Event, val start: Long)
    companion object {
        private const val CHANNEL = "ringing"; private const val NOTICE = 13
        /** As the phone's own clock does, it gives up after ten minutes. */
        private const val LONGEST = 10 * 60_000L
        private var live: RingService? = null
        /** What is ringing. */
        val now = MutableStateFlow<List<Ring>>(emptyList())
        /** False when the phone does not let it ring: then a notice must do. */
        fun ring(app: App, e: Event, start: Long): Boolean {
            now.value = now.value.filter { it.event.id != e.id } + Ring(e, start)
            return runCatching { app.startForegroundService(Intent(app, RingService::class.java)) }.isSuccess.also { if (!it) now.value = emptyList() }
        }
        fun quiet(id: Long) { if (now.value.any { it.event.id == id }) { now.value = now.value.filter { it.event.id != id }; if (now.value.isEmpty()) live?.let { s -> s.main.post { if (now.value.isEmpty()) s.end() } } } }
    }
}

/** Over the locked screen while it rings: what it is for, and the two answers. */
class RingActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) { val ar = Locale.forLanguageTag("ar-SA-u-nu-latn"); super.attachBaseContext(base.createConfigurationContext(android.content.res.Configuration().apply { fontScale = 0f; setLocale(ar) })) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }; enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { val l by RingService.now.collectAsState(); LaunchedEffect(l.isEmpty()) { if (l.isEmpty()) finish() }
            MasarTheme(true, 4) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { RingPage(l, { l.firstOrNull()?.let { app.answer(STOP, it.event.id, it.start) } }) { l.firstOrNull()?.let { app.answer(LATER, it.event.id, it.start) } } } } }
        }
    }
}

@Composable
fun RingPage(l: List<RingService.Ring>, onStop: () -> Unit, onLater: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(EDGE).testTag("ringing"), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icon(Icons.Bell, null, Modifier.size(40.dp), tint = c.tertiary)
        l.forEach { Text(it.event.title, style = t.headlineLarge, color = c.onSurface, textAlign = TextAlign.Center); Text(Days.clock(it.event.minute), style = t.titleLarge, color = c.secondary) }
    }
    MainButton("وقّفه", Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("ring_stop"), onClick = onStop)
    QuietButton("ذكّرني بعد $SOON دقايق", Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp).testTag("ring_later"), onClick = onLater)
}
