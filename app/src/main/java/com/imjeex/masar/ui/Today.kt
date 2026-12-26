package com.imjeex.masar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.imjeex.masar.App
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.greeting
import com.imjeex.masar.scene.Light

val faces = listOf(R.drawable.mood_1, R.drawable.mood_2, R.drawable.mood_3, R.drawable.mood_4, R.drawable.mood_5)
val moodNames = listOf("سيئ", "مو زين", "عادي", "زين", "ممتاز")

/** Everything a screen needs to know about the moment. */
class Moment(val now: Long, val today: Long, val light: Light)

/** The cards over the village: from the top of the page they can be drawn further down, [most] pixels, to see it whole. */
private class Curtain(private val most: Float, private val atTop: () -> Boolean, private val quick: Float) : NestedScrollConnection {
    var down by mutableFloatStateOf(0f); private set
    val open by derivedStateOf { down > most / 2 }
    private var settling: Job? = null
    /** One touch, from finger down to finger up, does one thing: known at its first movement. */
    private var began = true; private var wasOpen = false; private var fromTop = false
    private fun touched() { if (!began) return; began = false; settling?.cancel(); wasOpen = down > 0f; fromTop = wasOpen || atTop() }

    suspend fun settle(open: Boolean) = coroutineScope {
        settling?.cancel(); val j = launch { animate(down, if (open) most else 0f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, .5f)) { v, _ -> down = v } }; settling = j; j.join()
    }
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        touched(); if (available.y >= 0 || !wasOpen && down <= 0f) return Offset.Zero
        val used = maxOf(available.y, -down); down += used
        return Offset(0f, if (wasOpen) available.y else used)     // the touch that puts the cards back does not move the page as well
    }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0 || source != NestedScrollSource.UserInput || !fromTop) return Offset.Zero
        val used = minOf(available.y, most - down); down += used; return Offset(0f, used)
    }
    override suspend fun onPreFling(available: Velocity): Velocity {
        val put = wasOpen; began = true; wasOpen = false
        if (down <= 0f) return if (put) available else Velocity.Zero
        if (down < most) settle(if (available.y > quick) true else if (available.y < -quick) false else open)
        return available
    }
}

