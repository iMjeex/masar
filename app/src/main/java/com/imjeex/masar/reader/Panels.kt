package com.imjeex.masar.reader

import android.content.Intent
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imjeex.masar.app
import com.imjeex.masar.audio.Ambient
import com.imjeex.masar.audio.Phonon
import com.imjeex.masar.audio.Voice
import com.imjeex.masar.data.Fonts
import com.imjeex.masar.data.MARKER
import com.imjeex.masar.data.ReadPrefs
import com.imjeex.masar.data.READER_TOOLS
import com.imjeex.masar.pdf.Chapter
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.ui.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Page colours: paper and ink. */
val PAPERS = listOf(
    "ورق" to (0xFFF4ECD8.toInt() to 0xFF2B2118.toInt()), "أبيض" to (0xFFFFFFFF.toInt() to 0xFF1A1A1A.toInt()), "عتيق" to (0xFFE9DCC0.toInt() to 0xFF3B2C1C.toInt()),
    "رمادي" to (0xFF3A3A3C.toInt() to 0xFFE4E4E4.toInt()), "ليلي" to (0xFF16130F.toInt() to 0xFFCFC4B1.toInt()), "أسود" to (0xFF000000.toInt() to 0xFFB8B8B8.toInt()),
)
private val INKS = listOf("أسود" to 0xFF1A1A1A.toInt(), "حبر" to 0xFF2B2118.toInt(), "بني" to 0xFF3B2C1C.toInt(), "أزرق" to 0xFF14365A.toInt(), "أخضر" to 0xFF1F3D2B.toInt(), "رملي" to 0xFFCFC4B1.toInt(), "فاتح" to 0xFFE4E4E4.toInt())
val FONT_NAMES = mapOf("Amiri" to "أميري", "Scheherazade" to "شهرزاد", "Vazirmatn" to "وزير", "Literata" to "(Literata)", "Serif" to "نسخ", "النظام" to "خط الجوال")

@Composable
private fun Label(text: String, value: String? = null) = Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
    Text(text, Modifier.weight(1f), style = t.titleSmall)
    if (value != null) Text(value, style = t.titleSmall, color = c.secondary)
}

@Composable
private fun Bar(value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onDone: () -> Unit = {}, onChange: (Float) -> Unit) =
    Slider(value, onChange, Modifier.testTag(tag), onValueChangeFinished = onDone, valueRange = range,
        colors = SliderDefaults.colors(thumbColor = c.tertiary, activeTrackColor = c.tertiary, inactiveTrackColor = c.surfaceContainer))

/** Over an original page: whether the book has text, and what happens when he chooses a letter or a size. */
class Original(val hasText: Boolean, val onLetter: () -> Unit)

private enum class LookTab(val title: String) { FONT("الخط"), COLOURS("الألوان"), PAGE("الصفحة") }

/** A slider with its name and its value on the same line, so the panel stays low. */
@Composable
private fun SliderRow(name: String, value: Float, says: String, range: ClosedFloatingPointRange<Float>, tag: String, onDone: () -> Unit = {}, onChange: (Float) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.width(64.dp), style = t.titleSmall)
        Box(Modifier.weight(1f)) { Bar(value, range, tag, onDone, onChange) }
        Text(says, Modifier.width(36.dp), style = t.titleSmall, color = c.secondary, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }

/**
 * How the page looks, in three low tabs. Over a book ([live]) the page itself is the sample: it changes while the finger is
 * still on the slider. In the settings there is no page behind, so a sample stands on top.
 */
