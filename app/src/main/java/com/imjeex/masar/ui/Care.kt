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
fun CarePage(back: () -> Unit) = Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("care"), Arrangement.spacedBy(GAP)) {
    PageTitle("التنفس", null, back); Breath()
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
            Text(if (!going) (if (ended) "أحسنت" else "خذ نفس") else air.word, Modifier.testTag("breath"), style = if (going) t.titleLarge else t.headlineMedium, color = ink)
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
            Text("مدة الشهيق والزفير", Modifier.fillMaxWidth().padding(bottom = 6.dp), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center); choice(listOf(2 to "ثانيتين", 3 to "3 ثواني"), pace, "pace_") { pace = it }
            Text("عدد الجولات", Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), style = t.titleSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center); choice(listOf(1 to "جولة", 2 to "جولتين", 3 to "3 جولات"), rounds, "round_") { rounds = it }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHigh).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp).testTag("breath_warn"), Arrangement.spacedBy(8.dp)) {
                Text("قبل ما تبدأ", style = t.titleMedium, color = c.onSurface)
                RULES.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.padding(top = 9.dp).size(5.dp).clip(CircleShape).background(c.tertiary)); Text(it, Modifier.weight(1f), style = t.bodyMedium, color = c.onSurface) } }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.small).toggleable(agreed, role = Role.Checkbox) { agreed = it }.testTag("breath_agree"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(agreed); Text("قريت شروط التمرين وموافق عليها", Modifier.weight(1f), style = t.titleSmall, color = c.onSurface) }
            }
        }
        MainButton("ابدأ", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("breath_go"), Icons.Play, enabled = !hof || agreed) { ended = false; going = true; agreed = false }
    }
}
