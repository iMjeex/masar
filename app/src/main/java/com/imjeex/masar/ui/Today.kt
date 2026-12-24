package com.imjeex.masar.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.greeting
import com.imjeex.masar.scene.Light

val faces = listOf(R.drawable.mood_1, R.drawable.mood_2, R.drawable.mood_3, R.drawable.mood_4, R.drawable.mood_5)
val moodNames = listOf("سيئ", "مو زين", "عادي", "زين", "ممتاز")
val stages = listOf(R.drawable.stage_0, R.drawable.stage_1, R.drawable.stage_2, R.drawable.stage_3, R.drawable.stage_4)

/** Everything a screen needs to know about the moment. */
class Moment(val now: Long, val today: Long, val light: Light)

@Composable
fun Today(all: All, m: Moment, app: App, onHabits: () -> Unit, onLearn: () -> Unit, onMe: () -> Unit, onCovered: (Boolean) -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().testTag("today")) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(); val picture = maxWidth * .75f; val head = picture + top + 14.dp
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            // the village stays behind a little as the page goes up, and rests when it is out of sight
            Box(Modifier.fillMaxWidth().height(head).clipToBounds()) {
                VillageScene(m.light, Modifier.fillMaxSize().graphicsLayer { translationY = scroll.value * .4f }.semantics { contentDescription = "قرية جبلية بمدرجات خضراء" })
                val dark = m.light.darkSky
                Box(Modifier.fillMaxWidth().height(top + 112.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(if (dark) listOf(Color(0x99101828), Color(0x66101828), Color.Transparent) else listOf(Color(0x66FFF3DC), Color(0x4DFFF3DC), Color.Transparent))))
                val ink = if (dark) Color(0xFFFFF6E6) else Color(0xFF3B2A1C)
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 6.dp).graphicsLayer { translationY = scroll.value * .2f; alpha = 1 - scroll.value / 500f }) {
                    Text(greeting(Clock.minuteOfDay(m.now), all.prefs.wake) + if (all.prefs.name.isBlank()) "" else " يا ${all.prefs.name}", Modifier.testTag("greeting").semantics { heading() }, style = t.headlineLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Days.date(m.now) + if (Days.of(m.now, 0) == m.today) "" else "، ويومك للحين ${Days.weekday(m.today)}", Modifier.testTag("date"), style = t.titleSmall, color = ink)
                }
            }
            Column(Modifier.offset(y = (-26).dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.background).padding(EDGE), Arrangement.spacedBy(GAP)) {
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
                    Card(Modifier.weight(1f).fillMaxHeight(), onMe, 12) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painterResource(stages[all.stage.ordinal]), null, Modifier.size(44.dp)); Column { Text(all.stage.title, style = t.titleMedium); Text(points(all.points), style = t.bodySmall, color = c.onSurfaceVariant) }
                    } }
                    Card(Modifier.weight(1f).fillMaxHeight(), null, 12) { Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Flame, null, Modifier.size(28.dp), tint = Color(0xFFD9772B)); Column(Modifier.testTag("streak")) { Text(days(all.activeDays), style = t.titleMedium); Text("سلسلتك", style = t.bodySmall, color = c.onSurfaceVariant) }
                    } }
                }
                HabitsCard(all, m, app, onHabits)
                LearnCard(all, m, onLearn)
                MoodCard(all, m, app)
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
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CardTitle("عادات اليوم", Modifier.weight(1f))
        TextButton(onHabits, Modifier.testTag("to_habits")) { Text(if (n == 0) "أضف عادة" else "$done من $n", style = t.titleSmall, color = c.tertiary) }
    }
    if (n == 0) Text("أول عادة تضيفها تطلع هنا، ومع كل إنجاز تزهر مدرجاتك.", Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
        all.habits.chunked(2).forEach { pair -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { pair.forEach { h -> HabitTile(h, all.isDone(h, m.today), Modifier.weight(1f).fillMaxHeight()) { app.toggle(h, m.today) } }; if (pair.size == 1 && n > 1) Spacer(Modifier.weight(1f)) } }
    }
    Spacer(Modifier.height(12.dp))
    val share = if (n == 0) 0f else done / n.toFloat()
    Box {
        Terraces(share, m.light, Modifier.fillMaxWidth().height(118.dp).semantics { contentDescription = "مدرجاتك: ${(share * 100).toInt()} بالمية مزهرة" })
        Text(when { n == 0 -> "مدرجاتي"; share >= 1f -> "مدرجاتك أزهرت كلها"; else -> "مدرجاتي" }, Modifier.padding(12.dp, 8.dp).clip(CircleShape).background(c.surfaceContainer.copy(alpha = .92f)).padding(12.dp, 3.dp).testTag("terraces"), style = t.labelMedium, color = c.onSurface)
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
    val lit = all.candles(m.today); val goal = all.prefs.candleGoal; val week = all.week(m.today).sumOf { it.second }
    Row(verticalAlignment = Alignment.CenterVertically) { CardTitle("جلسات التعلّم", Modifier.weight(1f)); if (all.prefs.run == null) Text(if (lit >= goal) "كملت هدفك" else "$lit من $goal", style = t.titleSmall, color = c.tertiary) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).semantics(true) { contentDescription = "ضوّيت ${candles(lit)} من $goal" }, Arrangement.spacedBy(4.dp)) {
        val shown = maxOf(goal, lit).coerceAtMost(12); val size = if (shown > 8) 34 else 44
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(shown) { Candle(it < lit, Modifier.size(size.dp, (size * 1.36f).dp), it * 2.3f) } }
    }
    val run = all.prefs.run
    Text(when { run?.pausedLeft != null -> "جلسة ${run.field} موقفة"; run != null -> "جلسة ${run.field} شغالة"; week == 0 -> "كل جلسة تخلصها تضوي شمعة"; else -> "تعلمت آخر 7 أيام ${time(week)}" }, style = t.bodyMedium, color = c.onSurfaceVariant)
    MainButton(if (run != null) "ارجع للجلسة" else "ابدأ جلسة", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("learn_go"), Icons.Flame, onClick = onLearn)
}

