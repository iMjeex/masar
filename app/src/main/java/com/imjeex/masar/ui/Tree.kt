package com.imjeex.masar.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin

val trees = listOf(R.drawable.tree_0, R.drawable.tree_1, R.drawable.tree_2, R.drawable.tree_3, R.drawable.tree_4, R.drawable.tree_5, R.drawable.tree_6, R.drawable.tree_7, R.drawable.tree_8, R.drawable.tree_9, R.drawable.tree_10, R.drawable.tree_11)
/** How high each stands beside the grown one. */
private val heights = listOf(.26f, .34f, .46f, .52f, .62f, .68f, .75f, .81f, .87f, .92f, .96f, 1f)
/** Between two shapes it grows a little with every day. */
private fun height(g: Grove) = heights[g.shape] + (heights[g.next] - heights[g.shape]) * g.way * .8f

/** What it still needs, in his words. */
/** A full day of the tree is said for what it is: a session in everything he learns. */
fun treeSays(g: Grove) = "تصير ${shapeNames[g.next]} بعد ${days(g.left(g.next))} تخلص فيها كل مجالاتك"
fun treesCount(n: Int) = if (n == 1) "شجرة وحدة" else if (n == 2) "شجرتين" else if (n % 100 in 3..10) "$n أشجار" else "$n شجرة"

/** The juniper that grows with what he learns, those grown before it, and what the year has held. The slider goes through its shapes, not through days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreePage(all: All, m: Moment, back: () -> Unit) {
    val g = all.grove; val slide = rememberSliderState(g.shape.toFloat(), steps = shapeDays.size - 2, trackRange = 0f..(shapeDays.size - 1).toFloat()); val at = slide.value.roundToInt(); val now = at == g.shape; val live = LocalLive.current; val feel = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("tree"), Arrangement.spacedBy(GAP)) {
        PageTitle("شجرتك", if (g.done.isEmpty()) "تكبر مع كل يوم تخلص فيه تعلّمك" else "اكتملت لك ${treesCount(g.done.size)}، وهذي الجاية", back)
        Card(Modifier.fillMaxWidth()) {
            val grown by animateFloatAsState(if (now) height(g) else heights[at], tween(600), label = "tree"); DisposableEffect(Unit) { live.watchers++; onDispose { live.watchers-- } }
            Row(Modifier.fillMaxWidth().height(280.dp), verticalAlignment = Alignment.Bottom) {
                // the last one he grew stands beside the new seed
                if (g.done.isNotEmpty() && now) Image(painterResource(trees.last()), "شجرة اكتملت", Modifier.weight(1f).height(230.dp).graphicsLayer { transformOrigin = TransformOrigin(.5f, 1f); rotationZ = .4f * sin(live.seconds.floatValue * .7f + 1f) }.testTag("grown"), Alignment.BottomCenter)
                Box(Modifier.weight(1f), Alignment.BottomCenter) {
                // what it is on its way to be
                if (now && g.done.isEmpty()) Image(painterResource(trees.last()), null, Modifier.fillMaxSize().alpha(if (dark) .10f else .08f), Alignment.BottomCenter, colorFilter = ColorFilter.tint(c.onSurface))
                Crossfade(at, Modifier.fillMaxSize(), animationSpec = tween(400), label = "shape") { s -> Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                    Image(painterResource(trees[s]), null, Modifier.fillMaxWidth().fillMaxHeight(grown).graphicsLayer { transformOrigin = TransformOrigin(.5f, 1f); rotationZ = .5f * sin(live.seconds.floatValue * .8f) }.semantics { contentDescription = "${shapeNames[s]}، الشكل ${s + 1} من ${trees.size}" }, Alignment.BottomCenter)
                } }
                }
            }
            // each name under its own tree
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                if (g.done.isNotEmpty() && now) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(shapeNames.last(), style = t.titleLarge, color = c.secondary, textAlign = TextAlign.Center); Text("اكتملت", style = t.labelMedium, color = c.onSurfaceVariant) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(shapeNames[at], Modifier.testTag("shape_name"), style = t.titleLarge, color = c.secondary, textAlign = TextAlign.Center); Text("الشكل ${at + 1} من ${trees.size}", style = t.labelMedium, color = c.onSurfaceVariant) }
            }
            Slider(slide, { if (it.roundToInt() != slide.value.roundToInt()) feel.performHapticFeedback(HapticFeedbackType.SegmentTick); slide.value = it }, Modifier.testTag("tree_slider").semantics { contentDescription = "أشكال شجرتك" }, thumb = { Box(Modifier.size(28.dp).shadow(3.dp, CircleShape).background(c.tertiary, CircleShape).padding(8.dp).background(c.surfaceContainer, CircleShape)) },
                track = { s -> SliderDefaults.Track(s, Modifier.height(8.dp), colors = SliderDefaults.colors(activeTrackColor = c.tertiary, inactiveTrackColor = c.surfaceContainerHighest, activeTickColor = c.onTertiary.copy(alpha = .5f), inactiveTickColor = c.outline.copy(alpha = .6f)), drawStopIndicator = null, thumbTrackGapSize = 0.dp) })
            Text(when { now -> treeSays(g); at > g.shape -> "تصير كذا بعد ${fullDays(g.left(at))}"; else -> "كذا كانت عند ${if (at == 0) "البداية" else fullDays(shapeDays[at])}" }, Modifier.fillMaxWidth().testTag("tree_says"), style = t.titleSmall, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().height(48.dp), Alignment.Center) { if (now) Bar(g.way, Modifier.padding(horizontal = 14.dp)) else TextButton({ slide.value = g.shape.toFloat() }, Modifier.testTag("tree_now")) { Text("ارجع لشجرتك الحين", style = t.titleSmall, color = c.tertiary) } }
            Text(if (all.learning.isEmpty()) "أضف أول كورس أو مجال من التعلّم، وتبدأ شجرتك تكبر." else "اليوم الكامل إنك تكمل جلسة في كل مجال عندك، ولو كملت بعضها ينحسب لك جزء. ولو غبت، شجرتك ما تنقص.", Modifier.fillMaxWidth(), style = t.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (g.done.isNotEmpty()) Card(Modifier.fillMaxWidth().testTag("grove")) {
            CardTitle("أشجارك المكتملة")
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) { g.done.forEachIndexed { i, d -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Image(rememberSmall(trees.last(), 132.dp), null, Modifier.height(132.dp)); Text("شجرة ${i + 1}", Modifier.padding(top = 6.dp), style = t.titleSmall); Text(LocalDate.ofEpochDay(d).let { "${it.dayOfMonth} ${Days.month(d)} ${it.year}" }, style = t.bodySmall, color = c.onSurfaceVariant) } } }
        }
        val y = yearSoFar(all, m.today); Text("سنة ${LocalDate.ofEpochDay(m.today).year} للحين", Modifier.padding(start = 16.dp, top = 8.dp), style = t.titleLarge, color = c.secondary)
        val facts = listOf(days(y.active) to "أنجزت فيها", booksCount(y.books) to "خلصت", pagesCount(y.pages) to "قريت", (if (y.learned == 0) "0 د" else time(y.learned)) to "تعلّم", "${y.habits}" to "مرات العادات", "${y.lines}" to "سطور يومياتك")
        facts.chunked(2).forEach { p -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { p.forEach { (a, b) -> Card(Modifier.weight(1f).fillMaxHeight(), pad = 14) { Rolling(a, "tree:$b", style = t.titleLarge, color = c.secondary); Text(b, style = t.bodySmall, color = c.onSurfaceVariant) } } } }
    }
}
