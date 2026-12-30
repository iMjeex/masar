package com.imjeex.masar.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.imjeex.masar.Heard
import com.imjeex.masar.app
import kotlinx.coroutines.delay

/** What is left for him to allow, looked at again each time he comes back from the phone's settings. Null until it is known. */
@Composable
fun rememberHeard(): Pair<Boolean, Boolean>? {
    val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; var now by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
    LaunchedEffect(Unit) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { delay(300); now = Heard.allowed(ctx) to Heard.awake(ctx) } }
    return now
}

/** The steps that let a reminder be heard while the app is closed, each with the button that opens its place in the phone. */
@Composable
fun AlertsSheet(close: () -> Unit) = Sheet(close, "alerts_sheet", "التنبيه والتطبيق مغلق", guard = false) {
    val ctx = LocalContext.current; val seen = rememberHeard(); var waits by remember { mutableStateOf(false) }
    @Composable fun Step(name: String, about: String, done: Boolean?, button: String, tag: String, go: () -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(name, Modifier.weight(1f), style = t.titleMedium); if (done == true) { Text("مفعّل", Modifier.testTag("${tag}_done"), style = t.titleSmall, color = c.tertiary); Icon(Icons.CircleCheck, null, Modifier.size(20.dp), tint = c.tertiary) } }
        if (done != true) { Text(about, style = t.bodyMedium, color = c.onSurfaceVariant); QuietButton(button, Modifier.fillMaxWidth().testTag(tag), onClick = go) }
    }
    Text("جوالك يوقف التطبيقات المقفلة عشان يوفر البطارية، ومعها تنبيهاتها. هذي الخطوات تخلي مسار ينبهك بوقته.", style = t.bodyMedium, color = c.onSurfaceVariant)
    Step("السماح بالإشعارات", "بدونها ما يطلع لك أي تنبيه.", seen?.first, "افتح الإشعارات", "alert_allow") { Heard.allow(ctx) }
    Step("بدون توفير للبطارية", "يطلع لك سؤال من الجوال، اختر السماح.", seen?.second, "اسمح له", "alert_awake") { Heard.keepAwake(ctx) }
    if (seen != null && Heard.silent(ctx)) Step("صوت المواعيد", "إشعار المواعيد مكتوم من إعدادات جوالك.", null, "رجّع صوتها", "alert_sound") { Heard.unsilence(ctx) }
    if (seen != null && !Heard.full(ctx)) Step("المنبه والجوال مقفول", "بدونها يرن المنبه، بس ما تطلع شاشته على القفل.", null, "اسمح له", "alert_full") { Heard.letFull(ctx) }
    if (Heard.strict) Step("التشغيل بالخلفية في هونر", "ابحث عن مسار بالقائمة، وأطفئ «إدارة تلقائية»، وشغّل الثلاثة: التشغيل التلقائي، والتشغيل الثانوي، والتشغيل في الخلفية. ما أقدر أعرف من هنا إذا سويتها، فتأكد بنفسك.", null, "افتح القائمة", "alert_launch") { Heard.launch(ctx) }
    Step("جرّبها", if (waits) "سكّر التطبيق الحين. إذا وصلك التنبيه خلال دقيقة، فكل شي مضبوط." else "يوصلك تنبيه تجربة بعد دقيقة، وأنت مسكّر التطبيق.", null, if (waits) "عيد التجربة" else "أرسل تنبيه تجربة", "alert_try") { Heard.tryOut(ctx.app); waits = true }
}
