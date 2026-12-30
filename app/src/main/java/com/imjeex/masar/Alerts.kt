package com.imjeex.masar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.imjeex.masar.data.Run
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import kotlinx.coroutines.launch

/**
 * What must be heard at its minute is set as an alarm clock: it is the one kind of alarm a phone does not put off to save its
 * battery, also when the app is closed. The phone shows its small clock for it.
 */
fun App.wakeUp(ms: Long, what: PendingIntent) {
    val am = getSystemService(AlarmManager::class.java); val show = PendingIntent.getActivity(this, 8, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    // without the right to be exact it still rings, a little late
    try { am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, show), what) } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, what) }
}

/** While a session runs it stands among the phone's notices with the time that is left, and so the phone does not close the app behind it. */
class SessionService : Service() {
    private val main = Handler(Looper.getMainLooper())
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        live = this; val r = now
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("session_on", "جلسة شغالة", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 9, Intent(this, MainActivity::class.java).putExtra("tab", "LEARN"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, "session_on").setSmallIcon(R.drawable.ic_flame).setContentTitle(if (r == null) "جلسة تعلّم" else "جلسة ${r.field}").setOngoing(true).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setContentIntent(open).setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (r != null) n.setContentText("تخلص الساعة ${Days.clock(Clock.minuteOfDay(r.endAt))}").setWhen(r.endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        runCatching { ServiceCompat.startForeground(this, 9, n.build(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0) }
        // over already, or stopped before it stood here
        if (r == null) { stopSelf(); return START_NOT_STICKY }
        main.removeCallbacksAndMessages(null); main.postDelayed({ app.scope.launch { app.finishIfDue() } }, (r.endAt - Clock.now()).coerceAtLeast(0) + 200)
        return START_NOT_STICKY
    }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); if (live === this) live = null; super.onDestroy() }

    companion object {
        @Volatile private var now: Run? = null; private var live: SessionService? = null
        /** Null: no session is running. From behind a closed app the phone does not let it stand here; the alarm rings all the same. */
        fun show(app: App, r: Run?) { now = r; if (r == null) live?.stopSelf() else runCatching { app.startForegroundService(Intent(app, SessionService::class.java)) } }
    }
}

/** What stands between him and a reminder while the app is closed. */
object Heard {
    fun allowed(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    /** The phone holds the sound of appointments back: he, or the phone, turned it off among its notices. */
    fun silent(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel("events")?.let { it.importance < NotificationManager.IMPORTANCE_DEFAULT } == true
    fun unsilence(ctx: Context) = ctx.first(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, "events"), page(ctx))
    /** May an alarm take the whole locked screen? */
    fun full(ctx: Context) = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    fun letFull(ctx: Context) = ctx.first(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")), page(ctx))
    /** The phone may not put the app to sleep to save its battery. */
    fun awake(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    /** Phones that close apps by a rule of their own, which only he can change. */
    val strict: Boolean get() = Build.MANUFACTURER.lowercase().let { "honor" in it || "huawei" in it }
    private fun Context.first(vararg l: Intent) { l.any { runCatching { startActivity(it) }.isSuccess } }
    private fun page(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
    fun allow(ctx: Context) = ctx.first(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName), page(ctx))
    @Suppress("BatteryLife") fun keepAwake(ctx: Context) = ctx.first(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), page(ctx))
    /** Honor's own list of what may start and run by itself. */
    fun launch(ctx: Context) = ctx.first(*listOf("com.hihonor.systemmanager", "com.huawei.systemmanager").flatMap { p -> listOf("startupmgr.ui.StartupNormalAppListActivity", "appcontrol.activity.StartupAppControlActivity").map { Intent().setComponent(ComponentName(p, "$p.$it")) } + Intent().setComponent(ComponentName(p, "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")) }.toTypedArray(), page(ctx))

    /** A notice a minute from now, to be tried with the app closed. */
    fun tryOut(app: App) = app.wakeUp(Clock.now() + 60_000L, PendingIntent.getBroadcast(app, 10, Intent(app, EventReceiver::class.java).setAction(TRY), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    const val TRY = "try"
    fun tried(app: App) {
        val nm = app.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("try", "تجربة التنبيه", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        nm.notify(4, NotificationCompat.Builder(app, "try").setSmallIcon(R.drawable.ic_flame).setContentTitle("وصلك التنبيه").setContentText("تنبيهات مسار توصلك والتطبيق مغلق").setContentIntent(PendingIntent.getActivity(app, 8, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build())
    }
}
