package com.imjeex.masar.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import com.imjeex.masar.app
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.imjeex.masar.logic.Days

val c @Composable get() = MaterialTheme.colorScheme
val t @Composable get() = MaterialTheme.typography
val EDGE = 16.dp
val GAP = 12.dp

/** The pictures of habits, by the name they are stored under. */
val habitIcons: List<Pair<String, ImageVector>> = listOf(
    "sparkles" to Icons.Sparkles, "book" to Icons.BookOpen, "study" to Icons.GraduationCap, "language" to Icons.Languages, "chart" to Icons.ChartColumn, "code" to Icons.Code,
    "walk" to Icons.Footprints, "gym" to Icons.Dumbbell, "moon" to Icons.Moon, "phone" to Icons.Smartphone, "home" to Icons.House, "pen" to Icons.PenLine,
    "money" to Icons.Wallet, "family" to Icons.HeartHandshake, "leaf" to Icons.Leaf, "target" to Icons.Target,
)
/** And the signs only what is learned has, as [com.imjeex.masar.logic.Subjects] gives them. */
val courseIcons: List<Pair<String, ImageVector>> = habitIcons + listOf(
    "idea" to Icons.Lightbulb, "ai" to Icons.Bot, "security" to Icons.ShieldCheck, "network" to Icons.Network, "computer" to Icons.Cpu, "arabic" to Icons.PenLine, "quran" to Icons.MoonStar, "math" to Icons.Pi, "science" to Icons.FlaskConical, "physics" to Icons.Atom, "space" to Icons.Telescope, "biology" to Icons.Dna,
    "medicine" to Icons.Stethoscope, "firstaid" to Icons.HeartPulse, "pharmacy" to Icons.Pill, "nutrition" to Icons.Utensils, "mind" to Icons.Brain, "calm" to Icons.Flower2, "law" to Icons.Scale, "history" to Icons.Landmark, "globe" to Icons.Globe, "travel" to Icons.Plane, "ship" to Icons.Ship, "business" to Icons.Briefcase,
    "people" to Icons.Users, "marketing" to Icons.Megaphone, "shop" to Icons.Store, "invest" to Icons.TrendingUp, "calc" to Icons.Calculator, "project" to Icons.ClipboardList, "quality" to Icons.CircleCheck, "design" to Icons.Palette, "write" to Icons.PenLine, "teach" to Icons.Presentation, "mic" to Icons.Mic, "video" to Icons.Clapperboard,
    "camera" to Icons.Camera, "music" to Icons.Music, "electric" to Icons.Zap, "tools" to Icons.Wrench, "wood" to Icons.Hammer, "build" to Icons.HardHat, "car" to Icons.Car, "sew" to Icons.Scissors, "cook" to Icons.ChefHat, "cake" to Icons.Cake, "coffee" to Icons.Coffee, "bike" to Icons.Bike,
    "swim" to Icons.Waves, "ball" to Icons.Volleyball, "horse" to Icons.PawPrint, "plant" to Icons.Sprout, "game" to Icons.Gamepad2, "puzzle" to Icons.Puzzle,
)
fun habitIcon(name: String): ImageVector = courseIcons.firstOrNull { it.first == name }?.second ?: Icons.Target