@Composable
fun Today(all: All, m: Moment, app: App, say: Say, onHabits: () -> Unit, onLearn: () -> Unit, onMe: (String) -> Unit, onMoney: () -> Unit, onBook: (Book?) -> Unit, onCovered: (Boolean) -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().testTag("today")) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(); val picture = maxWidth * .75f; val head = picture + top + 14.dp
        val screen = LocalDensity.current; val most = with(screen) { (maxHeight * .66f - head).coerceIn(110.dp, 200.dp).toPx() }; val curtain = remember(most) { Curtain(most, { scroll.value == 0 }, with(screen) { 300.dp.toPx() }) }; val scope = rememberCoroutineScope()
        BackHandler(curtain.open) { scope.launch { curtain.settle(false) } }
        Column(Modifier.fillMaxSize().nestedScroll(curtain).verticalScroll(scroll)) {
            // the village stays behind a little as the page goes up, and rests when it is out of sight
            Box(Modifier.fillMaxWidth().layout { inner, k -> val h = head.roundToPx() + curtain.down.toInt(); val p = inner.measure(k.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) } }.clipToBounds()) {
                val n = all.habits.size
                VillageScene(m.light, Modifier.fillMaxSize().graphicsLayer { translationY = scroll.value * .4f }.testTag("village").semantics { contentDescription = "قرية جبلية بمدرجات خضراء" }
                    .clickable(null, null, onClickLabel = if (curtain.open) "رجّع البطاقات" else "شف القرية كاملة") { if (!curtain.open) scope.launch { scroll.animateScrollTo(0) }; scope.launch { curtain.settle(!curtain.open) } }, if (n == 0) 0f else all.doneOn(m.today) / n.toFloat()) { curtain.down / most }
                val dark = m.light.darkSky
                // the rain is light where the last lines stand
                if (m.light.rain > 0) Box(Modifier.fillMaxWidth().height(top + 200.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to (if (dark) Color(0x66101828) else Color(0x80FFF3DC)), .5f to (if (dark) Color(0x40101828) else Color(0x59FFF3DC)), 1f to Color.Transparent)))
                else Box(Modifier.fillMaxWidth().height(top + 134.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(if (dark) listOf(Color(0x99101828), Color(0x66101828), Color.Transparent) else listOf(Color(0x66FFF3DC), Color(0x4DFFF3DC), Color.Transparent))))
                val ink = if (dark) Color(0xFFFFF6E6) else Color(0xFF3B2A1C)
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 6.dp).graphicsLayer { translationY = scroll.value * .2f; alpha = 1 - scroll.value / 500f }) {
                    Text(greeting(Clock.minuteOfDay(m.now), all.prefs.wake) + if (all.prefs.name.isBlank()) "" else " يا ${all.prefs.name}", Modifier.testTag("greeting").semantics { heading() }, style = t.headlineLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Days.date(m.now) + " (${Days.monthNumber(Days.of(m.now, 0))})" + if (Days.of(m.now, 0) == m.today) "" else "، ويومك للحين ${Days.weekday(m.today)}", Modifier.testTag("date"), style = t.titleSmall, color = ink)
                    remember(m.now / 60_000) { runCatching { Days.hijri(Days.of(m.now, 0)) }.getOrNull() }?.let { Text(it, Modifier.testTag("hijri"), style = t.titleSmall, color = ink) }
                    viewLine(all.prefs.scene, m.light.rain > 0)?.let { Text(it, Modifier.testTag("view_line"), style = t.titleSmall, color = ink) }
                }
            }
            val handle = c.outline.copy(alpha = .6f)
            Column(Modifier.offset(y = (-26).dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.background).drawBehind { val w = 36.dp.toPx(); val h = 4.dp.toPx(); drawRoundRect(handle, Offset((size.width - w) / 2, 6.dp.toPx()), Size(w, h), CornerRadius(h / 2)) }.padding(EDGE), Arrangement.spacedBy(GAP)) {
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
                    Card(Modifier.weight(1f).fillMaxHeight().testTag("today_tree"), { onMe("tree") }, 12) { Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val g = all.grove; val conf = androidx.compose.ui.platform.LocalConfiguration.current; val side = if (conf.screenWidthDp / conf.fontScale < 345) 34.dp else 48.dp     // a narrow phone or large letters: the picture gives way to the words
                        Image(rememberSmall(trees[g.shape], side), null, Modifier.size(side)); Column { Text("شجرتك", style = t.titleMedium); Text(treeSays(g), style = t.bodySmall, color = c.onSurfaceVariant) }
                    } }
                    Card(Modifier.weight(1f).fillMaxHeight().testTag("active_days"), { onMe("diary") }, 12) { Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Flame, null, Modifier.size(28.dp), tint = Color(0xFFD9772B)); Column(Modifier.testTag("streak")) { Text("أيام إنجازك: ${all.activeDays}", style = t.titleMedium); Text("سجل كل يوم", style = t.bodySmall, color = c.onSurfaceVariant) }
                    } }
                }
                // for a week after a month is over, until he has looked at it
                val before = remember(m.today) { LocalDate.ofEpochDay(monthOf(m.today)).minusMonths(1).toEpochDay() }; val sum = remember(all, m.today) { if (all.prefs.summary >= before || m.today - monthOf(m.today) >= 7) null else report(all, before, m.today) }; var look by remember { mutableStateOf<Report?>(null) }
                if (sum != null) Card(Modifier.fillMaxWidth().testTag("month_ready"), { look = sum; app.write { prefs { it.copy(summary = sum.month) } } }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.ChartColumn, null, Modifier.size(28.dp), tint = c.tertiary); Column(Modifier.weight(1f)) { Text("ملخص ${Days.month(sum.month)} جاهز", style = t.titleMedium); Text("مزاجك ونومك، وشي واحد تجربه الشهر هذا", style = t.bodySmall, color = c.onSurfaceVariant) }; Icon(Icons.ChevronLeft, null, Modifier.size(18.dp), tint = c.outline)
                } }
                look?.let { MonthSheet(it, all, true) { look = null } }
                HabitsCard(all, m, app, onHabits)
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { SafeTile(all, m, Modifier.weight(1f).fillMaxHeight(), onMoney); BookTile(all, Modifier.weight(1f).fillMaxHeight(), onBook) }
                SayingCard(m.today)
                FocusCard(all, m, app)
                EventsCard(all, m, app, say) { onMe("week") }
                LearnCard(all, m, onLearn)
                MoodCard(all, m, app) { onMe("diary") }
            }
        }
        // letters of the phone's own bar stay readable once the page is under them
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { (picture - 12.dp).toPx() }; val bar by remember(edge) { derivedStateOf { scroll.value >= edge } }
        LaunchedEffect(bar) { onCovered(bar) }
        if (bar) Box(Modifier.fillMaxWidth().height(top).background(c.background))
    }
}