@Composable
fun DisplayPanel(p: ReadPrefs, live: Boolean = false, onClose: (() -> Unit)? = null, original: Original? = null) {
    val ctx = LocalContext.current; val app = ctx.app
    var tab by remember { mutableStateOf(if (original == null) LookTab.FONT else LookTab.COLOURS) }
    var size by remember { mutableFloatStateOf(p.fontSize) }
    var spacing by remember { mutableFloatStateOf(p.spacing) }
    fun save(change: (ReadPrefs) -> ReadPrefs) = app.shelve { prefs(change) }
    // each save cuts the book anew: over a book it waits for the finger to rest a moment, not for it to lift
    LaunchedEffect(size, spacing) { if (live && (size != p.fontSize || spacing != p.spacing)) { kotlinx.coroutines.delay(160); save { it.copy(fontSize = size, spacing = spacing) }; original?.onLetter?.invoke() } }
    val done = { save { it.copy(fontSize = size, spacing = spacing) }; Unit }
    Column(Modifier.fillMaxWidth()) {
        if (!live) Sample(p, size, spacing)
        Row(Modifier.fillMaxWidth().padding(top = if (live) 0.dp else 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Segments(LookTab.entries.filter { original?.hasText != false || it != LookTab.FONT }.map { it to it.title }, tab, "display_tab", Modifier.weight(1f)) { v -> tab = v }
            if (onClose != null) IconBtn(Icons.X, "أغلق", Modifier.offset(x = 17.dp).testTag("display_close"), tint = c.onBackground, onClick = onClose)
        }
        // every tab is as high as the tallest: the page above does not jump from one to the other
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 160.dp), verticalArrangement = Arrangement.spacedBy(4.dp, if (tab == LookTab.PAGE) Alignment.Top else Alignment.CenterVertically)) {
            when (tab) {
                LookTab.FONT -> {
                    val chips = rememberScrollState()
                    Row(Modifier.fillMaxWidth().fadeEnd { chips.canScrollForward }.horizontalScroll(chips), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Fonts.names.forEach { n -> Chip(FONT_NAMES[n] ?: n, p.font == n, Modifier.testTag("font_$n")) { save { it.copy(font = n) }; original?.onLetter?.invoke() } }
                    }
                    SliderRow("الحجم", size, "${size.toInt()}", 14f..40f, "size_slider", done) { size = it }
                    SliderRow("التباعد", spacing, "\u2066%.1f\u2069".format(java.util.Locale.US, spacing), 1.1f..2.4f, "spacing_slider", done) { spacing = it }
                }
                LookTab.COLOURS -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        PAPERS.forEachIndexed { i, (name, col) ->
                            val on = p.pageColor == col.first
                            Box(Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { save { it.copy(pageColor = col.first, textColor = col.second) } }.semantics { contentDescription = "صفحة $name" }.testTag("paper_$name"), contentAlignment = edge(i, PAPERS.lastIndex)) {
                                Box(Modifier.size(42.dp).clip(CircleShape).background(Color(col.first)).border(if (on) 3.dp else 1.dp, if (on) c.tertiary else c.outline, CircleShape), contentAlignment = Alignment.Center) {
                                    Text("أ", style = t.titleMedium, color = Color(col.second))
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        INKS.forEachIndexed { i, (name, ink) ->
                            val on = p.textColor == ink
                            Box(Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { save { it.copy(textColor = ink) } }.semantics { contentDescription = "خط $name" }.testTag("ink_$name"), contentAlignment = edge(i, INKS.lastIndex)) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(ink)).border(if (on) 3.dp else 1.dp, if (on) c.tertiary else c.outline, CircleShape))
                            }
                        }
                    }
                    if (live) LightRow()
                }
                LookTab.PAGE -> {
                    Segments(listOf(true to "طيّ مثل الورق", false to "انزلاق"), p.fold, "turn", Modifier.fillMaxWidth()) { v -> save { it.copy(fold = v) } }
                    if (original != null) Segments(listOf(true to "الأطراف مقصوصة", false to "الصفحة كاملة"), p.crop, "crop", Modifier.fillMaxWidth().padding(top = 8.dp)) { v -> save { it.copy(crop = v) } }
                    else if (Build.VERSION.SDK_INT >= 29) Segments(listOf(false to "سطور حرّة", true to "سطور متساوية"), p.justify, "justify", Modifier.fillMaxWidth().padding(top = 8.dp)) { v -> save { it.copy(justify = v) } }
                }
            }
        }
    }
}

/** The first and the last of a row stand on the panel's own lines. */
private fun edge(i: Int, last: Int) = if (i == 0) Alignment.CenterStart else if (i == last) Alignment.CenterEnd else Alignment.Center