/** Gives a little under the finger. */
@Composable
fun Modifier.press(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState(); val s by animateFloatAsState(if (down) .97f else 1f, tween(120), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
}

@Composable
private fun Pill(text: String, icon: ImageVector?, bg: Color, fg: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val ink = if (enabled) fg else c.outline
    Row(modifier.press(src).heightIn(min = 52.dp).clip(CircleShape).background(if (enabled) bg else c.surfaceContainerHigh).clickable(src, ripple(), enabled, role = Role.Button, onClick = onClick).padding(20.dp, 8.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(8.dp)) }
        // its words stay on one line: where they do not fit, also with the phone's letters made large, they become a little smaller
        var fit by remember(text, LocalDensity.current.fontScale) { mutableFloatStateOf(1f) }
        Text(text, Modifier.testTag("pill"), style = t.labelLarge.copy(fontSize = t.labelLarge.fontSize * fit), color = ink, maxLines = 1, softWrap = false, onTextLayout = { if (it.hasVisualOverflow && fit > .66f) fit -= .04f })
    }
}
@Composable fun MainButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val draft = LocalDraft.current; if (draft != null) SideEffect { draft.name = text; draft.save = if (enabled) onClick else null; draft.keeps = true; draft.ready = enabled }
    Pill(text, icon, c.primary, c.onPrimary, if (draft == null) modifier else modifier.onGloballyPositioned { draft.end = it.boundsInWindow(clipBounds = false).bottom }, enabled, onClick)
}
/** Two buttons beside each other, or one under the other on a narrow phone or with large letters. */
@Composable fun Two(modifier: Modifier = Modifier, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    val conf = LocalConfiguration.current
    if (conf.screenWidthDp / conf.fontScale < 320) Column(modifier, Arrangement.spacedBy(10.dp)) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) } else Row(modifier, Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
}
@Composable fun QuietButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) = Pill(text, icon, c.surfaceContainerHigh, c.onSurface, modifier.border(1.dp, c.outline.copy(alpha = .45f), CircleShape), enabled, onClick)

/** A message can be pushed aside instead of waited for. */
fun Modifier.swipeAway(onGone: () -> Unit): Modifier = pointerInput(Unit) { var x = 0f; detectHorizontalDragGestures({ x = 0f }) { ch, by -> ch.consume(); x += by; if (kotlin.math.abs(x) > 48.dp.toPx()) { x = 0f; onGone() } } }

/** Asks to be allowed to remind him, the first time there is something to be reminded of. */
@Composable
fun askNotices(): () -> Unit {
    val ctx = LocalContext.current; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return { if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) runCatching { ask.launch(Manifest.permission.POST_NOTIFICATIONS) } }
}

/** The paper card everything lies on. */
@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Int = 16, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier, MaterialTheme.shapes.large, c.surfaceContainer, c.onSurface, shadowElevation = 1.dp) {
        Column((if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(pad.dp), content = content)
    }

/** How far a round button of 48 comes down to stand on the line of a page's title. */
@Composable fun titleDrop() = with(LocalDensity.current) { 20.dp + t.headlineLarge.lineHeight.toDp() / 2 - 24.dp }

/** A card's title with a word to press at its end. The word may be touched all around, but takes no more room than it is seen to take. */
@Composable
fun CardHead(title: String, word: String, tag: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    CardTitle(title, Modifier.weight(1f)); TextButton(onClick, Modifier.layout { m, k -> val p = m.measure(k); val out = 12.dp.roundToPx(); layout(p.width - out, 0) { p.placeRelative(0, -p.height / 2) } }.testTag(tag)) { Text(word, style = t.titleSmall, color = c.tertiary) }
}

/** For a line to press at the foot of a card: the air inside it is part of the card's own foot. */
fun Modifier.lowFoot() = layout { m, k -> val p = m.measure(k); layout(p.width, p.height - 8.dp.roundToPx()) { p.place(0, 0) } }

/** The last line of a list: adds another. Its plus stands under the ticks above, its words under theirs. */
@Composable
fun AddLine(text: String, tag: String, alone: Boolean = false, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().lowFoot().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(if (alone) 28.dp else 48.dp), Alignment.Center) { Icon(Icons.Plus, null, Modifier.size(20.dp), tint = c.tertiary) }; Text(text, Modifier.padding(start = 8.dp), style = t.titleSmall, color = c.tertiary)
}

/** A picture drawn much smaller than it is painted has rough edges: it is halved until it is near its size. */
@Composable
fun rememberSmall(id: Int, height: androidx.compose.ui.unit.Dp): androidx.compose.ui.graphics.painter.Painter {
    val ctx = LocalContext.current; val px = with(LocalDensity.current) { height.roundToPx() }
    return remember(id, px) { var b = android.graphics.BitmapFactory.decodeResource(ctx.resources, id); while (b.height >= px * 2) b = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true); androidx.compose.ui.graphics.painter.BitmapPainter(b.asImageBitmap(), filterQuality = androidx.compose.ui.graphics.FilterQuality.High) }
}

