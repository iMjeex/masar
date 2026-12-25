package com.imjeex.masar.ui

import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.alpha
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
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val BREATH_IN = 4
const val BREATH_OUT = 6

@Composable
fun CarePage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) {
    val scroll = rememberScrollState(); val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("care"), Arrangement.spacedBy(GAP)) {
        PageTitle("النوم والتنفس", null, back); SleepCards(all, m, app, say) { scope.launch { scroll.animateScrollTo(scroll.maxValue) } }; Breath()
    }
}

/** What to do with the air, and how full the circle is after it. */
private enum class Air(val word: String, val full: Float) { IN("شهيق", 1f), OUT("زفير", 0f), EMPTY("احبس", 0f), DEEP("شهيق", 1f), HELD("احبس", 1f), LET("زفير", 0f) }
private const val DEEP_BREATHS = 30
private const val HOLD_FULL = 15
/** What the makers of the exercise themselves warn of: wimhofmethod.com/safety-warnings. */
private val RULES = listOf("سوّه وأنت جالس أو منسدح في مكان آمن.", "لا تسويه أبداً في مسبح أو بحر أو بانيو، ولا قبل السباحة أو الغوص.", "ولا وأنت تسوق.", "ممكن يسبب دوخة أو إغماء. إذا دخت وقّف وتنفّس عادي.", "ما يناسب الحامل ولا اللي عنده صرع.", "إذا عندك مشكلة في القلب أو أي حالة صحية، اسأل دكتورك أول.")

/** A circle to breathe with, and in it the seconds that are left: four in and six out, or as Wim Hof does it, thirty deep breaths, a hold without air for as long as is easy, and one of fifteen seconds with it. */
@Composable
private fun Breath() = Card(Modifier.fillMaxWidth()) {
    var hof by rememberSaveable { mutableStateOf(false) }; var minutes by rememberSaveable { mutableIntStateOf(1) }; var pace by rememberSaveable { mutableIntStateOf(2) }; var rounds by rememberSaveable { mutableIntStateOf(3) }
    var going by remember { mutableStateOf(false) }; var ended by remember { mutableStateOf(false) }; var air by remember { mutableStateOf(Air.IN) }; var left by remember { mutableIntStateOf(0) }; var spent by remember { mutableIntStateOf(0) }; var breath by remember { mutableIntStateOf(1) }; var round by remember { mutableIntStateOf(1) }; var need by remember { mutableStateOf(false) }
    var agreed by remember { mutableStateOf(false) }     // asked for every time
    val size = remember { Animatable(0f) }; val ring = remember { Animatable(0f) }; val feel = LocalHapticFeedback.current; val view = LocalView.current
    suspend fun take(a: Air, seconds: Int) = coroutineScope {
        air = a; left = seconds; feel.performHapticFeedback(HapticFeedbackType.SegmentTick)
        launch { size.animateTo(a.full, tween(seconds * 1000, easing = EaseInOutSine)) }; launch { ring.snapTo(1f); ring.animateTo(0f, tween(seconds * 1000, easing = LinearEasing)) }
        repeat(seconds) { left = seconds - it; delay(1000); spent++ }
        coroutineContext.cancelChildren()     // the seconds rule, also where the phone slows its animations down
    }
    DisposableEffect(going) { view.keepScreenOn = going; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(going) {
        if (!going) { launch { ring.snapTo(0f) }; size.animateTo(0f, tween(700)); return@LaunchedEffect }
        spent = 0
        if (!hof) repeat(minutes * 60 / (BREATH_IN + BREATH_OUT)) { take(Air.IN, BREATH_IN); take(Air.OUT, BREATH_OUT) }
        else repeat(rounds) { r ->
            round = r + 1; repeat(DEEP_BREATHS) { breath = it + 1; take(Air.IN, pace); take(Air.OUT, pace) }
            // how long is his to say: the seconds go up, and nothing hurries him
            air = Air.EMPTY; left = 0; need = false; feel.performHapticFeedback(HapticFeedbackType.LongPress); while (withTimeoutOrNull(1000) { snapshotFlow { need }.first { it } } == null) left++
            take(Air.DEEP, 3); take(Air.HELD, HOLD_FULL); take(Air.LET, pace)
        }
        feel.performHapticFeedback(HapticFeedbackType.Confirm); going = false; ended = true
    }
    CardTitle("تنفّس معي")
    // they keep their place while he breathes, so the circle keeps its own
    FlowRow(Modifier.padding(top = 8.dp, bottom = 4.dp).alpha(if (going) .4f else 1f), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Chip("هادي", !hof, Modifier.testTag("breath_calm")) { if (!going) { hof = false; ended = false } }; Chip("ويم هوف", hof, Modifier.testTag("breath_hof")) { if (!going) { hof = true; ended = false } } }
    Text(if (!hof) "شهيق $BREATH_IN ثواني، وزفير $BREATH_OUT" else if (!going) "$DEEP_BREATHS نفس عميق، ثم تحبس بعد الزفير لين تحتاج هوا، ثم شهيق تحبسه $HOLD_FULL ثانية." else "الجولة $round من $rounds", style = t.bodyMedium, color = c.onSurfaceVariant)
    Box(Modifier.fillMaxWidth().height(232.dp), Alignment.Center) {
        val a = c.tertiary; val b = c.primary; val track = c.secondary
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "دائرة التنفس" }) {
            val r = 56.dp.toPx() + 22.dp.toPx() * size.value
            for (i in 3 downTo 1) drawCircle(a.copy(alpha = .10f), r * (1 + .16f * i * (.4f + .6f * size.value)))
            drawCircle(Brush.radialGradient(listOf(b.copy(alpha = .85f), a.copy(alpha = .75f)), center, r), r)
            // what is left of this breath runs out around it
            if (ring.value > 0f) drawArc(track, -90f, 360f * ring.value, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        }
        val ink = if (dark) Color(0xFF16210F) else Color(0xFF2C1F12)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (!going) (if (ended) "أحسنت" else "جاهز؟") else air.word, Modifier.testTag("breath"), style = if (going) t.titleLarge else t.headlineMedium, color = ink)
            if (going) Text("$left", Modifier.testTag("breath_left"), style = t.headlineLarge, color = ink)
        }
    }
    if (going) {
        Text(if (!hof) "باقي ${Days.span(minutes * 60 - spent)}" else when (air) { Air.IN, Air.OUT -> "النفس $breath من $DEEP_BREATHS"; Air.EMPTY -> "أول ما تحتاج هوا اضغط الزر، ولا تجبر نفسك"; Air.DEEP -> "عبّ صدرك هوا"; Air.HELD -> "احبسه لين يخلص العداد"; Air.LET -> "طلّعه بهدوء" }, Modifier.fillMaxWidth().testTag("breath_says"), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { if (air == Air.EMPTY) MainButton("باخذ نفس", Modifier.weight(1f).testTag("breath_need")) { need = true }; QuietButton("وقّف", Modifier.weight(1f).testTag("breath_stop")) { going = false } }
    } else {
        @Composable fun choice(all: List<Pair<Int, String>>, now: Int, tag: String, pick: (Int) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) { all.forEach { (n, s) -> Chip(s, now == n, Modifier.testTag("$tag$n")) { pick(n) } } }
        if (!hof) choice(listOf(1, 3, 5).map { it to minutes(it) }, minutes, "breath_") { minutes = it }
        else {
            Text("كم ثانية كل شهيق وكل زفير؟", Modifier.fillMaxWidth().padding(bottom = 6.dp), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center); choice(listOf(2 to "ثانيتين", 3 to "3 ثواني"), pace, "pace_") { pace = it }
            Text("كم جولة؟", Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center); choice(listOf(1 to "جولة", 2 to "جولتين", 3 to "3 جولات"), rounds, "round_") { rounds = it }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHigh).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp).testTag("breath_warn"), Arrangement.spacedBy(8.dp)) {
                Text("قبل ما تبدأ", style = t.titleMedium, color = c.onSurface)
                RULES.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.padding(top = 9.dp).size(5.dp).clip(CircleShape).background(c.tertiary)); Text(it, Modifier.weight(1f), style = t.bodyMedium, color = c.onSurface) } }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.small).toggleable(agreed, role = Role.Checkbox) { agreed = it }.testTag("breath_agree"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(agreed); Text("قريت شروط التمرين وموافق عليها", Modifier.weight(1f), style = t.titleSmall, color = c.onSurface) }
            }
        }
        MainButton("ابدأ", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("breath_go"), Icons.Play, enabled = !hof || agreed) { ended = false; going = true; agreed = false }
    }
}