/** The brightness of the screen while a book is open. */
@Composable
private fun LightRow() {
    // inside a sheet the context is not the activity itself, and the brightness belongs to the activity's window
    val window = LocalContext.current.activity()?.window
    var light by remember { mutableFloatStateOf(Light.level ?: 0.6f) }
    SliderRow("السطوع", light, com.imjeex.masar.data.percent((light * 100).toInt()), 0.02f..1f, "light_slider") { v -> light = v; window?.let { Light.set(it, v) } }
}

/** The look's panel over the book: low, with nothing darkened behind it. */
@Composable
fun BoxScope.LookOverPage(show: Boolean, p: ReadPrefs, original: Original? = null, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler(show, onClose)
    androidx.compose.animation.AnimatedVisibility(show, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut() + slideOutVertically { it / 3 }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.background)
            .pointerInput(Unit) { detectTapGestures { } }          // a touch between the controls is not a touch on the page under them
            .navigationBarsPadding().padding(20.dp, 12.dp).testTag("display_sheet")) { DisplayPanel(p, live = true, onClose, original) }
    }
}

private const val PLAIN = "كان الكتاب على الرف القديم، وكان الضوء يسقط عليه كل مساء. "

@Composable
private fun Sample(p: ReadPrefs, size: Float, spacing: Float) {
    val ctx = LocalContext.current
    val face = remember(p.font) { FontFamily(Typeface(Fonts.get(ctx, p.font))) }
    val dark = android.graphics.Color.luminance(p.textColor) > 0.5f
    // the page widens the font's own line height, and so does the sample
    val natural = remember(p.font) { android.graphics.Paint().apply { typeface = Fonts.get(ctx, p.font); textSize = 100f }.fontSpacing / 100f }
    val text = buildAnnotatedString {
        append(PLAIN)
        pushStyle(SpanStyle(color = if (dark) Color(0xFF1A1A1A) else Color.Unspecified)); append("ومن يقرأ كل يوم يجد في الكتب أصدقاء."); pop()
    }
    var laid by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Box(Modifier.fillMaxWidth().heightIn(min = 132.dp).clip(MaterialTheme.shapes.large).background(Color(p.pageColor)).border(1.dp, c.outlineVariant, MaterialTheme.shapes.large).padding(20.dp).testTag("font_preview")) {
        Text(text, Modifier.drawBehind {
            // the same pen as on the page: over the letters, not over the space between the lines
            val l = laid ?: return@drawBehind; val em = size.sp.toPx()
            for (i in 0 until l.lineCount) {
                val a = maxOf(PLAIN.length, l.getLineStart(i)); val z = minOf(text.length, l.getLineEnd(i, visibleEnd = true)); if (a >= z) continue
                val one = l.getBoundingBox(a); val two = l.getBoundingBox(z - 1); val x = minOf(one.left, two.left); val base = l.getLineBaseline(i)
                drawRoundRect(Color(MARKER).copy(alpha = 0.78f), Offset(x - 2.dp.toPx(), base - em * 0.82f), Size(maxOf(one.right, two.right) - x + 4.dp.toPx(), em * 1.24f), CornerRadius(em * 0.18f))
            }
        }, onTextLayout = { laid = it }, fontFamily = face, fontSize = size.sp, lineHeight = (size * spacing * natural).sp, color = Color(p.textColor), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundsSheet(p: ReadPrefs, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val on by Ambient.playing.collectAsState()
    var v by remember { mutableFloatStateOf(p.soundVolume) }
    Sheet(onDismiss, "sounds_sheet", "أصوات الخلفية") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("بدون", on == null, Modifier.testTag("sound_off")) { Ambient.stop() }
            Ambient.sounds.forEach { (id, name, _) -> Chip(name, on == id, Modifier.testTag("sound_$id")) { if (on == id) Ambient.stop() else Ambient.play(ctx, id) } }
        }
        Label("مستوى الصوت")
        Bar(v, 0.05f..1f, "sound_volume", { ctx.app.shelve { prefs { it.copy(soundVolume = v) } } }) { v = it }
    }
}

/** Who reads aloud. A touch chooses the voice and lets it be heard: the book goes on with it, or it says a few words. */
@Composable
fun VoiceSheet(p: ReadPrefs, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val app = ctx.app; val scope = rememberCoroutineScope()
    var last by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun pick(id: String) { last?.cancel(); Voice.quiet(); last = scope.launch {
        app.library.prefs { it.copy(voice = id) }; kotlinx.coroutines.withTimeoutOrNull(1000) { app.all.first { it.read.voice == id } }
        if (Voice.state.value != null) Voice.resume() else if (id.isNotEmpty()) Voice.hello(ctx, id)
    } }
    DisposableEffect(Unit) { onDispose { Voice.quiet() } }
    Sheet(onDismiss, "voice_sheet", "صوت القراءة") {
        (Phonon.people.map { Triple(it.id, it.name, it.about) } + Triple("", "صوت الجوال", "الصوت المركّب في جوالك")).forEach { (id, name, about) ->
            val on = p.voice == id
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.large).background(if (on) c.surfaceContainer else c.background)
                .selectable(on, role = Role.RadioButton) { pick(id) }.padding(16.dp, 6.dp).testTag("voice_${id.ifEmpty { "phone" }}"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(name, style = t.titleMedium, color = if (on) c.secondary else c.onBackground); Text(about, style = t.bodySmall, color = c.onSurfaceVariant) }
                androidx.compose.material3.Icon(if (on) Icons.Check else Icons.Play, null, tint = if (on) c.tertiary else c.onSurfaceVariant)
            }
        }
    }
}