@Composable fun CardTitle(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = t.titleLarge, color = c.secondary)

@Composable
fun ScreenTitle(text: String, sub: String? = null) = Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
    Text(text, Modifier.semantics { heading() }, style = t.headlineLarge, color = c.secondary)
    if (sub != null) Text(sub, style = t.bodyMedium, color = c.onSurfaceVariant)
}

/** Fills from the right, as Arabic reads. */
@Composable
fun Bar(share: Float, modifier: Modifier = Modifier, color: Color = c.tertiary) {
    val s by animateFloatAsState(share.coerceIn(0f, 1f), tween(700), label = "bar")
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.surfaceContainerHighest)) { Box(Modifier.fillMaxWidth(s).fillMaxHeight().clip(CircleShape).background(color)) }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) c.secondaryContainer else c.surfaceContainerHigh).border(1.dp, if (on) c.tertiary else c.outline.copy(alpha = .45f), CircleShape).selectable(on, enabled, role = Role.Checkbox, onClick = LocalDraft.current.touching(onClick)).padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val ink = if (!enabled) c.onSurfaceVariant else if (on) c.onSecondaryContainer else c.onSurface
        if (on || icon != null) Icon(if (on) Icons.Check else icon!!, null, Modifier.size(18.dp), tint = ink)
        Text(text, style = t.titleSmall, color = ink)
    }

/** A number that goes up and down by steps. */
@Composable
fun Stepper(label: String, value: Int, shown: String, range: IntRange, step: Int, tag: String, onChange: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        val draft = LocalDraft.current; val onChange: (Int) -> Unit = { draft?.touched = true; onChange(it) }
        Text(label, Modifier.weight(1f), style = t.bodyLarge)
        // the sign of the last button, and not the air around it, ends where the card's words end
        Row(Modifier.offset(x = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onChange((value - step).coerceAtLeast(range.first)) }, Modifier.testTag("${tag}_less"), enabled = value > range.first) { Icon(Icons.Minus, "$label: أقل", Modifier.size(20.dp)) }
            Text(shown, Modifier.widthIn(min = 72.dp), style = t.titleMedium, textAlign = TextAlign.Center)
            IconButton({ onChange((value + step).coerceAtMost(range.last)) }, Modifier.testTag("${tag}_more"), enabled = value < range.last) { Icon(Icons.Plus, "$label: أكثر", Modifier.size(20.dp)) }
        }
    }

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier, number: Boolean = false, lines: Int = 1) =
    OutlinedTextField(value, LocalDraft.current.let { d -> { s: String -> if (s != value) d?.touched = true; onChange(s) } }, modifier.fillMaxWidth().testTag(tag), label = { Text(label, style = LocalTextStyle.current) }, singleLine = lines == 1, minLines = lines, textStyle = t.bodyLarge, shape = MaterialTheme.shapes.medium,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.tertiary, focusedLabelColor = c.tertiary, cursorColor = c.tertiary, unfocusedBorderColor = c.outline))

/** As [Field], for one that other things write in too: the mark stays after the last letter. */
@Composable
fun Field(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, label: String, tag: String, modifier: Modifier = Modifier) =
    OutlinedTextField(value, LocalDraft.current.let { d -> { v: TextFieldValue -> if (v.text != value.text) d?.touched = true; onChange(v) } }, modifier.fillMaxWidth().testTag(tag), label = { Text(label, style = LocalTextStyle.current) }, singleLine = true, textStyle = t.bodyLarge, shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.tertiary, focusedLabelColor = c.tertiary, cursorColor = c.tertiary, unfocusedBorderColor = c.outline))

