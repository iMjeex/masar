package com.imjeex.masar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.imjeex.masar.App
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import com.imjeex.masar.seenMedal
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

fun badgeIcon(k: String) = when (k) { "candle" -> Icons.Flame; "course" -> Icons.GraduationCap; "hours" -> Icons.Clock; "days" -> Icons.CalendarDays; "book" -> Icons.BookOpen; "good" -> Icons.Sparkles; "week" -> Icons.CircleCheck; "goal" -> Icons.Target; else -> Icons.Coins }

/** Turns the colours of the ribbon around the wheel, and leaves how light they are. */
private fun turned(degrees: Float): ColorFilter {
    val a = degrees / 180f * PI.toFloat(); val k = cos(a); val s = sin(a)
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .213f + k * .787f - s * .213f, .715f - k * .715f - s * .715f, .072f - k * .072f + s * .928f, 0f, 0f,
        .213f - k * .213f + s * .143f, .715f + k * .285f + s * .140f, .072f - k * .072f - s * .283f, 0f, 0f,
        .213f - k * .213f - s * .787f, .715f - k * .715f + s * .715f, .072f + k * .928f + s * .072f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f)))
}
private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
private const val WIDE = 498f / 856f     // of the picture
private const val MIDDLE = .4992f        // where the middle of its disc lies, from the left
private const val HEART = .7090f         // and from the top
private const val DISC = .426f           // where its disc begins, from the top
private const val RIBBON = .338f          // where its ribbon goes into the ring, whose arms stand at either side of its end

/** The painted medal, whatever its size: the picture's own shape rules, so the sign always lies in the middle of the disc. [share]: how much of its disc is gold, from below; the ribbon has its colour only with the whole of it. [kind]: which colour that is; 0 is the painted one. */
@Composable
fun Medal(icon: ImageVector, share: Float, kind: Long, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.aspectRatio(WIDE, matchHeightConstraintsFirst = true).testTag("medal")) {
    val w = maxWidth; val h = maxHeight; val art = if (h > 130.dp) painterResource(R.drawable.medal_big) else rememberSmall(R.drawable.medal, h); val ribbon = remember(kind) { if (kind == 0L) null else turned(listOf(0f, 95f, 165f, 215f, 265f, 320f)[Math.floorMod(kind, 6L).toInt()]) }; val whole = share >= 1f; val edge = if (whole) 0f else 1 - share * (1 - DISC)
    if (!whole) Image(art, null, Modifier.fillMaxSize().alpha(.42f), contentScale = ContentScale.FillBounds, colorFilter = grey)
    if (share > 0f) Image(art, null, Modifier.fillMaxSize().drawWithContent { clipRect(top = size.height * edge) { this@drawWithContent.drawContent() } }, contentScale = ContentScale.FillBounds)
    if (whole && ribbon != null) Image(art, null, Modifier.fillMaxSize().drawWithContent {
        clipRect(bottom = size.height * RIBBON) { this@drawWithContent.drawContent() }; clipRect(size.width * .349f, size.height * RIBBON, size.width * .653f, size.height * .371f) { this@drawWithContent.drawContent() }
    }, contentScale = ContentScale.FillBounds, colorFilter = ribbon)
    // the part of the sign that lies on gold is dark, the part on grey is grey
    val s = w * .40f; val top = h * HEART - s / 2; val place = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(w * MIDDLE - s / 2, top).size(s); val line = ((h * edge - top) / s).coerceIn(0f, 1f)
    if (line > 0f) Icon(icon, null, place.drawWithContent { clipRect(bottom = size.height * line) { this@drawWithContent.drawContent() } }, tint = if (dark) Color(0xFFB9C1CE) else Color(0xFF6E665C))
    if (line < 1f) Icon(icon, null, place.drawWithContent { clipRect(top = size.height * line) { this@drawWithContent.drawContent() } }, tint = Color(0xFF4E340D))
}