private fun sleepSays(s: com.imjeex.masar.audio.Sleep?) = when {
    s == null -> ""
    s.at > 0 -> "يوقف بعد " + com.imjeex.masar.data.time((((s.at - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0) + 59_000) / 1000).toInt())
    else -> "يوقف بنهاية الفصل"
}

/** When the voice, and the sound behind it, stop by themselves. [next]: the chapter after the one being read. */
@Composable
private fun SleepSheet(on: com.imjeex.masar.audio.Sleep?, next: Chapter?, chapters: Boolean, onDismiss: () -> Unit) = Sheet(onDismiss, "sleep_sheet", "مؤقت النوم", guard = false) {
    @Composable fun Choice(name: String, tag: String, chosen: Boolean, pick: () -> Unit) =
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.large).background(if (chosen) c.surfaceContainer else c.background)
            .selectable(chosen, role = Role.RadioButton) { pick(); onDismiss() }.padding(16.dp, 6.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(name, style = t.titleMedium, color = if (chosen) c.secondary else c.onBackground) }
            if (chosen) androidx.compose.material3.Icon(Icons.Check, null, tint = c.tertiary)
        }
    Choice("بدون مؤقت", "sleep_off", on == null) { Voice.wakeUp() }
    Choice("15 دقيقة", "sleep_15", on?.minutes == 15) { Voice.sleepAfter(15) }
    Choice("30 دقيقة", "sleep_30", on?.minutes == 30) { Voice.sleepAfter(30) }
    Choice("ساعة", "sleep_60", on?.minutes == 60) { Voice.sleepAfter(60) }
    if (chapters) Choice("نهاية الفصل", "sleep_chapter", on != null && on.at == 0L) { Voice.sleepBefore(next) }
    var own by remember { mutableStateOf("") }; val minutes = own.toIntOrNull() ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(own, { own = digits(it).take(3) }, "أو اكتب كم دقيقة", "sleep_minutes", Modifier.weight(1f), number = true)
        MainButton("ابدأ", Modifier.padding(top = 8.dp).testTag("sleep_own"), enabled = minutes > 0) { Voice.sleepAfter(minutes); onDismiss() }
    }
    if (on != null && on.at > 0) Text(sleepSays(on), Modifier.padding(16.dp, 8.dp), style = t.bodyMedium, color = c.secondary)
}

