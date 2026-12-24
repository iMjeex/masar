package com.imjeex.masar.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val BREATH_IN = 4
const val BREATH_OUT = 6

@Composable
fun CarePage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) = Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("care"), Arrangement.spacedBy(GAP)) {
    PageTitle("النوم والتنفس", null, back); SleepCards(all, m, app, say); Breath()
}

/** A circle to breathe with: four seconds in, six out. */
@Composable
private fun Breath() = Card(Modifier.fillMaxWidth(), pad = 20) {
    var minutes by rememberSaveable { mutableIntStateOf(1) }; var going by remember { mutableStateOf(false) }; var ended by remember { mutableStateOf(false) }; var second by remember { mutableIntStateOf(0) }; val size = remember { Animatable(0f) }; val feel = LocalHapticFeedback.current; val view = LocalView.current
    val inward = second % (BREATH_IN + BREATH_OUT) < BREATH_IN; val left = minutes * 60 - second
    DisposableEffect(going) { view.keepScreenOn = going; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(going) { if (going) { second = 0; while (second < minutes * 60) { delay(1000); second++ }; feel.performHapticFeedback(HapticFeedbackType.Confirm); going = false; ended = true } }
    LaunchedEffect(going, inward) { if (going) { feel.performHapticFeedback(HapticFeedbackType.SegmentTick); if (inward) size.animateTo(1f, tween(BREATH_IN * 1000, easing = EaseInOutSine)) else size.animateTo(0f, tween(BREATH_OUT * 1000, easing = EaseInOutSine)) } else size.animateTo(0f, tween(700)) }
    CardTitle("تنفّس معي"); Text("شهيق $BREATH_IN ثواني، وزفير $BREATH_OUT", style = t.bodyMedium, color = c.onSurfaceVariant)
    Box(Modifier.fillMaxWidth().height(232.dp), Alignment.Center) {
        val a = c.tertiary; val b = c.primary
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "دائرة التنفس" }) {
            val r = 52.dp.toPx() + 54.dp.toPx() * size.value
            for (i in 3 downTo 1) drawCircle(a.copy(alpha = .10f), r * (1 + .16f * i * (.4f + .6f * size.value)))
            drawCircle(Brush.radialGradient(listOf(b.copy(alpha = .85f), a.copy(alpha = .75f)), center, r), r)
        }
        Text(if (!going) (if (ended) "أحسنت" else "جاهز؟") else if (inward) "شهيق" else "زفير", Modifier.testTag("breath"), style = t.headlineMedium, color = if (dark) Color(0xFF16210F) else Color(0xFF2C1F12))
    }
    if (going) { Text("باقي ${Days.span(left)}", Modifier.fillMaxWidth(), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center); QuietButton("وقف", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("breath_stop")) { going = false } }
    else {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) { listOf(1, 3, 5).forEach { n -> Chip(minutes(n), minutes == n, Modifier.testTag("breath_$n")) { minutes = n } } }
        MainButton("ابدأ", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("breath_go"), Icons.Play) { ended = false; going = true }
    }
}

@Composable
private fun SleepCards(all: All, m: Moment, app: App, say: Say) {
    val l = all.life.sleeps.sortedBy { it.start }; val last = l.lastOrNull(); val at = all.prefs.asleepAt; var edit by remember { mutableStateOf<Sleep?>(null) }; var new by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), pad = 0) {
        NightArc(last, at, m.now, all.prefs.wake)
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            if (at > 0) {
                Text("نمت الساعة ${Days.clock(Clock.minuteOfDay(at))}. نوم العافية.", style = t.bodyLarge); MainButton("صحيت", Modifier.fillMaxWidth().testTag("woke"), Icons.Sunrise) { val from = at; app.wakeUp(); if (m.now - from > 16 * 3_600_000L) say("طوّلت؟ عدّل الوقت من آخر نومة", null) {} }
                TextButton({ app.wakeUp(false) }, Modifier.fillMaxWidth().testTag("not_asleep")) { Text("ما نمت، الغها", style = t.titleSmall, color = c.onSurfaceVariant) }
            } else {
                MainButton("بنام الحين", Modifier.fillMaxWidth().testTag("sleep_now"), Icons.Moon) { app.goToSleep() }
                QuietButton("سجّل نومة فاتت", Modifier.fillMaxWidth().testTag("sleep_add"), Icons.Plus) { new = true }
            }
        }
    }
    Card(Modifier.fillMaxWidth().testTag("sleep_week")) {
        CardTitle("نومك"); val week = l.takeLast(7); val n = nights(l)
        if (week.isEmpty()) Text("سجّل نومك كم يوم، ويطلع لك نمطك هنا.", style = t.bodyMedium, color = c.onSurfaceVariant)
        else {
            Text(n?.let { "غالباً تنام ${Days.clock(it.from)} وتصحى ${Days.clock(it.to)}، حوالي ${hours(it.minutes)}" } ?: "بعد ${days((5 - l.size).coerceAtLeast(1))} يطلع لك نمط نومك", Modifier.testTag("sleep_says"), style = t.bodyMedium, color = c.onSurfaceVariant)
            val most = maxOf(week.maxOf { it.minutes }, 480).toFloat()
            week.reversed().forEach { s -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { edit = s }.padding(vertical = 8.dp).testTag("slept"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Row { Text(Days.date(s.stop), Modifier.weight(1f), style = t.titleSmall); Text(hours(s.minutes), style = t.titleSmall) }; Text("${Days.clock(Clock.minuteOfDay(s.start))} إلى ${Days.clock(Clock.minuteOfDay(s.stop))}", style = t.bodySmall, color = c.onSurfaceVariant); Bar(s.minutes / most, Modifier.padding(top = 4.dp), moneyColor(3)) }
                Icon(Icons.Pencil, null, Modifier.size(16.dp), tint = c.outline)
            } }
        }
    }
    if (new) SleepSheet(null, m, all.prefs.wake, app, say) { new = false }; edit?.let { s -> SleepSheet(s, m, all.prefs.wake, app, say) { edit = null } }
}