fun medalsCount(n: Int) = if (n == 1) "ميدالية وحدة" else if (n == 2) "ميداليتين" else if (n % 100 in 3..10) "$n ميداليات" else "$n ميدالية"
/** Every station has a ribbon of its own colour. */
private fun stationColor(at: Int): Long = when (at) { 7 -> 1; 30 -> 4; else -> 0 }
/** Why this one has come to him. */
private fun won(b: Badge): String = when (b.pic) {
    "candle" -> if (b.need == 1) "كملت جلسة تعلّم لآخرها، وضوّيت شمعتها." else "كملت ${b.need} جلسة تعلّم لآخرها."
    "course" -> if (b.need == 1) "خلصت أول كورس لك. اللي بعده أسهل." else "خلصت ${b.title} كاملة."
    "hours" -> "قضيت ${b.title.removeSuffix(" تعلّم")} تتعلم. هذا وقت لك أنت."
    "days" -> "${days(b.need)}، وفي كل يوم منها أنجزت شي."
    "book" -> if (b.need == 1) "خلصت أول كتاب، وصار على رفّك." else "خلصت ${b.title}، وكلها على رفّك."
    "good" -> "كتبت 30 نعمة من نِعَم أيامك."
    "week" -> "راجعت 4 أسابيع من حياتك."
    "goal" -> "حققت هدف من لوحة أهدافك."
    else -> "سددت دين كامل، وارتحت منه."
}

/** What a medal tells when it is touched. */
private class Told(val icon: ImageVector, val share: Float, val kind: Long, val title: String, val how: String, val state: String)

