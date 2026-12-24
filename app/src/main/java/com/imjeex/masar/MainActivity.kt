package com.imjeex.masar

import android.content.Context
import android.content.res.Configuration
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
import com.imjeex.masar.data.All
import com.imjeex.masar.data.candles
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Light
import com.imjeex.masar.ui.*
import kotlinx.coroutines.launch
import java.util.Locale

enum class Tab(val title: String, val icon: () -> ImageVector) { TODAY("اليوم", { Icons.House }), HABITS("العادات", { Icons.ListChecks }), LEARN("التعلّم", { Icons.Flame }), ME("أنا", { Icons.User }) }

class MainActivity : ComponentActivity() {
    /** Arabic with the digits 0 to 9 everywhere, whatever the phone's own language is. */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar-SA-u-nu-latn")) }))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            val all by app.all.collectAsState(); val now by nowMs()
            val light = remember(now / 60_000) { Light.at(now) }
            val night = when (all.prefs.look) { 1 -> false; 2 -> true; else -> light.night > .65f }
            MasarTheme(night) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
        val say: (String, String?, () -> Unit) -> Unit = { text, action, f -> scope.launch { bar.currentSnackbarData?.dismiss(); if (bar.showSnackbar(text, action, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) f() } }
        BackHandler(tab != Tab.TODAY) { tab = Tab.TODAY }
        var covered by remember { mutableStateOf(false) }     // the page has gone over the village
        Bars(if (tab == Tab.TODAY && !covered) !m.light.darkSky else !night, !night)
        // a session that ended while the app was away, or on another tab
        val run = all.prefs.run
        LaunchedEffect(run, m.now) { if (run != null && run.pausedLeft == null) { val wait = run.endAt - com.imjeex.masar.logic.Clock.now(); if (wait > 0) kotlinx.coroutines.delay(wait); app.finishIfDue() } }
        // a new candle is told, wherever he is
        val lit = all.candles(m.today); var known by rememberSaveable { mutableIntStateOf(lit) }; var knownDay by rememberSaveable { mutableLongStateOf(m.today) }
        LaunchedEffect(lit, m.today) { if (m.today == knownDay && lit > known) { feel.performHapticFeedback(HapticFeedbackType.Confirm); say(if (lit == all.prefs.candleGoal) "كملت شموع اليوم: ${candles(lit)}" else "ضاءت شمعة جديدة", null) {} }; known = lit; knownDay = m.today }
        Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0), snackbarHost = { SnackbarHost(bar) { Snackbar(it, shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, actionColor = MaterialTheme.colorScheme.inversePrimary) } },
            bottomBar = { Tabs(tab) { tab = it } }) { p ->
            AnimatedContent(tab, Modifier.padding(p), transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "tab") {
                when (it) {
                    Tab.TODAY -> Today(all, m, app, { tab = Tab.HABITS }, { tab = Tab.LEARN }, { tab = Tab.ME }) { covered = it }
                    Tab.HABITS -> HabitsScreen(all, m, app, say)
                    Tab.LEARN -> LearnScreen(all, m, app)
                    Tab.ME -> MeScreen(all, app, say)
                }
            }
        }
    }

    @Composable
    private fun Tabs(now: Tab, onPick: (Tab) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp, 6.dp)) {
            Tab.entries.forEach { x ->
                val on = x == now; val ink = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.Tab) { onPick(x) }.padding(vertical = 4.dp).testTag("tab_${x.name}"), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent).padding(18.dp, 4.dp)) { Icon(x.icon(), null, Modifier.size(22.dp), tint = if (on) MaterialTheme.colorScheme.onPrimary else ink) }
                    Text(x.title, Modifier.padding(top = 2.dp), style = if (on) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall, color = ink)
                }
            }
        }
    }
}