@Composable
private fun MoodCard(all: All, m: Moment, app: App) = Card(Modifier.fillMaxWidth()) {
    val day = m.today; val mood = all.mood(day); var note by remember(day, mood == null) { mutableStateOf(mood?.note.orEmpty()) }; var typed by remember(day, mood == null) { mutableStateOf(false) }; val feel = LocalHapticFeedback.current
    CardTitle("كيفك فعلاً؟")
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
        faces.forEachIndexed { i, f ->
            val on = mood?.level == i + 1; val s by animateFloatAsState(if (on) 1.12f else if (mood == null) 1f else .86f, spring(.5f, Spring.StiffnessMediumLow), label = "face")
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton) { feel.performHapticFeedback(HapticFeedbackType.Confirm); if (!on) app.moodLevel(day, i + 1) else if (note.isBlank() && mood?.note.isNullOrBlank()) app.clearMood(day) }.padding(vertical = 6.dp).testTag("mood_${i + 1}"), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(f), null, Modifier.size(46.dp).graphicsLayer { scaleX = s; scaleY = s; alpha = if (on || mood == null) 1f else .6f })
                Text(moodNames[i], Modifier.padding(top = 6.dp), style = if (on) t.labelMedium else t.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(mood != null) {
        Column { Spacer(Modifier.height(8.dp)); Field(if (typed) note else mood?.note ?: note, { note = it.take(280); typed = true }, "سطر عن يومك (اختياري)", "mood_note") }
    }
    // the line is kept a moment after the last letter
    LaunchedEffect(day, note) { if (typed && mood != null && note != mood.note) { kotlinx.coroutines.delay(600); app.moodNote(day, note) } }
    val last by rememberUpdatedState(Triple(day, note, mood?.note.takeIf { typed })); DisposableEffect(Unit) { onDispose { last.let { (d, n, kept) -> if (kept != null && n != kept) app.moodNote(d, n) } } }
}