/** Courses first, each with a medal made for it; then the medals everyone can count to. */
@Composable
fun MedalsPage(all: All, back: () -> Unit) {
    val l = badges(all); val courses = all.courses.filter { it.open || it.finished && all.prefs.base["of:${it.id}"] == null }.sortedWith(compareBy<Course> { it.doneDay == 0L }.thenByDescending { it.doneDay }); var open by remember { mutableStateOf<Told?>(null) }
    @Composable fun Row3(items: List<Triple<Told, String, String>>) = items.chunked(3).forEach { row -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { row.forEach { (x, small, tag) ->
        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = "كبّرها") { open = x }.padding(vertical = 6.dp).testTag(tag), horizontalAlignment = Alignment.CenterHorizontally) {
            Medal(x.icon, x.share, x.kind, Modifier.height(96.dp))
            Text(x.title, Modifier.padding(top = 6.dp), style = t.titleSmall, color = if (x.share >= 1f) c.onSurface else c.onSurfaceVariant, textAlign = TextAlign.Center); Text(small, style = t.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }; repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } } }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("medals"), Arrangement.spacedBy(GAP)) {
        PageTitle("الميداليات", "اضغط أي ميدالية وتعرف قصتها", back)
        Card(Modifier.fillMaxWidth().testTag("course_medals")) {
            CardTitle("كورساتي"); if (courses.isEmpty()) Text("كل كورس تضيفه في التعلّم تنصنع له ميدالية باسمه هنا.", style = t.bodyMedium, color = c.onSurfaceVariant)
            Row3(courses.map { x -> val been = learnedDays(x, all.sessions); val spent = all.sessions.filter { x.has(it) }.sumOf { it.seconds }; val small = if (x.finished) "أخذتها" else if (x.length > 0) "$been من\u00A0${days(x.length)}" else if (been > 0) days(been) else if (spent >= 60) time(spent) else "ما بديته"
                Triple(Told(habitIcon(x.icon), courseShare(x, all), ribbon(x, all), x.name, if (x.finished) record(x, all) else if (x.length > 0) "ميدالية كورسك. تتلوّن مع كل يوم تتعلمه، وتصير ذهبية كاملة لما تقول إنك خلصته." else "ميدالية مجالك. ما حددت له مدة، فتبقى رمادية لين تضغط «خلصت الكورس» في التعلّم.",
                    if (x.finished) "أخذتها" else if (x.length > 0 && been == 0) "ما بديته للحين، ومدته ${days(x.length)}" else if (x.length > been) "باقي لك ${days(x.length - been)}، وتعلمت $been من ${x.length}" else if (x.length > 0) "كملت مدته، وباقي تقول إنك خلصته" else if (been > 0) "تعلمته ${days(been)}" else if (spent >= 60) "تعلمت فيه ${time(spent)}" else "ما بديته للحين"), small, "medal_${x.name}") })
        }
        if (all.habits.isNotEmpty()) Card(Modifier.fillMaxWidth().testTag("habit_medals")) {
            CardTitle("ميداليات عاداتك"); Text("لكل عادة 3 ميداليات: 7 أيام، ثم 30، ثم 66", style = t.bodyMedium, color = c.onSurfaceVariant)
            Row3(all.habits.map { h -> val n = all.medalDays(h); val at = stationAt(n); val next = stationNext(n)
                Triple(Told(habitIcon(h.icon), if (at > 0) 1f else n / stations[0].toFloat(), stationColor(at), h.name, "العادة ما تثبت في أسبوع. في الدراسات، نص الناس تقريباً ثبتت عندهم في 59 إلى 66 يوم والباقي احتاجوا أكثر، عشان كذا آخر ميدالية 66. واليوم اللي يفوتك ما ينقص منها شي.",
                    if (next == null) "أنجزتها ${days(n)}، ووصلت آخر ميدالية" else (if (at > 0) "وصلت ميدالية ${days(at)}. " else "") + "باقي ${days(next - n)} على ميدالية $next"), if (next == null) days(n) else "$n من $next", "medal_habit_${h.name}") })
        }
        Card(Modifier.fillMaxWidth().testTag("badges")) {
            CardTitle("ميداليات إنجازك"); Text("${l.count { it.got }} من ${l.size}، محسوبة من أول ما بديت", style = t.bodyMedium, color = c.onSurfaceVariant)
            Row3(l.sortedBy { !it.got }.map { b -> Triple(Told(badgeIcon(b.pic), if (b.got) 1f else 0f, 0, b.title, b.how, if (b.got) "أخذتها" else if (b.need == 1) "ما أخذتها للحين" else "وصلت ${b.now} من ${b.need}، وباقي ${b.need - b.now}"), if (b.got) "أخذتها" else "${b.now} من ${b.need}", "medal_${b.key}") })
        }
    }
    open?.let { x -> Dialog({ open = null }) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val s = remember { Animatable(if (Live.moving) .5f else 1f) }; val live = LocalLive.current; LaunchedEffect(Unit) { s.animateTo(1f, spring(.55f, Spring.StiffnessMediumLow)) }; DisposableEffect(Unit) { live.watchers++; onDispose { live.watchers-- } }
        Surface(Modifier.fillMaxWidth().testTag("medal_open"), MaterialTheme.shapes.extraLarge, c.surfaceContainer) { Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Medal(x.icon, x.share, x.kind, Modifier.height(240.dp).graphicsLayer { scaleX = s.value; scaleY = s.value; transformOrigin = TransformOrigin(.5f, 0f); rotationZ = 2.2f * sin((live.seconds.floatValue - Live.at) * 1.5f) })
            Text(x.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = t.headlineSmall, color = c.secondary, textAlign = TextAlign.Center); Text(x.how, Modifier.testTag("medal_how"), style = t.bodyLarge, textAlign = TextAlign.Center)
            Text(x.state, Modifier.testTag("medal_state"), style = t.titleMedium, color = c.tertiary)
            QuietButton("تمام", Modifier.fillMaxWidth().padding(top = 8.dp).testTag("medal_close")) { open = null }
        } }
    } } }
}