@Composable
private fun HabitsCard(all: All, m: Moment, app: App, onHabits: () -> Unit) = Card(Modifier.fillMaxWidth(), pad = 0) {
    val n = all.habits.size; val done = all.doneOn(m.today)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CardTitle("عادات اليوم", Modifier.weight(1f))
        TextButton(onHabits, Modifier.testTag("to_habits")) { Text(if (n == 0) "أضف عادة" else "$done من $n", style = t.titleSmall, color = c.tertiary) }
    }
    if (n == 0) Text("أول عادة تضيفها تطلع هنا، ومع كل إنجاز تزهر مدرجات قريتك.", Modifier.padding(horizontal = 16.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
        all.habits.chunked(2).forEach { pair -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { pair.forEach { h -> HabitTile(h, all.isDone(h, m.today), Modifier.weight(1f).fillMaxHeight()) { app.toggle(h, m.today) } }; if (pair.size == 1 && n > 1) Spacer(Modifier.weight(1f)) } }
    }
    Spacer(Modifier.height(16.dp))
}

/** A saying for the day. The two halves of a verse stand as they are written: one from the right, one from the left. */
@Composable
private fun SayingCard(day: Long) {
    val ctx = LocalContext.current; val s = remember(day) { Sayings.of(ctx, day) }; val style = t.headlineSmall.copy(lineHeight = 34.sp, fontWeight = FontWeight.Medium, lineBreak = LineBreak.Heading)     // lines of like length, no word left alone
    Card(Modifier.fillMaxWidth().testTag("saying").semantics(mergeDescendants = true) {}) {
        if (s.halves.size == 1) Text(s.halves[0], Modifier.fillMaxWidth(), style = style, textAlign = TextAlign.Center)
        else { Text(s.halves[0], Modifier.fillMaxWidth(), style = style); Text(s.halves[1], Modifier.fillMaxWidth(), style = style, textAlign = TextAlign.End) }
        Text("${s.by}، ${s.book}", Modifier.fillMaxWidth().padding(top = 8.dp), style = t.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HabitTile(h: Habit, done: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val feel = LocalHapticFeedback.current; val bg by animateColorAsState(if (done) c.tertiaryContainer else c.surfaceContainerHigh, tween(300), label = "tile")
    Row(modifier.heightIn(min = 56.dp).clip(MaterialTheme.shapes.medium).background(bg).toggleable(done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); onToggle() }.padding(10.dp, 8.dp).testTag("habit_${h.id}"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(habitIcon(h.icon), null, Modifier.size(20.dp), tint = if (done) c.onTertiaryContainer else c.onSurfaceVariant)
        Text(h.name, Modifier.weight(1f), style = t.titleSmall, color = if (done) c.onTertiaryContainer else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Tick(done)
    }
}

@Composable
fun Tick(on: Boolean, size: Int = 26) {
    val s by animateFloatAsState(if (on) 1f else 0f, spring(.5f, Spring.StiffnessMediumLow), label = "tick")
    Box(Modifier.size(size.dp).clip(CircleShape).background(c.outline).padding(1.6.dp).clip(CircleShape).background(c.surfaceContainer), Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(c.tertiary), Alignment.Center) { Icon(Icons.Check, null, Modifier.size((size * .62f).dp), tint = c.onTertiary) }
    }
}

@Composable
private fun LearnCard(all: All, m: Moment, onLearn: () -> Unit) = Card(Modifier.fillMaxWidth().testTag("learn_card"), onLearn) {
    val l = all.learning; val times = all.times(m.today); val lit = l.count { it.name in times }; val week = all.week(m.today).sumOf { it.second }
    Row(verticalAlignment = Alignment.CenterVertically) { CardTitle("تعلّمك اليوم", Modifier.weight(1f)); if (l.isNotEmpty()) Text(if (lit == l.size) "خلصته كله" else "$lit من ${l.size}", Modifier.testTag("learn_count"), style = t.titleSmall, color = c.tertiary) }
    if (l.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp).semantics(true) { contentDescription = "خلصت $lit من ${l.size}: " + l.filter { it.name in times }.joinToString("، ") { it.name } }, Arrangement.spacedBy(10.dp), Arrangement.spacedBy(6.dp)) {
        l.forEach { x -> val done = x.name in times; Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) { Candle(done, Modifier.size(56.dp, 52.dp).absoluteOffset(x = 2.5.dp), (x.id % 7) * 1.3f); Text(x.name, Modifier.padding(top = 2.dp), style = t.labelSmall, color = if (done) c.tertiary else c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    }
    val run = all.prefs.run
    Text(when { run?.pausedLeft != null -> "جلسة ${run.field} موقفة"; run != null -> "جلسة ${run.field} شغالة"; l.isEmpty() -> "أضف كورس أو مجال، وكل جلسة تخلصها تضوي شمعته"; week == 0 -> "كل جلسة تخلصها تضوي شمعتها"; else -> "تعلمت آخر 7 أيام ${time(week)}" }, style = t.bodyMedium, color = c.onSurfaceVariant)
    MainButton(if (run != null) "ارجع للجلسة" else "افتح التعلّم", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("learn_go"), Icons.Flame, onClick = onLearn)
}

/** What he may spend until the salary, as the money part counts it. */
@Composable
private fun SafeTile(all: All, m: Moment, modifier: Modifier, onMoney: () -> Unit) = Card(modifier.testTag("today_safe"), onMoney, 14) {
    val b = all.money; val mo = b.month; Text("آمن للصرف", style = t.titleSmall, color = c.onSurfaceVariant)
    if (mo == null || mo.salary == 0L) Text(if (all.prefs.salary > 0) "سجّل نزول الراتب، ويطلع لك هنا المتبقي للصرف." else "أضف راتبك، ويطلع لك هنا المتبقي للصرف.", Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant)
    else {
        val left = b.daysLeft(mo, m.today); val free = b.free(mo)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Text(secret(free.coerceAtLeast(0)), Modifier.testTag("today_free"), style = t.headlineSmall, color = c.onSurface, maxLines = 1); Text("ريال", Modifier.padding(bottom = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant) }
        Text(if (free < 0) "التزاماتك وصرفك أكثر من دخلك" else if (Days.of(m.now, 0) >= mo.nextPay) "وصل موعد راتبك" else "باقي ${days(left)} على الراتب", style = t.bodySmall, color = if (free < 0) c.error else c.onSurfaceVariant)
    }
}

/** The book he is in the middle of. */
@Composable
private fun BookTile(all: All, modifier: Modifier, onBook: (Book?) -> Unit) {
    val b = all.life.books.filter { it.state == Book.READING }.maxByOrNull { it.lastOpenedAt }
    Card(modifier.testTag("today_book"), { onBook(b) }, 14) {
        Text("كتابي الحالي", style = t.titleSmall, color = c.onSurfaceVariant)
        if (b == null) Text("افتح كتاب من مكتبتك، ويطلع لك هنا وين وصلت.", Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant)
        else { Text(b.title, Modifier.padding(vertical = 4.dp), style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Spacer(Modifier.weight(1f)); Bar(b.share); Text(if (b.pages > 0) "صفحة ${b.page} من ${b.pages}" else percent(b.percent), Modifier.padding(top = 4.dp), style = t.bodySmall, color = c.onSurfaceVariant) }
    }
}

@Composable
private fun MoodCard(all: All, m: Moment, app: App, onDiary: () -> Unit) = Card(Modifier.fillMaxWidth()) {
    val day = m.today; val mood = all.mood(day); val feel = LocalHapticFeedback.current
    CardHead("مزاجك الحين", "يومياتك", "to_diary", onDiary)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
        faces.forEachIndexed { i, f ->
            val on = mood?.level == i + 1; val s by animateFloatAsState(if (on) 1.12f else if (mood == null) 1f else .86f, spring(.5f, Spring.StiffnessMediumLow), label = "face")
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton) { feel.performHapticFeedback(HapticFeedbackType.Confirm); if (!on) app.moodLevel(day, i + 1) else if (mood.note.isBlank()) app.clearMood(day) }.padding(vertical = 6.dp).testTag("mood_${i + 1}"), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(f), null, Modifier.size(46.dp).graphicsLayer { scaleX = s; scaleY = s; alpha = if (on || mood == null) 1f else .6f })
                Text(moodNames[i], Modifier.padding(top = 6.dp), style = if (on) t.labelMedium else t.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    if (mood != null) KeptLine(true, "انحفظ مزاجك: ${moodNames[mood.level - 1]}", "mood_kept")
    Spacer(Modifier.height(16.dp)); Blessings(rememberWritten(all, day, app))
}