@Composable
private fun SleepSheet(s: Sleep?, m: Moment, wake: Int, app: App, say: Say, close: () -> Unit) = Sheet(close, "sleep_sheet", if (s == null) "نومة فاتت" else "عدّل النومة") {
    val today = Days.of(m.now, 0); var day by rememberSaveable { mutableLongStateOf(s?.let { Days.of(it.stop, 0) } ?: today) }; var from by rememberSaveable { mutableIntStateOf(s?.let { Clock.minuteOfDay(it.start) } ?: Math.floorMod(wake - 480, 1440)) }; var to by rememberSaveable { mutableIntStateOf(s?.let { Clock.minuteOfDay(it.stop) } ?: wake) }; var picking by remember { mutableStateOf(false) }
    val stop = eventMs(day, to); val start = eventMs(if (from < to) day else day - 1, from); val new = Sleep(start, stop); val ahead = stop > m.now
    SettingRow(Icons.CalendarDays, "صحيت يوم", null, dayName(day, today), Modifier.testTag("sleep_day")) { picking = true }
    TimeRow("نمت", null, from, "sleep_from", Icons.Moon) { from = it }; TimeRow("صحيت", null, to, "sleep_to", Icons.Sunrise) { to = it }
    Text(if (ahead) "وقت الصحوة هذا ما جا للحين" else "نمت ${hours(new.minutes)}", Modifier.testTag("sleep_sum"), style = t.titleMedium, color = if (ahead) c.error else c.onSurface)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("sleep_save"), enabled = !ahead && new.minutes >= 1) { app.saveSleep(s, new); close() }
    if (s != null) TextButton({ app.dropSleep(s); close(); say("انحذفت النومة", "تراجع") { app.saveSleep(null, s) } }, Modifier.fillMaxWidth().testTag("sleep_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذفها", style = t.labelLarge, color = c.error) }
    if (picking) DayDialog(day, { picking = false }) { day = it }
}

/** The way from falling asleep, on the right, to waking, on the left, under his moon. */
@Composable
private fun NightArc(last: Sleep?, asleepAt: Long, now: Long, wake: Int) {
    val art = rememberArt(); val shown = if (asleepAt > 0) Sleep(asleepAt, now) else last; val share = if (asleepAt > 0) ((now - asleepAt) / (8 * 3_600_000f)).coerceIn(0f, 1f) else 1f
    val stars = remember { java.util.Random(5).let { q -> List(60) { Triple(q.nextFloat(), q.nextFloat(), q.nextFloat()) }.filter { (x, y, _) -> x !in .2f.. .8f || y < .3f } } }
    Box(Modifier.fillMaxWidth().height(206.dp).background(Brush.verticalGradient(listOf(Color(0xFF0B1631), Color(0xFF27406E))))) {
        Canvas(Modifier.fillMaxSize()) {
            stars.forEach { (x, y, s) -> drawCircle(Color(0xFFF5F2EA).copy(alpha = .25f + .6f * s), (.7f + 1.3f * s).dp.toPx() * .8f, Offset(x * size.width, y * size.height * .8f)) }
            val w = size.width * .74f; val h = size.height * 1.0f; val top = Offset((size.width - w) / 2, size.height * .17f); val line = 9.dp.toPx()
            drawArc(Color(0x33FFFFFF), 180f, 180f, false, top, Size(w, h), style = Stroke(line, cap = StrokeCap.Round))
            if (shown != null) {
                drawArc(Color(0xFFF2C95F), 360f, -180f * share, false, top, Size(w, h), style = Stroke(line, cap = StrokeCap.Round))
                val a = PI * share; val p = Offset(top.x + w / 2 + (w / 2 * cos(a)).toFloat(), top.y + h / 2 - (h / 2 * sin(a)).toFloat())
                art?.moon?.asImageBitmap()?.let { b -> val s = 46.dp.toPx(); val k = s / b.height; drawImage(b, dstOffset = IntOffset((p.x - b.width * k / 2).toInt(), (p.y - s / 2).toInt()), dstSize = IntSize((b.width * k).toInt(), s.toInt())) }
            }
        }
        Column(Modifier.align(Alignment.Center).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val cream = Color(0xFFF7E8CB); Text(if (shown == null) "كيف نومك؟" else hours(shown.minutes.coerceAtLeast(0)), Modifier.testTag("slept_for"), style = t.headlineLarge, color = cream); Text(if (asleepAt > 0) "وأنت نايم" else if (shown == null) "أول نومة تسجلها تطلع هنا" else "آخر نومة، ${Days.date(shown.stop)}", style = t.bodyMedium, color = cream.copy(alpha = .85f))
        }
        if (shown != null) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.SpaceBetween) { Text(Days.clock(Clock.minuteOfDay(shown.start)), style = t.titleSmall, color = Color(0xFFF7E8CB)); Text(if (asleepAt > 0) "الحين" else Days.clock(Clock.minuteOfDay(shown.stop)), style = t.titleSmall, color = Color(0xFFF7E8CB)) }
    }
}