/** Something just earned, brought before him. */
private class Prize(val key: String, val title: String, val text: String, val icon: ImageVector?, val kind: Long, val big: Boolean)
private fun prizes(all: All): List<Prize> =
    all.courses.filter { it.finished && all.prefs.base["of:${it.id}"] == null }.map { Prize("of:${it.id}", "خلصت ${it.name}", record(it, all) + gift(it, all.courses, all.sessions).let { n -> if (n > 0) ".\nوانضاف لشجرتك ${fullDays(n)}." else "." }, habitIcon(it.icon), ribbon(it, all), true) } +
        all.grove.done.mapIndexed { i, _ -> Prize("tree:$i", "اكتملت شجرتك", "${fullDays(shapeDays.last())} من التعلّم صارت عرعرة معمّرة، وانزرعت جنبها بذرة جديدة.", null, 0, true) } +
        // the furthest station he has come to, and none behind one he has seen
        all.habits.mapNotNull { h -> val s = stationAt(all.medalDays(h)); if (s == 0 || stations.any { it > s && "habit:${h.id}:$it" in all.prefs.medals.orEmpty() }) null else Prize("habit:${h.id}:$s", "${h.name}، ${days(s)}", when (s) { 7 -> "كملت معها أول 7 أيام. عدّك يكمّل وما يتصفّر، والميدالية الجاية 30 يوم."; 30 -> "كملت معها 30 يوم. باقي ميدالية وحدة، عند 66."; else -> "وصلت آخر ميدالية. نص الناس تقريباً تثبت عندهم العادة حول هالوقت، وكمّل عليها لين تصير منك." }, habitIcon(h.icon), stationColor(s), s == stations.last()) } +
        badges(all).filter { it.got }.map { Prize(it.key, it.title, won(it), badgeIcon(it.pic), 0, false) }

private val bright = listOf(Color(0xFFFFC93C), Color(0xFFFF6B4A), Color(0xFF4FC58F), Color(0xFF4AA8FF), Color(0xFFB57BFF), Color(0xFFFF7FB0), Color(0xFFFFF0C2))
private class Bit(val x: Float, val delay: Float, val speed: Float, val sway: Float, val turn: Float, val size: Float, val color: Color, val round: Boolean)

