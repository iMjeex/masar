package com.imjeex.masar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.imjeex.masar.App
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import kotlinx.coroutines.delay

@Composable
fun LearnScreen(all: All, m: Moment, app: App, wish: MutableState<String>, length: MutableIntState) {
    val run = all.prefs.run
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("learn"), Arrangement.spacedBy(GAP)) {
        ScreenTitle("التعلّم", if (run == null) "كل جلسة تخلصها تضوي شمعة" else null)
        AnimatedContent(run != null, label = "session") { going -> if (going) run?.let { Going(it, app) } ?: Box(Modifier.fillMaxWidth()) else Start(all, app, wish, length) }
        Card(Modifier.fillMaxWidth()) {
            val lit = all.candles(m.today)
            CardTitle("شموع اليوم"); Text(if (lit >= all.prefs.candleGoal) "كملت هدفك: ${candles(lit)}" else "ضوّيت $lit من ${all.prefs.candleGoal}", Modifier.testTag("lit"), style = t.bodyMedium, color = c.onSurfaceVariant)
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) { repeat(maxOf(all.prefs.candleGoal, lit).coerceAtMost(12)) { Candle(it < lit, Modifier.size(58.dp, 54.dp), it * 1.7f) } }
        }
        val week = all.week(m.today)
        Card(Modifier.fillMaxWidth()) {
            CardTitle("آخر 7 أيام")
            if (week.isEmpty()) Text("أول جلسة تخلصها، يطلع لك هنا كم تعلمت في كل مجال.", style = t.bodyMedium, color = c.onSurfaceVariant)
            else {
                Text("المجموع ${time(week.sumOf { it.second })}", Modifier.testTag("week_total"), style = t.bodyMedium, color = c.onSurfaceVariant); val most = week.first().second.toFloat()
                week.forEach { (f, s) -> Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) { Text(f, Modifier.weight(1f), style = t.titleSmall); Text(time(s), style = t.titleSmall, color = c.onSurfaceVariant) }; Bar(s / most) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Start(all: All, app: App, wish: MutableState<String>, length: MutableIntState) = Card(Modifier.fillMaxWidth()) {
    val fields = all.prefs.fields; var adding by rememberSaveable { mutableStateOf(false) }; val minutes = if (length.intValue > 0) length.intValue else all.prefs.sessionMinutes
    val field = wish.value.takeIf { it in fields } ?: all.sessions.lastOrNull()?.field?.takeIf { it in fields } ?: fields.firstOrNull().orEmpty()     // a new field is chosen before it has been stored
    val ctx = LocalContext.current; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Candle(false, Modifier.fillMaxWidth().height(112.dp).absoluteOffset(x = 14.dp), flame = false)
    Text("وش تبي تتعلم؟", Modifier.padding(top = 8.dp, bottom = 8.dp), style = t.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.forEach { f -> Chip(f, f == field, Modifier.testTag("field_$f")) { wish.value = f } }
        Chip("مجال جديد", false, Modifier.testTag("new_field"), Icons.Plus) { adding = true }
    }
    Stepper("المدة", minutes, minutes(minutes), 5..180, 5, "minutes") { length.intValue = it }
    if (all.sessions.isNotEmpty()) Unheard()     // before the first session he has not been asked yet
    if (fields.isEmpty()) MainButton("أضف أول مجال", Modifier.fillMaxWidth().testTag("first_field"), Icons.Plus) { adding = true }
    else MainButton("ابدأ", Modifier.fillMaxWidth().testTag("start"), Icons.Play, field.isNotEmpty()) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) runCatching { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        app.startSession(field, minutes * 60)
    }
    if (adding) FieldSheet({ adding = false }) { n -> wish.value = n; app.write { prefs { p -> if (n in p.fields) p else p.copy(fields = p.fields + n) } } }
}

/** One line when the phone would keep the end of a session to itself. */
@Composable
fun Unheard(why: String = "الإشعارات مقفلة، فما راح تسمع نهاية الجلسة وأنت برا التطبيق. اضغط وافتحها") {
    val ctx = LocalContext.current; var heard by remember { mutableStateOf(true) }; val owner = LocalLifecycleOwner.current
    // the wait: while the phone is still asking him, nothing is known
    LaunchedEffect(Unit) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { delay(700); heard = NotificationManagerCompat.from(ctx).areNotificationsEnabled() } }
    if (!heard) TextButton({ runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }, Modifier.fillMaxWidth()) { Text(why, style = t.bodySmall, color = c.error, textAlign = TextAlign.Center) }
}

@Composable
fun FieldSheet(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Sheet(onDismiss, "field_sheet", "مجال جديد") {
        Field(name, { name = it.cut(30) }, "مثل: محاسبة، إكسل، إنجليزي", "field_name")
        MainButton("أضفه", Modifier.fillMaxWidth().testTag("field_save"), enabled = name.isNotBlank()) { onSave(name.trim()); onDismiss() }
    }
}

@Composable
private fun Going(r: Run, app: App) = Card(Modifier.fillMaxWidth()) {
    var now by remember { mutableLongStateOf(Clock.now()) }; var stopping by remember { mutableStateOf(false) }; val paused = r.pausedLeft != null; val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(r) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = Clock.now(); if (!paused && now >= r.endAt) app.finishIfDue(); if (!Live.moving) break; delay(250) } } }
    // the candle stays in sight while he learns
    DisposableEffect(paused) { view.keepScreenOn = !paused; onDispose { view.keepScreenOn = false } }
    val left = r.left(now); val share = 1 - left / r.total.toFloat(); val track = c.surfaceContainerHighest; val ring = c.primary
    Column(Modifier.fillMaxWidth().testTag("going"), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(if (paused) "${r.field} · موقفة" else r.field, style = t.titleMedium, color = c.onSurfaceVariant)
        Box(Modifier.size(250.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) { val w = 9.dp.toPx(); drawArc(track, 0f, 360f, false, style = Stroke(w)); if (share > 0) drawArc(ring, -90f, 360f * share, false, style = Stroke(w, cap = StrokeCap.Round)) }
            Candle(!paused, Modifier.size(176.dp, 164.dp).absoluteOffset(15.dp, (-8).dp))
        }
        Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", Modifier.testTag("left"), style = t.displayLarge, color = c.onSurface, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            if (paused) MainButton("كمّل", Modifier.weight(1f).testTag("resume"), Icons.Play) { app.resumeSession() } else MainButton("وقفة", Modifier.weight(1f).testTag("pause"), Icons.Pause) { app.pauseSession() }
            QuietButton("أنهيها", Modifier.weight(1f).testTag("stop"), Icons.Square) { stopping = true }
        }
        Unheard()
    }
    if (stopping) Ask("تنهيها قبل وقتها؟", if (r.total - left >= 60) "ينحسب لك ${time(r.total - left)} تعلّم. الشمعة تضوي لما تكمل الجلسة لآخرها." else "ما صار لها دقيقة، فما راح تنحسب.", "إيه، أنهيها", { stopping = false }, "كمّل الجلسة") { app.stopSession() }
}
