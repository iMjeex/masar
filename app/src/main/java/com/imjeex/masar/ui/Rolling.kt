package com.imjeex.masar.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay

/** What each number said when he last saw it: he comes back from spending, and sees it go down. */
private val said = HashMap<String, String>()

/**
 * A number whose figures roll to what they are now: up when it grew, down when it shrank, and only those that changed. [key] names it among the numbers of the app.
 * Words around it stand still. For one who listens to the screen it is one text, and always the true one.
 */
@Composable
fun Rolling(text: String, key: String, modifier: Modifier = Modifier, style: TextStyle, color: Color = Color.Unspecified) {
    // several words go on to the next line where there is no room; a number is never cut away
    if (' ' in text.trim()) return RollingLine(text, key, modifier, style, color)
    var now by remember(key) { mutableStateOf(said[key]?.takeIf { Live.moving && alike(it, text) } ?: text) }
    // the page comes to rest first
    val fresh = remember(key) { booleanArrayOf(true) }
    LaunchedEffect(text) { if (now != text) { if (fresh[0]) delay(260); now = text }; fresh[0] = false; said[key] = text }
    val m = NUMBER.find(now); val whole = Modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }
    if (m == null) return Text(now, modifier.then(whole), style = style, color = color, maxLines = 1)
    val before = now.substring(0, m.range.first); val after = now.substring(m.range.last + 1); val value = m.value.replace(",", "").toDoubleOrNull() ?: 0.0
    val was = remember(key) { doubleArrayOf(value, 1.0) }; if (was[0] != value) { was[1] = if (value > was[0]) 1.0 else -1.0; was[0] = value }; val up = was[1] > 0
    val still = style.copy(fontFeatureSettings = "tnum")
    Row(modifier.then(whole), verticalAlignment = Alignment.CenterVertically) {
        if (before.isNotEmpty()) Text(before, style = style, color = color, maxLines = 1)
        // figures are written from the left, and each keeps its place counted from the last one: 950 becomes 1,050 without the others moving
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row { val n = m.value
            n.forEachIndexed { i, ch -> key(n.length - i) { AnimatedContent(ch, transitionSpec = {
                (fadeIn(tween(ROLL, 0, Flow.rest)) + slideInVertically(tween(ROLL, 0, Flow.rest)) { if (up) it / 3 else -it / 3 }) togetherWith (fadeOut(tween(ROLL / 4)) + slideOutVertically(tween(ROLL, 0, Flow.rest)) { if (up) -it / 3 else it / 3 }) using SizeTransform(clip = false)
            }, label = "figure") { Text("$it", style = still, color = color, maxLines = 1) } } } } }
        if (after.isNotEmpty()) Text(after, style = style, color = color, maxLines = 1)
    }
}
/** A sentence of several lines whose numbers roll. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RollingLine(text: String, key: String, modifier: Modifier = Modifier, style: TextStyle, color: Color = Color.Unspecified) =
    androidx.compose.foundation.layout.FlowRow(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) { val words = text.split(' ')
        words.forEachIndexed { i, w -> val word = if (i < words.lastIndex) "$w " else w; if (NUMBER.containsMatchIn(w)) Rolling(word, "$key:$i", style = style, color = color) else Text(word, style = style, color = color, maxLines = 1) } }
private const val ROLL = 520
private val NUMBER = Regex("[-−]?\\d[\\d,]*(?:\\.\\d+)?")
/** The same words with another number in them. */
private fun alike(a: String, b: String) = NUMBER.replaceFirst(a, "#") == NUMBER.replaceFirst(b, "#") && NUMBER.containsMatchIn(a)