/** Brings what he has just earned before him, one after the other, until he has seen them all. It waits until nothing lies over the page: no sheet, and no keyboard he is still writing with. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Celebration(all: All, app: App) {
    val seen = all.prefs.medals ?: return; val next = remember(all.sessions, all.courses, all.life, all.money, all.done, seen) { prizes(all).firstOrNull { it.key !in seen } }; val free = LocalWindowInfo.current.isWindowFocused && !WindowInsets.isImeVisible
    var up by remember { mutableStateOf<String?>(null) }; val wanted = next?.key
    // the wait: what is being written in several pieces is not yet to be believed
    LaunchedEffect(wanted, free) { if (wanted == null) up = null else if (free && up != wanted) { delay(if (up == null) 350 else 0); up = wanted } }
    if (next != null && up != null) key(next.key) { Show(next) { app.seenMedal(next.key) } }
}

/** The medal falls in and swings on its ribbon, with light behind it and coloured paper around. */
@Composable
private fun Show(next: Prize, close: () -> Unit) {
    val feel = LocalHapticFeedback.current; val fall = remember { Animatable(if (Live.moving) 0f else 1f) }; val time = remember { Animatable(if (Live.moving) 0f else 1.5f) }; val live = LocalLive.current
    val bits = remember { java.util.Random(next.key.hashCode().toLong()).let { r -> List(if (next.big) 130 else 80) { Bit(r.nextFloat(), r.nextFloat() * 1.6f, .28f + r.nextFloat() * .3f, r.nextFloat() * 6.28f, 90f + r.nextFloat() * 260f, 6f + r.nextFloat() * 7f, bright[r.nextInt(bright.size)], r.nextInt(4) == 0) } } }
    BackHandler { close() }; DisposableEffect(Unit) { live.watchers++; onDispose { live.watchers-- } }
    LaunchedEffect(Unit) { fall.animateTo(1f, spring(.62f, Spring.StiffnessLow)) }
    LaunchedEffect(Unit) { feel.performHapticFeedback(HapticFeedbackType.LongPress); time.animateTo(7f, tween(((7f - time.value) * 1000).toInt(), easing = LinearEasing)) }
    LaunchedEffect(Unit) { delay(420); feel.performHapticFeedback(HapticFeedbackType.Confirm) }
    val tall = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .4f).dp     // the button stays in sight on a short phone
    Box(Modifier.fillMaxSize().background(Color(0xFF0E1626)).clickable(null, null) {}.testTag("prize"), Alignment.Center) {
        val glow = Color(0xFFFFC93C)
        Canvas(Modifier.fillMaxSize()) {
            val mid = Offset(size.width / 2, size.height * .40f); val r = size.width * (.78f + .05f * sin(live.seconds.floatValue * 1.6f)) * fall.value.coerceIn(0f, 1.2f)
            if (r > 1f) drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .55f), glow.copy(alpha = .16f), Color.Transparent), mid, r), r, mid)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).systemBarsPadding().padding(28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Text("مبروك", style = t.headlineLarge, color = Color(0xFFFFE3A0))
            // it hangs from above: the swing dies away, and never quite ends
            val swing = Modifier.graphicsLayer { translationY = (fall.value - 1f) * 900.dp.toPx(); transformOrigin = TransformOrigin(.5f, -.2f); rotationZ = 20f * exp(-1.1f * time.value) * cos(4.4f * time.value) + 1.6f * sin((live.seconds.floatValue - Live.at) * 1.3f); compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent { drawContent(); val at = (time.value % 2.6f) / 1.1f; if (at < 1f) { val x = size.width * (at * 2.2f - .6f); drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .65f), Color.Transparent), Offset(x - size.width * .22f, 0f), Offset(x + size.width * .22f, size.height * .25f)), blendMode = BlendMode.SrcAtop) } }
            if (next.icon != null) Medal(next.icon, 1f, next.kind, Modifier.height(minOf(if (next.big) 300.dp else 250.dp, tall)).then(swing)) else Image(painterResource(trees.last()), null, Modifier.height(minOf(300.dp, tall)).graphicsLayer { scaleX = fall.value; scaleY = fall.value; transformOrigin = TransformOrigin(.5f, 1f) })
            Text(next.title, Modifier.padding(top = 8.dp).semantics { heading() }.testTag("prize_title"), style = t.headlineMedium, color = Color(0xFFFFF6E6), textAlign = TextAlign.Center)
            Text(next.text, style = t.bodyLarge, color = Color(0xFFE6DCC8), textAlign = TextAlign.Center)
            MainButton("كمّل", Modifier.widthIn(min = 220.dp).padding(top = 12.dp).testTag("prize_ok")) { close() }
        }
        Canvas(Modifier.fillMaxSize()) {
            val now = time.value
            bits.forEach { b -> val at = now - b.delay; if (at > 0f) { val y = (-.05f + at * b.speed) * size.height; if (y < size.height + 40) {
                val x = b.x * size.width + sin(at * 2.4f + b.sway) * 22.dp.toPx(); val s = b.size.dp.toPx(); val away = ((6.6f - now) / 1.2f).coerceIn(0f, 1f)
                if (b.round) drawCircle(b.color, s * .38f, Offset(x, y), alpha = away) else rotate(at * b.turn, Offset(x, y)) { val flat = .25f + .75f * kotlin.math.abs(cos(at * 5f + b.sway)); drawRect(b.color, Offset(x - s / 2, y - s * flat / 2), Size(s, s * flat * .62f), alpha = away) }
            } } }
        }
    }
}