/** While the voice reads: when it stops, pause, who reads, speed, stop. */
@Composable
fun ListenBar(p: ReadPrefs, chapters: List<Chapter>, onToggle: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val now = Voice.state.collectAsState().value ?: return
    val sleep by Voice.sleep.collectAsState()
    val left by produceState("", sleep) { while (true) { value = sleepSays(sleep); kotlinx.coroutines.delay(5_000) } }
    val who = Phonon.people.firstOrNull { it.id == now.voice }
    val says = if (!now.playing) "الاستماع موقّف" else if (now.end == now.start) "أجهّز الصوت" else if (who != null) "يقرأ لك" else "يقرأ لك صوت الجوال"
    Text(listOf(says, if (now.playing && left.isNotEmpty()) "و$left" else "").filter { it.isNotEmpty() }.joinToString("، "), Modifier.testTag("listen_says"), style = t.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("listen_bar"), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(if (now.playing) Icons.Pause else Icons.Play, if (now.playing) "وقّف مؤقتاً" else "كمّل", Modifier.offset(x = (-14).dp).testTag("listen_toggle"), tint = c.tertiary) { onToggle() }
        var choose by remember { mutableStateOf(false) }
        if (Phonon.available(app) && app.all.value.library.book(now.bookId)?.language != "en") Chip(who?.name ?: "الصوت", false, Modifier.testTag("listen_who")) { choose = true }
        if (choose) VoiceSheet(p) { choose = false }
        Spacer(Modifier.weight(1f))
        var timer by remember { mutableStateOf(false) }
        IconBtn(Icons.Moon, "مؤقت النوم", Modifier.testTag("listen_sleep"), tint = if (sleep != null) c.tertiary else c.onBackground) { timer = true }
        if (timer) SleepSheet(sleep, chapters.getOrNull(Chapters.current(chapters, now.page, now.start) + 1), chapters.isNotEmpty()) { timer = false }
        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f)
        TextButton({
            val next = speeds[(speeds.indexOfFirst { it >= p.voiceSpeed - 0.01f } + 1) % speeds.size]
            // the voice reads its speed from the settings: saved first, then it starts again
            scope.launch { app.library.prefs { it.copy(voiceSpeed = next) }; kotlinx.coroutines.withTimeoutOrNull(1000) { app.all.first { it.read.voiceSpeed == next } }; Voice.restart() }
        }, Modifier.testTag("listen_speed").semantics { contentDescription = "سرعة القراءة" }) { Text("\u2066${if (p.voiceSpeed % 1f == 0f) p.voiceSpeed.toInt().toString() else p.voiceSpeed.toString()}×\u2069", color = c.secondary) }
        IconBtn(Icons.X, "أنهِ الاستماع", Modifier.offset(x = 17.dp).testTag("listen_stop"), tint = c.onBackground) { Voice.stop() }
    }
}

/** Says plainly why the voice did not start, and opens the place that fixes it. */
@Composable
fun VoiceProblem() {
    val ctx = LocalContext.current
    val why = Voice.problem.collectAsState().value ?: return
    if (why == "space") return Ask("ما فيه مساحة كافية", "صوت القراءة يحتاج حوالي 150 ميقا فاضية في الجوال أول مرة. فضّ شوي من المساحة وجرّب مرة ثانية.", "افتح التخزين", { Voice.problem.value = null }, loses = false) {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
    }
    Ask(if (why == "voice") "الصوت مو منزّل على جوالك" else "قارئ الصوت ما اشتغل",
        if (why == "voice") "الاستماع يستخدم صوت جوالك نفسه، ولغة هالكتاب مو منزّلة فيه. نزّلها مرة وحدة وتشتغل بدون نت."
        else "جوالك يحتاج محرك تحويل النص لكلام. افتح الإعدادات واختر محرك، مثل محرك (Google).", "افتح الإعدادات", { Voice.problem.value = null }, loses = false) {
        val go = listOf(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA), Intent("com.android.settings.TTS_SETTINGS"), Intent(android.provider.Settings.ACTION_SETTINGS))
        (if (why == "voice") go else go.drop(1)).any { runCatching { ctx.startActivity(it) }.isSuccess }
    }
}