/** Names to press instead of writing them to the end. */
@Composable
fun Suggest(names: List<String>, modifier: Modifier = Modifier, onPick: (String) -> Unit) { if (names.isNotEmpty()) Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("suggest"), Arrangement.spacedBy(8.dp)) {
    names.forEach { n -> Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(c.primaryContainer).clickable(role = Role.Button, onClickLabel = "اكتبها") { onPick(n) }.padding(18.dp, 8.dp).testTag("suggest_$n"), Alignment.Center) { Text(n, style = t.titleSmall, color = c.onPrimaryContainer, maxLines = 1) } }
} }
/** A note about a spend, with the names he used before. */
@Composable
fun NoteField(value: String, onChange: (String) -> Unit, label: String, tag: String, names: List<String>) {
    var v by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }; val shown = if (v.text == value) v else TextFieldValue(value, TextRange(value.length)); var typing by remember { mutableStateOf(false) }
    Field(shown, { if (it.text != value) typing = true; v = it; onChange(it.text) }, label, tag)
    if (typing) Suggest(remember(value, names) { com.imjeex.masar.logic.QuickAdd.suggest(value, names) }) { n -> v = TextFieldValue(n, TextRange(n.length)); typing = false; onChange(n) }
}

/** The day and the hour of something that is over. */
@Composable
fun WhenRows(at: Long, now: Long, tag: String, onPick: (Long) -> Unit) {
    val draft = LocalDraft.current; var day by remember { mutableStateOf(false) }; val d = Days.of(at, 0); val minute = com.imjeex.masar.logic.Clock.minuteOfDay(at)
    Column {
        SettingRow(Icons.CalendarDays, "التاريخ", null, Days.full(d, now), Modifier.testTag("${tag}_day")) { day = true }
        TimeRow("الوقت", null, minute, "${tag}_time", Icons.Clock) { if (it != minute) onPick(com.imjeex.masar.data.eventMs(d, it)) }
        if (at > now) Text("هالوقت ما جا للحين.", Modifier.testTag("${tag}_ahead"), style = t.bodySmall, color = c.error)
    }
    if (day) DayDialog(d, { day = false }, last = Days.of(now, 0)) { if (it != d) { draft?.touched = true; onPick(com.imjeex.masar.data.eventMs(it, minute)) } }
}

/** Reads ٣٥٠٠, 3,500 and 3500 the same way. */
fun digits(s: String): String = s.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); in '۰'..'۹' -> '0' + (it - '۰'); else -> it } }.filter { it in '0'..'9' }.joinToString("").take(9)

/** What he has put into a sheet and not kept yet. The fields in it say when they are [touched]; its main button is what would keep it: [keeps] when there is one, [save] while it can be pressed, [end]: how far down it reaches, and [view]: how far down the sheet is seen. */
class Draft { var end by mutableFloatStateOf(0f); var view by mutableFloatStateOf(0f); var touched by mutableStateOf(false); var name by mutableStateOf(""); var save: (() -> Unit)? = null; var keeps by mutableStateOf(false); var ready by mutableStateOf(false); var asking by mutableStateOf(false) }
val LocalDraft = staticCompositionLocalOf<Draft?> { null }
fun Draft?.touching(f: () -> Unit): () -> Unit = if (this == null) f else ({ touched = true; f() })
/** For what is kept at once, inside a sheet that keeps the rest later. */
@Composable fun KeptAtOnce(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDraft provides null, content = content)