@Composable
private fun SleepCards(all: All, m: Moment, app: App, say: Say, onBreath: () -> Unit) {
    val l = all.life.sleeps.sortedBy { it.start }; val last = l.lastOrNull(); val at = all.prefs.asleepAt; var edit by remember { mutableStateOf<Sleep?>(null) }; var new by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), pad = 0) {
        NightArc(last, at, m.now, all.prefs.wake)
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            if (at > 0) {
                Text("نمت الساعة ${Days.clock(Clock.minuteOfDay(at))}. نوم العافية.", style = t.bodyLarge); MainButton("صحيت", Modifier.fillMaxWidth().testTag("woke"), Icons.Sunrise) { val from = at; app.wakeUp(); if (m.now - from > 16 * 3_600_000L) say("طوّلت؟ عدّل الوقت من آخر نومة", null) {} }
                TextButton({ app.wakeUp(false) }, Modifier.fillMaxWidth().testTag("not_asleep")) { Text("ما نمت، ألغها", style = t.titleSmall, color = c.onSurfaceVariant) }
            } else {
                MainButton("بنام الحين", Modifier.fillMaxWidth().testTag("sleep_now"), Icons.Moon) { app.goToSleep() }
                QuietButton("سجّل نومة فاتت", Modifier.fillMaxWidth().testTag("sleep_add"), Icons.Plus) { new = true }
                TextButton(onBreath, Modifier.align(Alignment.CenterHorizontally).lowFoot().testTag("to_breath")) { Text("تنفّس معي", style = t.titleSmall, color = c.tertiary) }
            }
        }
    }
    Card(Modifier.fillMaxWidth().testTag("sleep_week")) {
        CardTitle("نومك"); val week = l.takeLast(7); val n = nights(l)
        if (week.isEmpty()) Text("سجّل نومك كم يوم، ويطلع لك نمطك هنا.", style = t.bodyMedium, color = c.onSurfaceVariant)
        else {
            Text(n?.let { "غالباً تنام ${Days.clock(it.from)} وتصحى ${Days.clock(it.to)}، حوالي ${hours(it.minutes)}" } ?: "بعد ${days((5 - mainNights(l).size).coerceAtLeast(1))} يطلع لك نمط نومك", Modifier.testTag("sleep_says"), style = t.bodyMedium, color = c.onSurfaceVariant)
            Steady(all)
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
    val draft = LocalDraft.current; if (picking) DayDialog(day, { picking = false }) { draft?.touched = true; day = it }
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
