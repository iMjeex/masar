package com.imjeex.masar.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin

val trees = listOf(R.drawable.tree_0, R.drawable.tree_1, R.drawable.tree_2, R.drawable.tree_3, R.drawable.tree_4, R.drawable.tree_5)
private fun badgeIcon(k: String) = when (k) { "candle" -> Icons.Flame; "hours" -> Icons.Clock; "days" -> Icons.CalendarDays; "book" -> Icons.BookOpen; "good" -> Icons.Sparkles; "week" -> Icons.CircleCheck; "goal" -> Icons.Target; else -> Icons.Coins }
/** How high each stands beside the grown one. */
private val treeHeights = listOf(.34f, .44f, .54f, .68f, .84f, 1f)

/** The year's juniper: it grows with the days on which something was done. The slider goes through the year; past today it is a guess. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearPage(all: All, m: Moment, back: () -> Unit) {
    val today = m.today; val date = LocalDate.ofEpochDay(today); val first = date.withDayOfYear(1).toEpochDay(); val length = date.lengthOfYear(); var at by rememberSaveable { mutableFloatStateOf((today - first).toFloat()) }
    val day = first + at.roundToInt(); val y = yearAt(all, day, today); val stage = treeStage(y.active); val live = LocalLive.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("year"), Arrangement.spacedBy(GAP)) {
        PageTitle("شجرة ${date.year}", if (length - date.dayOfYear < 21) "باقي ${days(length - date.dayOfYear + 1)} وتبدأ شجرة ${date.year + 1}" else null, back)
        Card(Modifier.fillMaxWidth()) {
            val grown by animateFloatAsState(treeHeights[stage], tween(700), label = "tree"); DisposableEffect(Unit) { live.watchers++; onDispose { live.watchers-- } }
            Box(Modifier.fillMaxWidth().height(280.dp), Alignment.BottomCenter) { Crossfade(stage, animationSpec = tween(500), label = "stage") { s -> Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                Image(painterResource(trees[s]), null, Modifier.fillMaxHeight(grown).graphicsLayer { transformOrigin = TransformOrigin(.5f, 1f); rotationZ = .5f * sin(live.seconds.floatValue * .8f) }.semantics { contentDescription = "شجرتك، المرحلة ${s + 1} من 6" })
            } } }
            Text(if (day == today) "اليوم" else Days.dayDate(day), Modifier.fillMaxWidth().padding(top = 12.dp).testTag("year_day"), style = t.titleLarge, color = c.secondary, textAlign = TextAlign.Center)
            Slider(at, { at = it }, Modifier.testTag("year_slider").semantics { contentDescription = "يوم من السنة" }, valueRange = 0f..(length - 1).toFloat(), thumb = { Box(Modifier.size(28.dp).shadow(3.dp, CircleShape).background(c.tertiary, CircleShape).padding(8.dp).background(c.surfaceContainer, CircleShape)) },
                track = { s -> SliderDefaults.Track(s, Modifier.height(8.dp), colors = SliderDefaults.colors(activeTrackColor = c.tertiary, inactiveTrackColor = c.surfaceContainerHighest), drawStopIndicator = null, thumbTrackGapSize = 0.dp) })
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) { Text("يناير", style = t.labelMedium, color = c.onSurfaceVariant); Text("ديسمبر", style = t.labelMedium, color = c.onSurfaceVariant) }
            Text(if (y.guess) (if (y.active == 0) "أنجز كم يوم، ونتوقع لك باقي السنة" else "لو كملت على نفس مشيك") else if (day == today) "تكبر مع كل يوم تنجز فيه شي. اسحب وشوف كيف بتصير آخر السنة" else "تكبر مع كل يوم تنجز فيه شي، وما تنقص لو غبت", Modifier.fillMaxWidth().testTag("year_says"), style = t.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            if (day != today) TextButton({ at = (today - first).toFloat() }, Modifier.align(Alignment.CenterHorizontally).testTag("year_today")) { Text("ارجع لليوم", style = t.titleSmall, color = c.tertiary) }
        }
        val facts = listOf(days(y.active) to "أنجزت فيها", booksCount(y.books) to "خلصت", pagesCount(y.pages) to "قريت", (if (y.learned == 0) "0 د" else time(y.learned)) to "تعلّم", "${y.habits}" to "مرات العادات", "${y.lines}" to "سطور يومياتك")
        facts.chunked(2).forEach { p -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { p.forEach { (a, b) -> Card(Modifier.weight(1f).fillMaxHeight(), pad = 14) { Text(a, style = t.titleLarge, color = c.secondary); Text(b, style = t.bodySmall, color = c.onSurfaceVariant) } } } }
        val l = badges(all)
        Card(Modifier.fillMaxWidth().testTag("badges")) {
            CardTitle("شاراتك"); Text("${l.count { it.got }} من ${l.size}، محسوبة من أول ما بديت", style = t.bodyMedium, color = c.onSurfaceVariant)
            l.sortedBy { !it.got }.chunked(3).forEach { row -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { row.forEach { b -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(92.dp), Alignment.BottomCenter) {
                    Image(painterResource(R.drawable.medal), null, Modifier.fillMaxHeight().alpha(if (b.got) 1f else .38f), colorFilter = if (b.got) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
                    Icon(badgeIcon(b.pic), null, Modifier.padding(bottom = 17.dp).size(22.dp), tint = if (b.got) Color(0xFF5A3E12) else c.outline)
                }
                Text(b.title, Modifier.padding(top = 4.dp), style = t.titleSmall, color = if (b.got) c.onSurface else c.onSurfaceVariant, textAlign = TextAlign.Center); Text(if (b.got) "أخذتها" else "${b.now} من ${b.need}", style = t.bodySmall, color = c.onSurfaceVariant)
            } }; repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } } }
        }
    }
}