/** [guard]: what was put in and not kept is asked about before the sheet goes. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Sheet(onDismiss: () -> Unit, tag: String, title: String, scroll: Boolean = true, guard: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val draft = rememberSaveable(saver = Saver<Draft, Boolean>({ it.touched }, { Draft().apply { touched = it } })) { Draft() }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true) { to -> if (guard && to == SheetValue.Hidden && draft.touched && draft.keeps) { draft.asking = true; false } else true }, containerColor = c.background, contentColor = c.onSurface) {
        // a sheet is a window of its own: it has to be told the direction again
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDraft provides draft) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                Box(Modifier.weight(1f, false).onGloballyPositioned { draft.view = it.boundsInWindow(clipBounds = false).bottom }) {
                    Column(Modifier.fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 20.dp).padding(bottom = 24.dp).testTag(tag), Arrangement.spacedBy(GAP)) {
                        Text(title, Modifier.semantics { heading() }, style = t.headlineSmall, color = c.secondary); content()
                    }
                }
                // while he types, what keeps it stands over the keys, however long the sheet is
                if (WindowInsets.isImeVisible && draft.keeps && draft.end > draft.view + 1) CompositionLocalProvider(LocalDraft provides null) { MainButton(draft.name, Modifier.fillMaxWidth().padding(20.dp, 8.dp).testTag("foot_save"), enabled = draft.ready) { draft.save?.invoke() } }
            }
            if (draft.asking) { val save = draft.save; AlertDialog({ draft.asking = false }, containerColor = c.surfaceContainer,
                title = { Text("ما انحفظ للحين", style = t.titleLarge, color = c.secondary) }, text = { Text(if (save == null) "باقي شي ناقص عشان ينحفظ. لو طلعت الحين يروح اللي سويته." else "لو طلعت الحين يروح اللي سويته.", style = t.bodyLarge, color = c.onSurface) },
                confirmButton = { TextButton({ draft.asking = false; save?.invoke() }, Modifier.testTag("draft_save")) { Text(if (save == null) "أكمّله" else draft.name, style = t.labelLarge, color = c.tertiary) } },
                dismissButton = { TextButton({ draft.asking = false; onDismiss() }, Modifier.testTag("draft_drop")) { Text("اطلع بدون حفظ", style = t.labelLarge, color = c.error) } }) }
        }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, onDismiss: () -> Unit, no: String = "إلغاء", loses: Boolean = true, onYes: () -> Unit) = AlertDialog(onDismiss, containerColor = c.surfaceContainer,
    confirmButton = { TextButton({ onDismiss(); onYes() }, Modifier.testTag("yes")) { Text(yes, style = t.labelLarge, color = if (loses) c.error else c.tertiary) } }, dismissButton = { TextButton(onDismiss) { Text(no, style = t.labelLarge, color = c.onSurface) } },
    title = { Text(title, style = t.titleLarge, color = c.secondary) }, text = { Text(text, style = t.bodyLarge, color = c.onSurface) })

/** Picks a time of day. [value] in minutes after midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, value: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val app = LocalContext.current.app; val h24 = Days.h24; val typed = remember { intArrayOf(value) }
    // the hour he has typed stays when he changes how hours are said
    val s = key(h24) { rememberTimePickerState(typed[0] / 60, typed[0] % 60, is24Hour = h24) }; val at = s.hour * 60 + s.minute; SideEffect { typed[0] = at }
    AlertDialog(onDismiss, modifier = Modifier.padding(horizontal = 12.dp), containerColor = c.surfaceContainer, title = { Text(title, style = t.titleLarge, color = c.secondary) },
        confirmButton = { TextButton({ onPick(s.hour * 60 + s.minute); onDismiss() }, Modifier.testTag("time_ok")) { Text("احفظ", style = t.labelLarge, color = c.tertiary) } },
        dismissButton = { TextButton(onDismiss) { Text("إلغاء", style = t.labelLarge, color = c.onSurface) } },
        text = { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            // hours stand to the left of minutes in Arabic too
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { key(h24) { TimeInput(s) } }
            KeptAtOnce { ClockChoice(app) }
        } })
}

/** Twelve hours or twenty-four, for the whole app. */
@Composable
fun ClockChoice(app: com.imjeex.masar.App) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(false to "12 ساعة", true to "24 ساعة").forEach { (on, name) -> Chip(name, Days.h24 == on, Modifier.testTag(if (on) "clock_24" else "clock_12")) { app.write { prefs { it.copy(h24 = on) } } } } }

@Composable
fun TimeRow(label: String, sub: String?, value: Int, tag: String, icon: ImageVector? = null, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val draft = LocalDraft.current; SettingRow(icon, label, sub, Days.clock(value), Modifier.testTag(tag)) { open = true }
    if (open) TimeDialog(label, value, { open = false }) { draft?.touched = true; onPick(it) }
}

@Composable
fun SettingRow(icon: ImageVector?, label: String, sub: String?, value: String?, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(22.dp), tint = c.tertiary)
        Column(Modifier.weight(1f)) { Text(label, style = t.titleMedium); if (sub != null) Text(sub, style = t.bodySmall, color = c.onSurfaceVariant) }
        if (value != null) Text(value, style = t.titleSmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.ChevronLeft, null, Modifier.offset(x = 6.dp).size(18.dp), tint = c.outline)
    }
