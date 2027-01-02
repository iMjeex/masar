package com.imjeex.masar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.settle
import com.imjeex.masar.data.*
import com.imjeex.masar.scene.Light

private val learnIdeas = listOf("الدبلوم", "إكسل", "تحليل البيانات", "إنجليزي", "محاسبة")
private val listState = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() })

/** The first opening: four short steps, and nothing is filled in on his behalf. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Welcome(app: App, light: Light) {
    var step by rememberSaveable { mutableIntStateOf(0) }; var name by rememberSaveable { mutableStateOf("") }; var wake by rememberSaveable { mutableIntStateOf(7 * 60) }; var start by rememberSaveable { mutableIntStateOf(0) }
    val picked = rememberSaveable(saver = listState) { mutableStateListOf() }; val fields = rememberSaveable(saver = listState) { mutableStateListOf() }; var own by rememberSaveable { mutableStateOf("") }; var ownField by rememberSaveable { mutableStateOf("") }
    var length by rememberSaveable { mutableIntStateOf(25) }; var saving by remember { mutableStateOf(false) }
    BackHandler(step > 0) { step-- }; val turn = updateTransition(step, "step")
    fun finish() {
        if (saving) return; saving = true
        app.write {
            val day = today(); val names = (picked + own.trim()).filter { it.isNotEmpty() }.distinct()
            if (dao.habitList().isEmpty()) dao.putHabits(names.mapIndexed { i, n -> Habit(i + 1L, n, suggestions.toMap()[n] ?: "target", i, day) })
            prefs { Prefs(true, name.trim(), wake, start, length, (fields + ownField.trim()).filter { it.isNotEmpty() }.distinct(), ver = 11, medals = emptySet(), h24 = it.h24, kinds = it.kinds, trial = it.trial) }; settle()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).testTag("welcome")) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(); val room = maxHeight / LocalDensity.current.fontScale
        // on a small phone or with large letters the view is low, and then gives its place to the words
        val h by androidx.compose.animation.core.animateDpAsState(if (room >= 700.dp) maxWidth * .75f + top + 10.dp else if (step < 2) maxHeight * .26f + top else top + 26.dp, label = "view"); val short = room < 560.dp || WindowInsets.isImeVisible
        Column(Modifier.fillMaxSize().imePadding()) {
            // with the keyboard open the words matter more than the view
            Box(Modifier.fillMaxWidth().height(if (short) top else h)) { if (!short) VillageScene(light, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f).offset(y = if (short) 0.dp else (-26).dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.background)) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp).semantics { contentDescription = "الخطوة ${step + 1} من 4" }, Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { repeat(4) { Box(Modifier.height(6.dp).width(if (it == step) 26.dp else 6.dp).clip(CircleShape).background(if (it <= step) c.tertiary else c.outline.copy(alpha = .75f))) } }
                turn.AnimatedContent(Modifier.weight(1f), transitionSpec = { val d = if (targetState > initialState) -1 else 1; (fadeIn() + slideInHorizontally { it / 6 * d }) togetherWith (fadeOut() + slideOutHorizontally { -it / 6 * d }) }) { s ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 14.dp), Arrangement.spacedBy(12.dp)) {
                        @Composable fun head(a: String, b: String) { Text(a, style = t.headlineMedium, color = c.secondary); Text(b, style = t.bodyLarge, color = c.onSurfaceVariant) }
                        when (s) {
                            0 -> { head("حيّاك في مسار", "قرية صغيرة تكبر معك: عاداتك تزهر في مدرجاتها، وتعلّمك يضوي شموعها."); Field(name, { name = it.cut(24) }, "الاسم", "w_name") }
                            1 -> { head("بداية يومك", "التحية تمشي على صحوتك، والعادات تتجدد مع بداية يومك."); Card(Modifier.fillMaxWidth()) { TimeRow("وقت صحوتك", null, wake, "w_wake", Icons.Sunrise) { wake = it }; TimeRow("بداية يومك الجديد", "قبلها ينحسب على اليوم اللي قبله", start, "w_start", Icons.Clock) { start = it } } }
                            2 -> { head("العادات اللي تهمك", "اختر اللي تقدر عليه كل يوم. تقدر تغيّرها بعدين.")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { suggestions.forEach { (n, i) -> Chip(n, n in picked, Modifier.testTag("w_habit_$n"), habitIcon(i)) { if (!picked.remove(n)) picked.add(n) } } }
                                Field(own, { own = it.cut(40) }, "أو اكتب عادتك", "w_own") }
                            else -> { head("المجالات اللي تتعلمها", "كل مجال له شمعته، وتضوي لما تخلص جلستك فيه. وتقدر تضيف كورساتك بمدتها بعدين.")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { learnIdeas.forEach { n -> Chip(n, n in fields, Modifier.testTag("w_field_$n"), Icons.BookOpen) { if (!fields.remove(n)) fields.add(n) } } }
                                Field(ownField, { ownField = it.cut(30) }, "أو اكتب مجالك", "w_own_field")
                                Card(Modifier.fillMaxWidth()) { LearnGoals(Prefs(sessionMinutes = length)) { f -> length = f(Prefs(sessionMinutes = length)).sessionMinutes } } }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    if (step > 0) TextButton({ step-- }, Modifier.heightIn(min = 52.dp).testTag("w_back")) { Text("رجوع", style = t.labelLarge, color = c.onSurfaceVariant) }
                    MainButton(if (step == 3) "ندخل القرية" else "التالي", Modifier.weight(1f).testTag("w_next"), enabled = !saving) { if (turn.currentState == step) { if (step < 3) step++ else finish() } }     // a second tap while the page still turns is not a step
                }
            }
        }
    }
}
