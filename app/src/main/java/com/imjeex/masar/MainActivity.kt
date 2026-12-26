package com.imjeex.masar

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.imjeex.masar.data.All
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Light
import com.imjeex.masar.ui.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

enum class Tab(val title: String, val icon: () -> ImageVector) { TODAY("اليوم", { Icons.House }), BOOKS("كتبي", { Icons.BookOpen }), LEARN("التعلّم", { Icons.Flame }), MONEY("الميزانية", { Icons.Wallet }), ME("أنا", { Icons.User }) }

class MainActivity : ComponentActivity() {
    /** Arabic with the digits 0 to 9 everywhere, whatever the phone's own language is. */
    override fun attachBaseContext(base: Context) {
        val ar = Locale.forLanguageTag("ar-SA-u-nu-latn"); Locale.setDefault(ar)
        super.attachBaseContext(base.createConfigurationContext(Configuration().apply { fontScale = 0f; setLocale(ar) }))
    }

    /** The page a notification asks for. */
    private var wanted by mutableStateOf<String?>(null)
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); wanted = intent.getStringExtra("tab"); arrive(intent) }

    /** Books that another app opened with this one, or shared to it. */
    private var arrived by mutableStateOf<List<Uri>>(emptyList())
    private fun arrive(i: Intent) {
        @Suppress("DEPRECATION")
        when (i.action) {
            Intent.ACTION_VIEW -> arrived = listOfNotNull(i.data)
            Intent.ACTION_SEND -> arrived = listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> arrived = i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
    }

    override fun onResume() { super.onResume(); app.seen = true; app.back(); getSystemService(NotificationManager::class.java).cancel(1) }
    override fun onPause() { app.seen = false; super.onPause() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); if (savedInstanceState == null) { wanted = intent.getStringExtra("tab"); if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) arrive(intent) }     // coming back from the list of open apps repeats the old one
        app.scope.launch { app.rearm() }; app.takeTexts()
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            val all by app.all.collectAsState(); val now by nowMs()
            val light = remember(now / 60_000, all.prefs.scene) { Light.view(all.prefs.scene, now) }
            val night = when (all.prefs.look) { 1 -> false; 2 -> true; else -> light.night > .65f }
            MasarTheme(night, if (light.rain > 0) 5 else all.prefs.scene) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalLive provides rememberLiveClock(), LocalCovered provides all.prefs.hide) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (all.ready) Crossfade(all.prefs.onboarded, animationSpec = tween(600), label = "first") { if (it) Main(all, Moment(now, Days.of(now, all.prefs.dayStart), light), night) else { Bars(!light.darkSky, !night); Welcome(app, light) } }
                }
            } }
        }
    }

    /** Dark or light letters in the phone's own bars. */
    @Composable
    private fun Bars(darkTop: Boolean, darkBottom: Boolean) = SideEffect { WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = darkTop; isAppearanceLightNavigationBars = darkBottom } }

    @Composable
    private fun Main(all: All, m: Moment, night: Boolean) {
        var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }; val bar = remember { SnackbarHostState() }; val scope = rememberCoroutineScope(); val feel = LocalHapticFeedback.current
        val say: (String, String?, () -> Unit) -> Unit = { text, action, f -> scope.launch { bar.currentSnackbarData?.dismiss(); if (bar.showSnackbar(text, action, duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long) == SnackbarResult.ActionPerformed) f() } }
        val wish = rememberSaveable { mutableStateOf("") }; val length = rememberSaveable(all.prefs.sessionMinutes) { mutableIntStateOf(0) }     // what he chose to learn outlives the tab
        val page = rememberSaveable { mutableStateOf("home") }     // where he is in the money part
        val mine = rememberSaveable { mutableStateOf("home") }     // and in his own
        var fromToday by rememberSaveable { mutableStateOf(false) }     // a page of his own that he opened from the first one leads back there
        var left by rememberSaveable { mutableStateOf(false) }     // and is not to be found open afterwards
        LaunchedEffect(wanted) { if (wanted == Tab.MONEY.name) { tab = Tab.MONEY; page.value = "bills" }; if (wanted == "WEEK") { tab = Tab.ME; mine.value = "week"; fromToday = false; left = false }; wanted = null }
        val books = rememberSaveable(saver = Nav.Saver) { Nav() }; books.pages = all.read.asPages; val reading = tab == Tab.BOOKS && books.reading     // an open book has the whole screen, and says itself how the phone's bars look
        BackHandler(tab != Tab.TODAY) { tab = Tab.TODAY }
        LaunchedEffect(arrived) { val l = arrived; if (l.isNotEmpty()) { arrived = emptyList(); tab = Tab.BOOKS; books.home(); app.bringIn(l, tell = { say(it, null) {} }) { books.home(); books.go(Screen.BookPage(it.id)) } } }
        var covered by remember { mutableStateOf(false) }     // the page has gone over the village
        if (!reading) Bars(if (tab == Tab.TODAY && !covered) !m.light.darkSky else !night, !night)
        // a session that ended while the app was away, or on another tab
        val run = all.prefs.run
        LaunchedEffect(run, m.now) { if (run != null && run.pausedLeft == null) { val wait = run.endAt - com.imjeex.masar.logic.Clock.now(); if (wait > 0) kotlinx.coroutines.delay(wait); app.finishIfDue() } }
        LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { app.candleLit.collect { x ->
            feel.performHapticFeedback(HapticFeedbackType.Confirm); kotlinx.coroutines.withTimeoutOrNull(2000) { app.all.first { it.prefs.run == null && x in it.sessions } }; val a = app.all.value; val here = Days.of(com.imjeex.masar.logic.Clock.now(), a.prefs.dayStart); val lit = a.times(here)
            say(if (x.day < here) "ضوّيت شمعة ${x.field}، وانحسبت ليوم ${Days.weekday(x.day)}" else if (a.learning.isNotEmpty() && a.learning.all { it.name in lit }) "خلصت كل تعلّمك اليوم" else "ضوّيت شمعة ${x.field}", null) {}
        } } }
        val message: @Composable (Modifier) -> Unit = { m -> SnackbarHost(bar, m.padding(horizontal = 4.dp).testTag("message").swipeAway { bar.currentSnackbarData?.dismiss() }) { Snackbar(it, shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, actionColor = MaterialTheme.colorScheme.inversePrimary) } }
        Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0), snackbarHost = { if (!reading) message(Modifier) },
            bottomBar = { if (!reading) Tabs(tab) { if (it == Tab.BOOKS && tab == it) books.home(); if (it == Tab.MONEY && tab == it) page.value = "home"; if (it == Tab.ME && tab == it) mine.value = "home"; if (left || fromToday) { mine.value = "home"; left = false }; fromToday = false; tab = it } }) { p ->
            AnimatedContent(tab, Modifier.padding(p).consumeWindowInsets(p).then(if (reading) Modifier else Modifier.imePadding()), transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "tab") {
                when (it) {
                    Tab.TODAY -> Today(all, m, app, say, { mine.value = "habits"; fromToday = true; left = false; tab = Tab.ME }, { tab = Tab.LEARN }, { p -> mine.value = p; fromToday = true; left = false; tab = Tab.ME }, { page.value = "home"; tab = Tab.MONEY }, { b -> books.home(); if (b != null) books.go(Screen.BookPage(b.id)); tab = Tab.BOOKS }) { covered = it }
                    Tab.BOOKS -> BooksTab(all, m, app, books, say)
                    Tab.LEARN -> LearnScreen(all, m, app, wish, length, say)
                    Tab.MONEY -> MoneyScreen(all, m, app, page, say)
                    Tab.ME -> MeScreen(all, m, app, mine, say) { if (fromToday) { fromToday = false; left = true; tab = Tab.TODAY } else mine.value = "home" }
                }
            }
        }
        // over a book it stands under the bar on top: the reader's buttons and the finger that turns pages are below
        if (reading) message(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 60.dp))
        Celebration(all, app)
    }

    @Composable
    private fun Tabs(now: Tab, onPick: (Tab) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp, 6.dp)) {
            Tab.entries.forEach { x ->
                val on = x == now; val ink = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.Tab) { onPick(x) }.padding(vertical = 4.dp).testTag("tab_${x.name}"), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent).padding(16.dp, 4.dp)) { Icon(x.icon(), null, Modifier.size(22.dp), tint = if (on) MaterialTheme.colorScheme.onPrimary else ink) }
                    Text(x.title, Modifier.padding(top = 2.dp), style = if (on) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall, color = ink)
                }
            }
        }
    }
}