/** Sounds are for while reading: silent when the app is left, gone when the book is closed. The voice goes on with the screen off. */
@Composable
fun ReaderAudio(bookId: Long) {
    val owner = LocalLifecycleOwner.current
    // the voice stopped with the screen off: the sound behind it stops too
    LaunchedEffect(owner) { Voice.state.collect { if (it?.playing != true && !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) Ambient.hold() } }
    DisposableEffect(owner, bookId) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && Voice.state.value?.playing != true) Ambient.hold()
            if (e == Lifecycle.Event.ON_START) Ambient.resume()
        }
        owner.lifecycle.addObserver(o)
        // from the text to the original pages both are there for a moment: only the last one to leave ends the sounds
        playing++; onDispose { owner.lifecycle.removeObserver(o); if (--playing == 0) { Ambient.stop(); Voice.stop(); Voice.problem.value = null } }
    }
}
private var playing = 0

private class Found(val page: Int, val offset: Int, val words: String)

/** Finds words in the book, and corrects a word on every page. */
@Composable
fun SearchSheet(bookId: Long, texts: List<String>, onDismiss: () -> Unit, onGo: (Int, Int) -> Unit, onChanged: () -> Unit) {
    val lib = LocalContext.current.app.library
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var with by remember { mutableStateOf("") }
    var replacing by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    val found by produceState<List<Found>>(emptyList(), q, texts) {
        value = if (q.trim().length < 2) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            texts.asSequence().flatMapIndexed { p, tx ->
                generateSequence(tx.indexOf(q.trim(), ignoreCase = true).takeIf { it >= 0 }) { i -> tx.indexOf(q.trim(), i + q.trim().length, ignoreCase = true).takeIf { it >= 0 } }
                    .map { i -> Found(p, i, around(tx, i, i + q.trim().length)) }
            }.take(500).toList()
        }
    }
    Sheet(onDismiss, "search_sheet", "البحث في الكتاب", scroll = false, guard = false) {
        Field(q, { q = it; said = "" }, "كلمة أو جملة", "find_field")
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(said.ifEmpty { if (q.trim().length < 2) "" else if (found.isEmpty()) "ما لقيتها" else if (found.size >= 500) "أول 500 نتيجة" else "النتائج: ${found.size}" }, Modifier.weight(1f).testTag("find_count"), style = t.bodyMedium, color = c.onSurfaceVariant)
            if (q.isNotBlank()) TextButton({ replacing = !replacing }, Modifier.offset(x = 12.dp).testTag("replace_open")) { Text("صحّحها في كل الكتاب", color = c.secondary) }
        }
        if (replacing) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(with, { with = it }, "الصحيح، أو فاضي للحذف", "replace_field", Modifier.weight(1f))
            MainButton("صحّح", Modifier.padding(top = 8.dp).testTag("replace_all"), enabled = q.isNotBlank()) { sure = true }
        }
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(found) { f ->
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onGo(f.page, f.offset) }.padding(vertical = 10.dp)) {
                    Text("صفحة ${f.page + 1}", style = t.bodySmall, color = c.secondary)
                    Text("…${f.words}…", style = t.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (sure) Ask("تأكيد التصحيح", (if (with.isBlank()) "تنحذف كلمة «${q.trim()}»" else "تتغير كلمة «${q.trim()}» إلى «${with.trim()}»") + " في كل الكتاب. ولو جات جزء من كلمة أطول ما تتغير.", "صحّح", { sure = false }, loses = false) {
        scope.launch { val n = lib.replaceWord(bookId, q.trim(), with.trim()); replacing = false; onChanged(); said = if (n == 0) "ما لقيتها ككلمة كاملة" else "تصحّحت ${com.imjeex.masar.data.times(n)}" }
    }
}

/** Which buttons stand on the page: each can be put away. */
@Composable
fun ToolsSheet(p: ReadPrefs, onDismiss: () -> Unit) = Sheet(onDismiss, "tools_sheet", "أزرار القارئ") {
    val app = LocalContext.current.app
    Column { READER_TOOLS.forEach { (id, name) -> SwitchRow(name, id !in p.hiddenTools, "show_$id") { on -> app.shelve { prefs { it.copy(hiddenTools = if (on) it.hiddenTools - id else it.hiddenTools + id) } } } } }
}
