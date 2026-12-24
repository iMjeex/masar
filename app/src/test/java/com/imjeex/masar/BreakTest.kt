package com.imjeex.masar

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Art
import com.imjeex.masar.ui.Live
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.*
import java.util.TimeZone
import kotlin.random.Random

/** Tries to break the app. Soft checks: a test says everything that went wrong, not only the first thing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class BreakTest {
    @get:Rule val rule = createEmptyComposeRule()
    private var scene: ActivityScenario<MainActivity>? = null
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var now = 0L
    private val bad = mutableListOf<String>()

    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app) }
    @After fun after() { scene?.close(); app.db.close(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); if (bad.isNotEmpty()) throw AssertionError("SOFT:\n" + bad.joinToString("\n")) }

    private fun soft(what: String, ok: Boolean) { if (!ok) bad += what }
    private fun same(what: String, want: Any?, got: Any?) = soft("$what: wanted <$want> got <$got>", want == got)
    private fun note(s: String) { File("build/shots").mkdirs(); File("build/shots/break_notes.txt").appendText(s + "\n") }
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(Clock.zone).toInstant().toEpochMilli()
    private fun at(s: String) { now = ms(s) }
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()
    private val d get() = Days.of(now, app.all.value.prefs.dayStart)
    private fun start(habits: List<String> = listOf("أذكار", "قراءة", "مراجعة الدبلوم", "مشي", "تدريب إكسل"), p: Prefs = Prefs(true, "مجيد", 900, 900, 25, 4, listOf("إكسل", "الدبلوم", "إنجليزي")), show: Boolean = true) {
        val day = Days.of(now, p.dayStart)
        runBlocking { app.dao.putHabits(habits.mapIndexed { i, n -> Habit(i + 1L, n, "book", i, day - 20) }); app.dao.putSettings(p.rows()); app.all.first { it.ready && it.prefs == p && it.habits.size == habits.size } }
        if (show) { open(); see("greeting") }
    }
    private fun open() { scene = ActivityScenario.launch(MainActivity::class.java) }
    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, true)
    private fun see(tag: String) { rule.waitUntil(15_000) { nodes(tag).fetchSemanticsNodes().isNotEmpty() } }
    private fun has(tag: String) = nodes(tag).fetchSemanticsNodes().isNotEmpty()
    private fun gone(tag: String) { rule.waitUntil(15_000) { nodes(tag).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); nodes(tag).onFirst().performClick(); rule.waitForIdle() }
    private fun scroll(tag: String) { see(tag); runCatching { nodes(tag).onFirst().performScrollTo() }; rule.waitForIdle() }
    private fun tapDown(tag: String) { scroll(tag); nodes(tag).onFirst().performClick(); rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); nodes(tag).onFirst().performTextReplacement(s); rule.waitForIdle() }
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle(); captureScreenRoboImage("build/shots/b_$name.png") }
    private fun until(what: String, f: (All) -> Boolean) { try { rule.waitUntil(10_000) { f(app.all.value) } } catch (e: Throwable) { throw AssertionError("$what: ${app.all.value.toString().take(900)}", e) }; rule.waitForIdle() }
    /** Lets the store and the screen come to rest. */
    private fun settle() { runBlocking { app.write { }.join() }; repeat(3) { Thread.sleep(60); rule.waitForIdle() } }
    private fun words(tag: String): String { val l = mutableListOf<String>(); fun go(n: SemanticsNode) { n.config.getOrNull(SemanticsProperties.Text)?.forEach { l += it.text }; n.children.forEach { go(it) } }; see(tag); go(nodes(tag).fetchSemanticsNodes().first()); return l.joinToString(" | ") }
    private fun shown(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitText(text: String) = rule.waitUntil(10_000) { shown(text) }
    /** A quick finger: the second touch comes [gap] ms after the first, on the clock of the screen and on the real one. */
    private fun twice(tag: String, gap: Long = 90, times: Int = 2): Int {
        scroll(tag); var hit = 0; rule.mainClock.autoAdvance = false
        try { repeat(times) { runCatching { nodes(tag).onFirst().performClick() }.onSuccess { hit++ }; Thread.sleep(gap); rule.mainClock.advanceTimeBy(gap) } } finally { rule.mainClock.autoAdvance = true }
        settle(); return hit
    }
    /** Two touches that a stuttering phone hands over in one go, before it has drawn again. */
    private fun sameFrame(tag: String) { scroll(tag); val a = nodes(tag).fetchSemanticsNodes().first().config[SemanticsActions.OnClick].action!!; rule.runOnUiThread { a(); a() }; settle() }
    /** The app is left and opened again, so it looks at the clock. */
    private fun tick() { scene!!.moveToState(Lifecycle.State.CREATED); scene!!.moveToState(Lifecycle.State.RESUMED); settle() }
    private fun back(tag: String) { scene!!.onActivity { (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; gone(tag) }
    /** True if this call closed a session. */
    private suspend fun finished(): Boolean { val n = app.dao.sessionList().size; app.finishIfDue(); return app.dao.sessionList().size == n + 1 && app.prefsNow().run == null }
    private fun quiet() { rule.mainClock.advanceTimeBy(6_000); rule.waitForIdle() }

    // ================================================================== quick fingers
    @Test fun a1_habitTickedTwice() {
        at("2026-12-24T16:20:00"); start(); val p = app.all.value.points
        val hits = twice("habit_3"); note("habit double tap: $hits touches, done=${app.all.value.isDone(app.all.value.habits[2], d)}"); same("two touches cancel out", p, app.all.value.points)
        twice("habit_3", 60, 3); same("three touches leave it done", p + 10, app.all.value.points); same("rows", 1, app.all.value.done.size)
        twice("habit_3", 60, 9); same("nine more leave it undone", p, app.all.value.points)
        tap("tab_HABITS"); twice("day_1_2"); same("past day twice", 0, app.all.value.done.size)
        scroll("day_1_2"); tap("day_1_2"); settle(); same("past day once", setOf(Done(1, d - 2)), app.all.value.done)
        twice("mood_4".also { tap("tab_TODAY") }); note("a face touched twice: ${app.all.value.moods}"); app.moodLevel(d, 4); settle(); tapDown("mood_note"); type("mood_note", "سطر"); twice("mood_4"); rule.mainClock.advanceTimeBy(1000); settle(); same("a face with a line is not taken away", listOf(Mood(d, 4, "سطر")), app.all.value.moods)
    }
    @Test fun a2_startPauseStopTwice() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); val t = now
        twice("start"); until("runs") { it.prefs.run != null }; same("one run from the first touch", Run(t, "إكسل", 1500, t + 1_500_000), app.all.value.prefs.run)
        now += 100_000; app.startSession("غيره", 300); settle(); same("a second start is ignored", "إكسل", app.all.value.prefs.run?.field)
        twice("pause"); note("pause twice -> ${app.all.value.prefs.run}"); val r = app.all.value.prefs.run!!; soft("time lost or won by a double tap on pause: $r", r.left(now) == 1400)
        if (r.pausedLeft == null) app.pauseSession(); settle(); now += 50_000; sameFrame("resume"); same("resume twice in one frame", 1400, app.all.value.prefs.run?.left(now))
        now += 100_000; tapDown("stop"); twice("yes"); same("one session", 1, app.all.value.sessions.size); same("200 s", 200, app.all.value.sessions.firstOrNull()?.seconds); same("no run", null, app.all.value.prefs.run)
    }
    @Test fun a3_saveNewHabitTwiceQuick() {
        at("2026-12-24T16:20:00"); start(); tap("tab_HABITS"); tapDown("add_habit"); type("habit_name", "سباحة"); val h = twice("habit_save", 60); note("save new, 60 ms apart: $h touches landed, rows ${app.all.value.habits.count { it.name == "سباحة" }}"); same("one habit", 1, app.all.value.habits.count { it.name == "سباحة" })
        tapDown("add_habit"); type("habit_name", "رسم"); twice("habit_save", 16); same("one habit, 16 ms apart", 1, app.all.value.habits.count { it.name == "رسم" })
    }
    @Test fun a4_saveNewHabitTwiceInOneFrame() { at("2026-12-24T16:20:00"); start(); tap("tab_HABITS"); tapDown("add_habit"); type("habit_name", "سباحة"); sameFrame("habit_save"); same("one habit", 1, app.all.value.habits.count { it.name == "سباحة" }) }
    @Test fun a5_saveEditTwiceInOneFrame() { at("2026-12-24T16:20:00"); start(); tap("tab_HABITS"); tapDown("edit_2"); type("habit_name", "قراءة ليلية"); sameFrame("habit_save"); same("still five habits", listOf("أذكار", "قراءة ليلية", "مراجعة الدبلوم", "مشي", "تدريب إكسل"), app.all.value.habits.map { it.name }) }
    @Test fun a6_deleteAndUndoTwice() {
        at("2026-12-24T16:20:00"); start(); tap("habit_1"); settle(); val was = app.all.value; tap("tab_HABITS")
        tapDown("edit_1"); val h = twice("habit_remove"); note("remove double tap: $h touches"); same("four left", 4, app.all.value.habits.size); same("points stay", was.points, app.all.value.points)
        rule.mainClock.autoAdvance = false; repeat(2) { runCatching { rule.onNodeWithText("تراجع").performClick() }; Thread.sleep(80); rule.mainClock.advanceTimeBy(80) }; rule.mainClock.autoAdvance = true; settle(); same("all back as before", was, app.all.value)
        // two removed one after the other: the undo speaks of the last one
        tapDown("edit_1"); tapDown("habit_remove"); settle(); tapDown("edit_2"); tapDown("habit_remove"); settle(); note("two removed, on screen: undo buttons ${rule.onAllNodesWithText("تراجع").fetchSemanticsNodes().size}, أذكار named: ${shown("انحذفت أذكار")}, قراءة named: ${shown("انحذفت قراءة")}")
        rule.onNodeWithText("تراجع").performClick(); settle(); note("two removed, one undo -> ${app.all.value.habits.map { it.name }}"); same("the last one is back", listOf("قراءة", "مراجعة الدبلوم", "مشي", "تدريب إكسل"), app.all.value.habits.map { it.name })
        // the first is gone for good: the same name again begins from nothing
        quiet(); tapDown("add_habit"); type("habit_name", "أذكار"); tapDown("habit_save"); settle(); val n = app.all.value.habits.first { it.name == "أذكار" }; same("a removed one comes back with its days", 1, app.all.value.daysOf(n)); note("removed then added again: ${n}, days ${app.all.value.daysOf(n)}, all done ${app.all.value.done}")
    }
    @Test fun a7_welcomeNextTwice() {
        at("2026-12-24T16:20:00"); open(); see("welcome"); type("w_name", "مجيد"); twice("w_next", 90); shot("a7_after_double_next")
        soft("a double tap on next jumps over the step with the times (w_wake shown: ${has("w_wake")}, w_own shown: ${has("w_own")})", has("w_wake"))
        if (has("w_wake")) tap("w_next"); see("w_own"); tap("w_next"); see("w_own_field"); twice("w_next", 90); settle(); shot("a7_after_double_next_4")
        soft("a double tap on the fourth next passes the salary step and closes the set-up (onboarded: ${app.all.value.prefs.onboarded})", !app.all.value.prefs.onboarded)
    }
    @Test fun a8_steppersQuick() {
        at("2026-12-24T16:20:00"); start(); tap("tab_ME"); tapDown("set_learn"); see("goal_candles_more")
        for (gap in listOf(150L, 100L, 60L)) { runBlocking { app.write { prefs { it.copy(candleGoal = 4) } }.join() }; settle(); twice("goal_candles_more", gap, 5); note("goal +5 with $gap ms between: 4 -> ${app.all.value.prefs.candleGoal}"); same("goal +5 at $gap ms", 9, app.all.value.prefs.candleGoal) }
        runBlocking { app.write { prefs { it.copy(candleGoal = 4) } }.join() }; settle(); sameFrame("goal_candles_more"); note("goal +2 in one frame: 4 -> ${app.all.value.prefs.candleGoal}")
        // two different steppers, faster than the store answers
        runBlocking { app.write { prefs { it.copy(candleGoal = 4, sessionMinutes = 25) } }.join() }; settle()
        val a = nodes("goal_minutes_more").fetchSemanticsNodes().first().config[SemanticsActions.OnClick].action!!; val b = nodes("goal_candles_more").fetchSemanticsNodes().first().config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { a(); b() }; settle(); same("minutes and goal changed together", 30 to 5, app.all.value.prefs.let { it.sessionMinutes to it.candleGoal })
    }

    // ================================================================== odd text
    private val emoji = "😀"
    private fun lone(s: String) = s.indices.any { (s[it].isHighSurrogate() && (it + 1 >= s.length || !s[it + 1].isLowSurrogate())) || (s[it].isLowSurrogate() && (it == 0 || !s[it - 1].isHighSurrogate())) }
    private fun add(name: String) { tapDown("add_habit"); type("habit_name", name); tapDown("habit_save"); gone("habit_sheet"); settle() }
    @Test fun b1_oddHabitNames() {
        at("2026-12-24T16:20:00"); start(listOf("قراءة")); tap("tab_HABITS")
        tapDown("add_habit"); for (s in listOf("", "     ", "\n\n", "\t")) { type("habit_name", s); val off = nodes("habit_save").fetchSemanticsNodes().first().config.contains(SemanticsProperties.Disabled); soft("save is open for a blank name ${s.map { it.code }}", off) }
        type("habit_name", "\u200F\u200B"); note("a name of invisible signs can be saved: ${!nodes("habit_save").fetchSemanticsNodes().first().config.contains(SemanticsProperties.Disabled)}")
        type("habit_name", "ا".repeat(200)); tapDown("habit_save"); gone("habit_sheet"); settle(); same("200 letters are cut to 40", 40, app.all.value.habits.last().name.length)
        add("Read 20 pages of \"English\" <b>"); add("👨‍👩‍👧‍👦🏋🏽‍♂️🇸🇦"); add("قراءة"); note("same name twice: ${app.all.value.habits.count { it.name == "قراءة" }} habits"); add("سطر\nثاني\nثالث\nرابع"); note("line breaks kept as: ${app.all.value.habits.last().name.map { it.code }.filter { it < 32 }}")
        add("a".repeat(39) + emoji); val cut = app.all.value.habits.last().name; soft("an emoji at the 40th place is cut in half: ${cut.takeLast(2).map { it.code.toString(16) }}", !lone(cut))
        shot("b1_habits"); rule.onNodeWithTag("habits").performTouchInput { swipeUp() }; shot("b1_habits_down"); tap("tab_TODAY"); rule.onNodeWithTag("today").performTouchInput { swipeUp(startY = height * .8f, endY = height * .4f) }; shot("b1_today")
        val a = app.all.value; val file = runBlocking { app.backup() }.toByteArray(); runBlocking { app.restore(Backup.read(file.decodeToString())!!) }; settle(); same("names after a backup file", a.habits.map { it.name }, app.all.value.habits.map { it.name })
    }
    @Test fun b2_oddFieldsAndNoteAndName() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN")
        fun field(s: String) { tapDown("new_field"); type("field_name", s); tapDown("field_save"); gone("field_sheet"); settle() }
        field("إكسل"); field("  إكسل "); same("the same field is not taken twice", 3, app.all.value.prefs.fields.size)
        tapDown("new_field"); type("field_name", "   "); soft("blank field", nodes("field_save").fetchSemanticsNodes().first().config.contains(SemanticsProperties.Disabled)); type("field_name", "م".repeat(200)); tapDown("field_save"); gone("field_sheet"); settle(); same("cut to 30", 30, app.all.value.prefs.fields.last().length)
        field("Data \"analysis\" [1], 'x'"); field("🧮"); field("b".repeat(28) + emoji); same("seven fields", 7, app.all.value.prefs.fields.size); shot("b2_fields")
        val f = app.all.value.prefs.fields.last(); tapDown("start"); until("runs") { it.prefs.run != null }; same("runs with the last field", f, app.all.value.prefs.run?.field); shot("b2_going"); now += 1_500_000; runBlocking { app.finishIfDue() }; settle(); shot("b2_week"); quiet()
        tap("tab_TODAY"); tapDown("mood_1"); settle(); tapDown("mood_note"); type("mood_note", "ي".repeat(500)); rule.mainClock.advanceTimeBy(1000); settle(); same("a note of 500 is cut", 280, app.all.value.mood(d)?.note?.length)
        type("mood_note", "c".repeat(279) + emoji); rule.mainClock.advanceTimeBy(1000); settle(); soft("an emoji at the 280th place of the note is cut in half", !lone(app.all.value.mood(d)!!.note)); type("mood_note", "سطر\nوسطر $emoji"); rule.mainClock.advanceTimeBy(1000); settle(); same("note", "سطر\nوسطر $emoji", app.all.value.mood(d)?.note); shot("b2_note")
        tap("tab_ME"); tapDown("set_name"); type("name_field", "W".repeat(200)); tapDown("name_save"); settle(); same("name cut", 24, app.all.value.prefs.name.length); shot("b2_me"); tap("tab_TODAY"); shot("b2_name_today")
        tap("tab_ME"); tapDown("set_name"); type("name_field", "   "); tapDown("name_save"); settle(); same("blank name", "", app.all.value.prefs.name)
        val a = app.all.value; runBlocking { app.restore(Backup.read(app.backup().toByteArray().decodeToString())!!) }; settle(); same("everything after a backup file", a, app.all.value)
    }

    // ================================================================== none, many
    @Test fun c1_noHabits() {
        at("2026-12-24T16:20:00"); start(listOf("أ", "ب")); tap("habit_1"); settle(); tap("tab_HABITS"); for (i in 1..2) { tapDown("edit_$i"); tapDown("habit_remove"); settle() }; same("none left", 0, app.all.value.habits.size); same("points", 10, app.all.value.points); shot("c1_habits"); quiet(); tap("tab_TODAY"); shot("c1_today"); tap("to_habits"); see("add_habit"); tap("tab_ME"); shot("c1_me")
    }
    @Test fun c2_fortyHabits() {
        at("2026-12-24T16:20:00"); start((1..40).map { "عادة رقم $it" }); tapDown("habit_40"); until("last") { it.isDone(it.habits[39], d) }; shot("c2_today"); same("count", "1 من 40", words("to_habits")); (1..39).forEach { app.toggle(app.all.value.habits[it - 1], d) }; until("all") { it.doneOn(d) == 40 }; scroll("terraces"); same("terraces", "مدرجاتك أزهرت كلها", words("terraces")); shot("c2_all")
        tap("tab_HABITS"); tapDown("day_40_6"); until("a week ago") { Done(40, d - 6) in it.done }; shot("c2_habits")
        tapDown("add_habit"); shot("c2_sheet"); type("habit_name", "41"); tapDown("habit_save"); settle(); same("41", 41, app.all.value.habits.size)
        for (h in app.all.value.habits) app.hideHabit(h, true); until("all hidden") { it.habits.isEmpty() }; same("points kept", 410, app.all.value.points)
    }
    @Test fun c3_fieldsRemoved() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); tapDown("field_الدبلوم"); tapDown("start"); until("runs") { it.prefs.run?.field == "الدبلوم" }
        tap("tab_ME"); tapDown("set_learn"); see("learn_sheet"); for (f in listOf("الدبلوم", "إكسل", "إنجليزي")) { tapDown("drop_$f"); twice("yes"); settle() }; same("no field", emptyList<String>(), app.all.value.prefs.fields); shot("c3_sheet"); scene!!.onActivity { org.robolectric.shadows.ShadowDialog.getShownDialogs().filter { it.isShowing }.forEach { (it as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() } }; gone("learn_sheet")
        same("it runs on", "الدبلوم", app.all.value.prefs.run?.field); tap("tab_LEARN"); see("going"); shot("c3_going"); now += 1_500_000; runBlocking { assertTrue(finished()) }; settle(); same("its session is kept", listOf("الدبلوم" to 1500), app.all.value.sessions.map { it.field to it.seconds })
        see("first_field"); soft("no start without a field", !has("start")); shot("c3_none"); quiet(); tapDown("first_field"); type("field_name", "جديد"); tapDown("field_save"); settle(); tapDown("start"); until("new one runs") { it.prefs.run?.field == "جديد" }
    }
    @Test fun c4_goalLowestAndHighest() {
        at("2026-12-24T16:20:00"); start(); tap("tab_ME"); tapDown("set_learn"); repeat(6) { if (!nodes("goal_candles_less").fetchSemanticsNodes().first().config.contains(SemanticsProperties.Disabled)) tap("goal_candles_less"); settle() }; same("lowest", 1, app.all.value.prefs.candleGoal); shot("c4_low"); back("learn_sheet"); tap("tab_TODAY"); shot("c4_today_low")
        fun one() = runBlocking { app.startSession("إكسل", 300).join(); now += 300_000; assertTrue(finished()) }
        one(); settle(); tap("tab_LEARN"); same("one candle is the goal", "كملت هدفك: شمعة وحدة", words("lit"))
        runBlocking { app.write { prefs { it.copy(candleGoal = 11) } }.join() }; settle(); tap("tab_ME"); tapDown("set_learn"); tap("goal_candles_more"); settle(); same("highest", 12, app.all.value.prefs.candleGoal); soft("more is closed at 12", nodes("goal_candles_more").fetchSemanticsNodes().first().config.contains(SemanticsProperties.Disabled)); back("learn_sheet")
        repeat(14) { one() }; settle(); tick(); same("15 in one day", 15, app.all.value.candles(d)); tap("tab_LEARN"); same("text", "كملت هدفك: 15 شمعة", words("lit")); scroll("lit"); shot("c4_learn_15"); tap("tab_TODAY"); scroll("learn_go"); shot("c4_today_15")
        same("learned", "المجموع ساعة و 15 د", run { tap("tab_LEARN"); words("week_total") })
    }

    // ================================================================== time
    @Test fun d1_theDayTurnsOnTheScreen() {
        at("2026-12-24T14:59:59"); start(); val y = day("2026-12-23"); tap("habit_1"); until("counts for yesterday") { Done(1, y) in it.done }; tapDown("mood_4"); settle(); same("mood", y, app.all.value.moods.single().day)
        at("2026-12-24T15:00:00"); tick(); same("a new day is empty", "0 من 5", words("to_habits")); scroll("habit_1"); tap("habit_1"); until("both") { it.done == setOf(Done(1, y), Done(1, y + 1)) }; same("two days", 2, app.all.value.activeDays)
        at("2026-12-24T23:59:59"); tick(); same("before midnight", "1 من 5", words("to_habits")); at("2026-12-25T00:00:00"); tick(); same("midnight changes nothing", "1 من 5", words("to_habits")); soft("the date is the calendar's", words("today").contains("الجمعة 25 ديسمبر"))
        at("2026-12-25T14:59:59"); tick(); same("the last second", "1 من 5", words("to_habits")); at("2026-12-25T15:00:00"); tick(); same("next", "0 من 5", words("to_habits")); tap("tab_HABITS"); shot("d1_habits")
        // the screen is up to 15 seconds behind: what is ticked goes where the screen says
        at("2026-12-26T14:59:55"); tick(); at("2026-12-26T15:00:05"); tap("day_2_0"); settle(); note("ticked at 15:00:05 while the screen had not looked at the clock: ${app.all.value.done.filter { it.habitId == 2L }} (24 Dec = ${y + 1})")
    }
    @Test fun d2_yearEnd() {
        at("2026-12-31T23:50:00"); start(); val x = day("2026-12-31"); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; at("2027-01-01T00:15:00"); runBlocking { app.finishIfDue() }; settle(); same("over new year it is still the 31st", x, app.all.value.sessions.single().day)
        tick(); tap("tab_TODAY"); soft("first of January: ${words("today").take(80)}", words("today").contains("الجمعة 1 يناير")); shot("d2_newyear"); tap("habit_1"); settle(); at("2027-01-01T15:00:00"); tick(); tap("habit_1"); until("next year") { Done(1, x + 1) in it.done }; same("two days", 2, app.all.value.activeDays); same("week", listOf("إكسل" to 1500), app.all.value.week(x + 6)); same("a week later", emptyList<Any>(), app.all.value.week(x + 7))
        at("2027-01-31T15:00:00"); val j = Days.of(now, 900); at("2027-02-01T14:59:59"); same("month end", j, Days.of(now, 900)); at("2027-02-01T15:00:00"); same("month end +1", j + 1, Days.of(now, 900))
        // leap day
        at("2028-02-28T15:00:00"); same("28", day("2028-02-28"), Days.of(now, 900)); at("2028-02-29T14:59:59"); same("still 28", day("2028-02-28"), Days.of(now, 900)); at("2028-02-29T15:00:00"); same("29", day("2028-02-29"), Days.of(now, 900)); same("name", "الثلاثاء 29 فبراير", Days.date(now)); at("2028-03-01T10:00:00"); tick(); tap("habit_2"); until("29 Feb") { Done(2, day("2028-02-29")) in it.done }
    }
    @Test fun d3_dayStartAtTheEdges() {
        at("2026-12-24T00:00:00"); start(p = Prefs(true, "مجيد", 0, 0, 25, 4, listOf("إكسل"))); same("0:00 begins the day", day("2026-12-24"), d); tap("habit_1"); settle(); at("2026-12-24T23:59:59"); tick(); same("to its last second", "1 من 5", words("to_habits")); at("2026-12-25T00:00:00"); tick(); same("then a new one", "0 من 5", words("to_habits"))
        soft("greeting at waking: ${words("greeting")}", words("greeting").startsWith("صباح الخير"))
        val before = app.all.value; runBlocking { app.write { prefs { it.copy(dayStart = 1439, wake = 1439) } }.join() }; at("2026-12-25T12:00:00"); tick(); same("23:59: noon of the 25th is the 24th", day("2026-12-24"), d); same("what was done on the 24th shows", "1 من 5", words("to_habits")); same("nothing lost", before.done, app.all.value.done)
        at("2026-12-25T23:58:59"); tick(); same("still", day("2026-12-24"), d); at("2026-12-25T23:59:00"); tick(); same("turns at 23:59", "0 من 5", words("to_habits")); soft("good morning at waking", words("greeting").startsWith("صباح الخير")); at("2026-12-25T23:58:00"); tick(); soft("a minute before waking: ${words("greeting")}", words("greeting").startsWith("وقت راحتك"))
        tap("tab_ME"); shot("d3_me"); same("shown", true, words("set_start").contains("11:59 م"))
    }
    @Test fun d4_theClockIsMoved() {
        at("2026-12-24T16:20:00"); start(); tap("habit_1"); tap("habit_2"); settle(); val x = day("2026-12-24"); now -= 86_400_000; tick(); same("a day back shows that day", "0 من 5", words("to_habits")); tap("habit_1"); settle(); same("both kept", setOf(Done(1, x), Done(2, x), Done(1, x - 1)), app.all.value.done); tap("tab_HABITS"); tap("tab_TODAY")
        now += 366 * 86_400_000L; tick(); same("a year on", "0 من 5", words("to_habits")); same("the count waits", 2, app.all.value.activeDays); tap("tab_LEARN"); tap("tab_HABITS"); shot("d4_year"); tap("tab_TODAY"); now -= 365 * 86_400_000L; tick(); same("home again", "2 من 5", words("to_habits"))
    }
    @Test fun d5_theClockGoesBackDuringASession() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; now += 600_000; tick(); note("after 10 min: ${words("left")}"); now -= 86_400_000; tick(); note("the clock put back one day: ${words("left")}"); same("15 minutes are left", "15:00", words("left")); shot("d5_back")
        now += 900_000; tick(); runBlocking { app.finishIfDue() }; settle(); note("25 min of learning later: run=${app.all.value.prefs.run} sessions=${app.all.value.sessions}"); same("the session is over after its 25 minutes", 1, app.all.value.sessions.size)
        if (app.all.value.prefs.run != null) { app.stopSession(); settle(); same("ended by hand: what was learned is kept", 1500, app.all.value.sessions.firstOrNull()?.seconds) }
    }
    @Test fun d6_theClockGoesForwardDuringASession() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; now += 365 * 86_400_000L; tick(); runBlocking { app.finishIfDue() }; settle(); same("told on the day it ended", listOf(Session(ms("2026-12-24T16:20:00"), day("2026-12-24"), "إكسل", 1500, true)), app.all.value.sessions); same("free again", null, app.all.value.prefs.run); shot("d6")
    }
    @Test fun d7_anotherTimeZone() {
        at("2026-12-24T16:20:00"); start(); tap("habit_1"); settle(); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; now += 300_000; TimeZone.setDefault(TimeZone.getTimeZone("America/New_York")); tick(); same("the session does not feel it", 1200, app.all.value.prefs.run?.left(now)); same("8:25 in New York is the day before", day("2026-12-23"), d); tap("tab_TODAY"); same("today", "0 من 5", words("to_habits")); same("nothing lost", 1, app.all.value.done.size)
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati")); tick(); same("ahead", day("2026-12-24"), d); now += 1_200_000; runBlocking { app.finishIfDue() }; settle(); same("finished", 1, app.all.value.sessions.size)
        // clocks that jump: every day has one turn, at the hour chosen
        val z = ZoneId.of("America/New_York"); for (s in listOf(0, 120, 150, 180, 900, 1439)) { var last = Long.MIN_VALUE; var t = LocalDateTime.parse("2026-03-06T00:00").atZone(z).toInstant().toEpochMilli(); repeat(24 * 60 * 5) { val v = Days.of(t, s, z); if (last != Long.MIN_VALUE && v != last && v != last + 1) soft("start $s: from $last to $v at ${Instant.ofEpochMilli(t).atZone(z)}", false); last = v; t += 60_000 } }
        var last = Long.MIN_VALUE; var t = LocalDateTime.parse("2026-10-30T00:00").atZone(z).toInstant().toEpochMilli(); repeat(24 * 60 * 4) { val v = Days.of(t, 90, z); if (last != Long.MIN_VALUE && v < last) { note("autumn: day goes back at ${Instant.ofEpochMilli(t).atZone(z)}, for a day start of 1:30 (not in Saudi Arabia)") }; last = v; t += 60_000 }
    }

    // ================================================================== sessions
    private fun fresh(): App { val a = App(); ReflectionHelpers.callInstanceMethod<Any?>(a, "attachBaseContext", ReflectionHelpers.ClassParameter.from(Context::class.java, app.baseContext)); return a }
    private fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtTime }
    private fun notices() = shadowOf(app.getSystemService(NotificationManager::class.java)).size()
    @Test fun e1_killedDuringASession() {
        at("2026-12-24T16:20:00"); start(show = false); val t = now
        runBlocking {
            app.startSession("إكسل", 1500).join(); assertEquals(listOf(t + 1_500_000), alarms()); app.db.close()
            // a new process: another App on the same store
            now += 600_000; var b = fresh(); val r = b.prefsNow().run; same("it is still there", Run(t, "إكسل", 1500, t + 1_500_000), r); same("15 min left", 900, r?.left(now)); b.rearm(); same("the alarm is set again", listOf(t + 1_500_000), alarms()); b.pauseSession().join(); same("no alarm while paused", emptyList<Long>(), alarms()); b.db.close()
            now += 3 * 86_400_000L; b = fresh(); b.rearm(); same("paused, killed, three days", 900, b.prefsNow().run?.pausedLeft); same("no alarm", emptyList<Long>(), alarms()); b.resumeSession().join(); same("alarm", listOf(now + 900_000), alarms()); b.db.close()
            now += 900_000; b = fresh(); b.rearm(); b.rearm(); same("finished once by the receiver", 1, b.dao.sessionList().size); same("on the day it ended", Days.of(now, 900), b.dao.sessionList().single().day); same("told once", 1, notices()); same("no alarm after", emptyList<Long>(), alarms())
            // ended long ago: kept, without a notice
            app.getSystemService(NotificationManager::class.java).cancelAll(); b.startSession("إكسل", 300).join(); val e = now + 300_000; b.db.close(); now += 5 * 86_400_000L; b = fresh(); b.rearm(); same("two", 2, b.dao.sessionList().size); same("day of its end", Days.of(e, 900), b.dao.sessionList().last().day); same("no late notice", 0, notices()); b.db.close()
        }
    }
    @Test fun e2_endsOnAnotherTab() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; tap("tab_HABITS"); see("add_habit"); now += 1_500_000; rule.mainClock.advanceTimeBy(1_500_100); until("done") { it.prefs.run == null && it.sessions.size == 1 }
        rule.mainClock.autoAdvance = false; var said = false; repeat(40) { Thread.sleep(20); rule.mainClock.advanceTimeBy(50); said = said || shown("ضوّيت شمعة جديدة") }; rule.mainClock.autoAdvance = true; soft("he is told on the other tab", said); same("still on habits", true, has("add_habit")); same("no notice while the app is open", 0, notices())
    }
    @Test fun e3_endsWhileHeIsAskedToStop() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; now += 1_490_000; tick(); tapDown("stop"); see("yes"); shot("e3_ask"); now += 10_000; val y = nodes("yes").fetchSemanticsNodes().first().config[SemanticsActions.OnClick].action!!; rule.runOnUiThread { y() }; settle(); same("yes in the last instant is a candle", listOf(1500 to true), app.all.value.sessions.map { it.seconds to it.candle }); same("free", null, app.all.value.prefs.run)
    }
    @Test fun e4_pausedForThreeDays() {
        at("2026-12-24T16:20:00"); start(); val x = d; tap("tab_LEARN"); tapDown("start"); until("runs") { it.prefs.run != null }; now += 600_000; tick(); tapDown("pause"); until("paused") { it.prefs.run?.pausedLeft == 900 }; now += 3 * 86_400_000L; tick(); same("15 left", "15:00", words("left")); shot("e4_paused"); tapDown("resume"); until("on") { it.prefs.run?.pausedLeft == null }; same("left", 900, app.all.value.prefs.run?.left(now)); now += 899_000; runBlocking { same("not a second early", false, finished()); now += 1000; assertTrue(finished()) }; settle(); same("one session on the third day", listOf(Triple(x + 3, 1500, true)), app.all.value.sessions.map { Triple(it.day, it.seconds, it.candle) })
        // paused, and three days later ended by hand
        app.startSession("إكسل", 1500); settle(); val b = d; now += 600_000; app.pauseSession(); settle(); now += 3 * 86_400_000L; tick(); tapDown("stop"); tap("yes"); settle(); val s = app.all.value.sessions.last(); note("learned 10 min on day $b, paused, ended by hand 3 days later: counted on ${s.day} (${s.day - b} days later)"); same("10 minutes", 600, s.seconds); same("counted on the day it was learned", b, s.day)
    }
    @Test fun e5_underAMinute() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); for ((s, n) in listOf(0 to 0, 1 to 0, 59 to 0, 60 to 1, 61 to 2)) { app.startSession("إكسل", 1500); settle(); now += s * 1000L; tick(); tapDown("stop"); if (s == 59) { soft("he is told it does not count", shown("ما صار لها دقيقة")); shot("e5_short") }; tap("yes"); settle(); same("after $s s", n, app.all.value.sessions.size); now += 5000 }
        same("active day", 1, app.all.value.activeDays); same("no candle", 0, app.all.value.candles(d))
    }

    // ================================================================== backup
    private fun picker(tag: String, f: File) {
        while (true) { var more = false; scene!!.onActivity { more = shadowOf(it).nextStartedActivityForResult != null }; if (!more) break }
        tapDown(tag); scene!!.onActivity { val r = shadowOf(it).nextStartedActivityForResult; shadowOf(it).receiveResult(r.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(f))) }; settle()
    }
    @Test fun f1_savedAndRestoredThroughTheScreen() {
        at("2026-12-24T16:20:00"); start(p = Prefs(true, "مجيد \"م\"", 555, 900, 50, 7, listOf("إكسل", "أ,ب", "[x]"), 7500, 3000, 2)); val x = d
        runBlocking { app.dao.putDone((0..30L).flatMap { b -> (1..5L).map { Done(it, x - b) } }); app.dao.putSessions((1..40L).map { Session(now - it * 7_000_000, x - it, "إكسل", 1000 + it.toInt(), it % 3 == 0L) }); app.dao.putMoods((0..20L).map { Mood(x - it, (it % 5).toInt() + 1, "سطر $it\n\"$emoji\" \\ / \t") }) }
        until("filled") { it.done.size == 155 && it.sessions.size == 40 && it.moods.size == 21 }; app.hideHabit(app.all.value.habits[1], true); until("hidden") { it.habits.size == 4 }
        app.startSession("إكسل", 600); settle(); val a = app.all.value; tap("tab_ME"); val f = File.createTempFile("masar", ".json"); f.writeText("x".repeat(200_000)); picker("backup", f); waitText("انحفظت النسخة"); quiet(); val text = f.readText(); note("backup of 155 done, 40 sessions, 21 moods: ${text.length} letters"); soft("the file holds no running session", !text.contains("\"run\""))
        // another life in the app, with a session running
        runBlocking { app.db.replaceAll(BackupData(listOf(Habit(1, "غيره", "walk", 0, x), Habit(9, "تاسعة", "walk", 1, x)), listOf(Done(9, x)), listOf(Session(5, x, "z", 100, false)), listOf(Mood(x, 1, "غير")), Prefs(true, "آخر", fields = listOf("z")).rows())); app.startSession("z", 600).join() }; until("other") { it.prefs.run?.field == "z" }; same("alarm", 1, alarms().size)
        picker("restore", f); waitText("تسترجع هالنسخة؟"); shot("f1_ask"); twice("yes"); until("all as it was, without a session") { it == a.copy(prefs = a.prefs.copy(run = null)) }; same("its alarm is off", 0, alarms().size); shot("f1_back"); for (t in listOf("HABITS", "LEARN", "TODAY")) tap("tab_$t")
        runBlocking { same("a second backup is the same file", text, app.backup()) }
    }
    @Test fun f2_filesThatAreNotOurs() {
        at("2026-12-24T16:20:00"); start(); tap("habit_1"); settle(); app.startSession("إكسل", 600); settle(); val a = app.all.value; val good = runBlocking { app.backup() }; tap("tab_ME")
        val r = Random(1); val files = mapOf("empty" to ByteArray(0), "spaces" to "  \n".toByteArray(), "cut" to good.toByteArray().let { it.copyOf(it.size / 2) }, "another app" to """{"app":"iread","version":1,"habits":[],"done":[],"sessions":[],"moods":[],"settings":{}}""".toByteArray(), "bytes" to r.nextBytes(5000), "list" to "[1,2]".toByteArray(), "newer" to good.replace("\"version\": 1", "\"version\": 2").toByteArray(), "no moods" to """{"app":"masar","version":1,"habits":[],"done":[],"sessions":[],"settings":{}}""".toByteArray(), "words for numbers" to """{"app":"masar","version":1,"habits":[],"done":[["a","b"]],"sessions":[],"moods":[],"settings":{}}""".toByteArray(), "deep" to "[".repeat(200_000).toByteArray(), "huge, not ours" to ByteArray(60_000_000) { 'x'.code.toByte() })
        for ((n, b) in files) { val f = File.createTempFile("other", ".json"); f.writeBytes(b); val t = System.nanoTime(); picker("restore", f); val ok = runCatching { rule.waitUntil(20_000) { shown("هذا مو ملف نسخة من مسار") || shown("تسترجع هالنسخة؟") } }.isSuccess; note("file '$n': ${(System.nanoTime() - t) / 1_000_000} ms, answered $ok"); soft("$n: he is told", ok && shown("هذا مو ملف نسخة من مسار")); same("$n: nothing changed", a, app.all.value); f.delete(); quiet() }
        picker("restore", File("/nowhere/x.json")); waitText("هذا مو ملف نسخة من مسار"); quiet(); picker("backup", File("/nowhere/x.json")); waitText("ما قدرت أحفظ الملف")
    }
    @Test fun f3_aFileWithStrangeValues() {
        at("2026-12-24T16:20:00"); start(); val x = d
        val o = """{"app":"masar","version":1,"habits":[{"id":1,"name":"${"طويل ".repeat(1000)}","icon":"nope","position":0,"createdDay":0,"hidden":false},{"id":1,"name":"نفس الرقم","icon":"book","position":0,"createdDay":0,"hidden":false},{"id":-5,"name":"","icon":"","position":-9,"createdDay":99999999999,"hidden":false}],
            "done":[[1,$x],[1,$x],[77,$x],[1,9223372036854775807],[1,-9223372036854775808]],"sessions":[{"id":1,"day":$x,"field":"","seconds":0,"candle":true},{"id":2,"day":$x,"field":"س","seconds":0,"candle":false}],"moods":[{"day":$x,"level":99,"note":""}],
            "settings":{"onboarded":"false","name":"${"ن".repeat(3000)}","wake":"-4","dayStart":"99999","candleGoal":"0","sessionMinutes":"1000000","fields":"[\"a\",\"a\",\"\"]","salary":"-5","look":"9","run":"[1,\"x\",0,5,-1]","unknown":"1"}}"""
        val b = Backup.read(o); note("strange file read: ${b != null}"); if (b == null) return
        runBlocking { app.restore(b) }; settle(); note("strange: ${app.all.value.toString().replace(Regex("(طويل ){10,}"), "طويل…").replace(Regex("ن{10,}"), "ن…").take(1200)}"); same("prefs back to sane ones", listOf(420, 900, 4, 25, 0), app.all.value.prefs.let { listOf(it.wake, it.dayStart, it.candleGoal, it.sessionMinutes, it.look) })
        for (t in listOf("TODAY", "HABITS", "LEARN", "ME")) { tap("tab_$t"); shot("f3_$t") }
    }
    @Test fun f4_aHugeBackup() {
        at("2026-12-24T16:20:00"); start(); val x = d; val big = BackupData((1..200L).map { Habit(it, "عادة $it", "book", it.toInt(), 0) }, (1..200L).flatMap { h -> (0..999L).map { Done(h, x - it) } }, (0..20_000L).map { Session(it, x - it % 1000, "إكسل", 1500, true) }, (0..5000L).map { Mood(x - it, 3, "ملاحظة ".repeat(30)) }, Prefs(true).rows())
        val f = File.createTempFile("big", ".json"); f.writeText(Backup.write(big)); tap("tab_ME"); var t = System.nanoTime(); picker("restore", f); rule.waitUntil(60_000) { shown("تسترجع هالنسخة؟") || shown("هذا مو ملف") }; note("huge backup ${f.length() / 1_000_000} MB: read in ${(System.nanoTime() - t) / 1_000_000} ms"); t = System.nanoTime(); tap("yes"); rule.waitUntil(120_000) { app.all.value.done.size == 200_000 && app.all.value.sessions.size == 20_001 && app.all.value.moods.size == 5001 }; note("restored in ${(System.nanoTime() - t) / 1_000_000} ms"); same("points", 200_000 * 10 + 20_001 * 15 + 5001 * 5, app.all.value.points); f.delete()
        t = System.nanoTime(); app.toggle(big.habits[0], x - 5000); rule.waitUntil(30_000) { app.all.value.done.size == 200_001 }; note("one more tick with 200,000 rows: ${(System.nanoTime() - t) / 1_000_000} ms")
    }

    // ================================================================== counted again by hand
    @Test fun g1_fourHundredRandomDays() {
        for (seed in listOf(1, 77)) history(seed)
    }
    private fun history(seed: Int) {
        val r = Random(seed); at("2025-11-20T12:00:00"); val h0 = listOf("أ", "ب", "ج", "د"); runBlocking { app.db.replaceAll(BackupData(h0.mapIndexed { i, n -> Habit(i + 1L, n, "book", i, 0) }, emptyList(), emptyList(), emptyList(), Prefs(true, "x", 900, 900, 25, 4, listOf("س", "ص", "ع")).rows())) }
        // my own books, without the app's code
        val ticks = HashMap<String, Boolean>(); val moods = HashMap<Long, Int>(); class S(val day: Long, val field: String, val sec: Int, val lit: Boolean); val learned = mutableListOf<S>(); val hidden = HashSet<Long>(); var begins = LocalTime.of(15, 0); var last = 4L
        fun mine(t: Long): Long { val z = Instant.ofEpochMilli(t).atZone(ZoneId.of("Asia/Riyadh")); return (if (z.toLocalTime() < begins) z.toLocalDate().minusDays(1) else z.toLocalDate()).toEpochDay() }
        fun wait(sec: Int) { now += sec * 1000L }
        runBlocking {
            repeat(400) { n ->
                val morning = ms(LocalDate.of(2025, 11, 20).plusDays(n.toLong()).toString() + "T12:00:00"); if (now < morning) now = morning
                if (n == 150) { begins = LocalTime.of(4, 0); app.prefs { it.copy(dayStart = 240) } }; if (n == 260) { begins = LocalTime.MIDNIGHT; app.prefs { it.copy(dayStart = 0) } }
                if (r.nextInt(6) != 0) repeat(r.nextInt(1, 7)) {
                    wait(r.nextInt(60, 7200))
                    when (r.nextInt(10)) {
                        in 0..4 -> { val h = (1..last).filter { it !in hidden }.random(r); val day = mine(now) - r.nextInt(7); app.toggle(Habit(h, "", "", 0, 0), day).join(); val k = "$h/$day"; ticks[k] = !(ticks[k] ?: false) }
                        5 -> { val l = r.nextInt(1, 6); app.moodLevel(mine(now), l).join(); moods[mine(now)] = l }
                        6 -> if (r.nextInt(12) == 0) { app.saveHabit(null, "جديدة $n", "leaf").join(); last++ } else if (r.nextInt(12) == 0 && hidden.size < 3) { val h = (1..last).filter { it !in hidden }.random(r); app.hideHabit(app.dao.habitList().first { it.id == h }, true).join(); hidden += h }
                        else -> {
                            val field = listOf("س", "ص", "ع").random(r); val total = r.nextInt(1, 37) * 300; app.startSession(field, total).join(); var gone = 0
                            while (r.nextInt(3) == 0) { val s = r.nextInt(0, total - gone); wait(s); gone += s; app.pauseSession().join(); wait(r.nextInt(1, 90_000)); app.resumeSession().join() }
                            if (r.nextInt(3) == 0) { val s = r.nextInt(0, total - gone); wait(s); gone += s; if (r.nextBoolean()) { app.pauseSession().join() }; app.stopSession().join(); if (gone >= 60) learned += S(mine(now), field, gone, false) }
                            else { wait(total - gone); val end = now; wait(if (r.nextBoolean()) 0 else r.nextInt(1, 40_000)); assertTrue(finished()); learned += S(mine(end), field, total, true) }
                        }
                    }
                }
            }
        }
        settle(); val a = runBlocking { All(true, app.prefsNow(), app.dao.habitList(), app.dao.doneList().toSet(), app.dao.sessionList(), app.dao.moodList()) }; val on = ticks.filterValues { it }.keys.map { it.split("/").let { (h, day) -> h.toLong() to day.toLong() } }
        same("$seed ticks", on.toSet(), a.done.map { it.habitId to it.day }.toSet()); same("$seed sessions", learned.map { listOf(it.day, it.field, it.sec, it.lit) }, a.sessions.map { listOf(it.day, it.field, it.seconds, it.candle) }); same("$seed moods", moods.toMap(), a.moods.associate { it.day to it.level })
        val points = on.size * 10 + learned.count { it.lit } * 15 + moods.size * 5; same("$seed points", points, a.points); same("$seed days", HashSet<Long>().apply { on.forEach { add(it.second) }; learned.forEach { add(it.day) } }.size, a.activeDays)
        val names = listOf(0 to "بذرة", 100 to "نبتة", 350 to "شتلة", 900 to "شجرة صغيرة", 2000 to "عرعرة كبيرة"); same("$seed tree", names.last { it.first <= points }.second, a.stage.title)
        val first = LocalDate.of(2025, 11, 1).toEpochDay(); for (x in first..first + 450) { if (learned.count { it.day == x && it.lit } != a.candles(x)) soft("$seed candles on $x", false); val w = learned.filter { it.day > x - 7 && it.day <= x }.groupBy { it.field }.mapValues { e -> e.value.sumOf { it.sec } }; if (w != a.week(x).toMap()) soft("$seed week to $x", false); if (on.count { it.second == x && it.first !in hidden } != a.doneOn(x)) soft("$seed done on $x", false) }
        for (h in a.everyHabit) same("$seed days of ${h.id}", on.count { it.first == h.id }, a.daysOf(h)); note("seed $seed: ${on.size} ticks, ${learned.size} sessions (${learned.count { it.lit }} candles), ${moods.size} moods, ${a.activeDays} days, $points points")
        // the same numbers on the screen, and after a backup
        runBlocking { val f = app.backup(); app.restore(Backup.read(f)!!); app.all.first { it.ready && it.points == points && it.moods.size == moods.size && it.done.size == on.size && it.sessions.size == learned.size && it.prefs == a.prefs } }; same("$seed after a restore", a, app.all.value)
        open(); tap("tab_ME"); settle(); val s = words("me"); for (w in listOf("${on.size}", "${learned.count { it.lit }}", days(a.activeDays), time(learned.sumOf { it.sec }))) soft("$seed '$w' on the screen: $s", s.contains(w)); if (seed == 1) shot("g1_me"); scene?.close(); scene = null
    }
    // ================================================================== second round
    @Test fun b3_anEmojiAtTheEdgeOfAField() {
        at("2026-12-24T16:20:00"); start(); tap("tab_LEARN"); val was = app.all.value.prefs.fields; val long = "شرح تحليل البيانات بالاكسل ون"; note("field typed: ${long.length} letters and an emoji")
        tapDown("new_field"); type("field_name", long + emoji); shot("b3_typing"); tapDown("field_save"); gone("field_sheet"); settle(); note("fields before $was, after ${app.all.value.prefs.fields}; stored: ${runBlocking { app.dao.settingList() }.first { it.name == "fields" }.value}"); soft("the old fields are still there: ${app.all.value.prefs.fields}", app.all.value.prefs.fields.containsAll(was)); shot("b3_after")
        // whatever is saved next makes it final
        app.write { prefs { it.copy(look = 1) } }; settle(); note("after the next change of any setting, stored: ${runBlocking { app.dao.settingList() }.first { it.name == "fields" }.value}")
    }
    @Test fun b4_theSameInTheSetUp() {
        at("2026-12-24T16:20:00"); open(); repeat(3) { tap("w_next") }; tap("w_field_إكسل"); tap("w_field_محاسبة"); tapDown("w_own_field"); type("w_own_field", "c".repeat(29) + emoji); tap("w_next"); tap("w_next"); see("today"); settle(); note("set-up with an emoji at the edge: ${app.all.value.prefs.fields}"); soft("two chosen fields are kept: ${app.all.value.prefs.fields}", app.all.value.prefs.fields.containsAll(listOf("إكسل", "محاسبة")))
    }
    @Test fun a9_welcomeSlower() { at("2026-12-24T16:20:00"); open(); see("w_name"); for (gap in listOf(150L, 250L)) { twice("w_next", gap); note("set-up: two touches $gap ms apart from the ${if (gap == 150L) "first" else "third"} step: times ${has("w_wake")}, habits ${has("w_own")}, learning ${has("w_own_field")}, money ${has("w_salary")}") } }
    /** By place, not by name: the second touch lands on whatever is there by then. */
    @Test fun a10_startTwiceOnTheSameSpot() {
        at("2026-12-24T16:20:00"); start(p = Prefs(true, "مجيد", 900, 900, 25, 4, listOf("إكسل", "الدبلوم", "إنجليزي", "محاسبة", "تحليل البيانات", "برمجة", "رسم"))); tap("tab_LEARN"); val hit = nodes("start").fetchSemanticsNodes().first().boundsInRoot.center; val root = nodes("learn").fetchSemanticsNodes().first().boundsInRoot
        rule.mainClock.autoAdvance = false; repeat(2) { rule.onNodeWithTag("learn").performTouchInput { click(hit - root.topLeft) }; Thread.sleep(120); rule.mainClock.advanceTimeBy(120) }; rule.mainClock.autoAdvance = true; settle(); note("start touched twice on one spot with 7 fields: ${app.all.value.prefs.run}, stop asked: ${has("yes")}"); shot("a10")
        soft("it runs", app.all.value.prefs.run != null && app.all.value.prefs.run?.pausedLeft == null)
    }
    @Test fun d8_writingWhileTheDayTurns() {
        at("2026-12-24T14:59:50"); start(); val y = d; tapDown("mood_4"); settle(); tapDown("mood_note"); rule.mainClock.autoAdvance = false; for (i in listOf(4, 8, 12, 16, 20)) { nodes("mood_note").onFirst().performTextReplacement("كان يوم طويل وتعلمت فيه".take(i)); rule.mainClock.advanceTimeBy(200); Thread.sleep(30) }
        at("2026-12-24T15:00:00"); tick(); rule.mainClock.autoAdvance = true; rule.mainClock.advanceTimeBy(2000); settle(); same("what he wrote without a rest is kept on its day", "كان يوم طويل وتعلمت فيه".take(20), app.all.value.mood(y)?.note)
    }
    @Test fun e6_manyAtOnce() {
        at("2026-12-24T16:20:00"); start(show = false); val h = app.all.value.habits[0]; runBlocking { (1..201).map { app.toggle(h, d) }.forEach { it.join() } }; until("odd is done") { it.done == setOf(Done(1, d)) }
        app.startSession("إكسل", 300); app.startSession("الدبلوم", 300); runBlocking { app.write { }.join(); now += 300_000; (1..50).map { java.util.concurrent.CompletableFuture.supplyAsync { runBlocking { app.finishIfDue() } } }.forEach { it.get() } }; until("one") { it.sessions.size == 1 && it.prefs.run == null }
        // clock a little back, as the network does it, then a pause: is time lost
        val t = now; app.startSession("إكسل", 1500); settle(); now = t + 60_000; now -= 180_000; app.pauseSession(); settle(); note("clock 3 min back after 1 min of a session, then paused: left ${app.all.value.prefs.run?.pausedLeft} of 1500")
    }
    @Test fun z_theOldTestThatFails() {
        at("2026-12-24T16:20:00"); start(); app.toggle(app.all.value.habits[1], d - 3); settle(); tap("tab_HABITS"); tap("day_1_3"); settle(); same("a past day that was empty is ticked by one touch", setOf(Done(2, d - 3), Done(1, d - 3)), app.all.value.done); tap("day_1_3"); settle(); same("and emptied by the next", setOf(Done(2, d - 3)), app.all.value.done)
        note("ScreensTest.fill never ticks habit 1 three days back: ${(1..18L).flatMap { b -> (1..5L).filter { (it * b) % 3 != 0L }.map { it to b } }.none { it == 1L to 3L }}")
    }
}

/** How long until Today is there. The store is filled by another hand first, so the app opens it cold. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
class SpeedTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private fun go(what: String, days: Int) {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; val now = LocalDateTime.parse("2026-12-24T16:20:00").atZone(ZoneId.of("Asia/Riyadh")).toInstant().toEpochMilli(); Clock.now = { now }; Art.get(app); val d = Days.of(now, 900); val r = Random(3)
        val rows = runBlocking { val db = MasarDb.open(app); db.replaceAll(BackupData((1..8L).map { Habit(it, "عادة $it", "book", it.toInt(), 0) }, (0 until days).flatMap { b -> (1..8L).filter { r.nextInt(4) != 0 }.map { Done(it, d - b) } }, (0 until days).flatMap { b -> (0..3).map { Session(now - b * 86_400_000L - it * 3_600_000, d - b, listOf("إكسل", "الدبلوم")[it % 2], 1500, it != 3) } }, (0 until days).map { Mood(d - it, 3, "سطر عن اليوم") }, Prefs(true, "مجيد", 900, 900, 25, 4, listOf("إكسل", "الدبلوم")).rows())); val n = db.dao().doneList().size + db.dao().sessionList().size + db.dao().moodList().size; db.close(); n }
        val t = System.nanoTime(); fun gone() = (System.nanoTime() - t) / 1_000_000
        val scene = ActivityScenario.launch(MainActivity::class.java); val launched = gone(); var ready = 0L; rule.waitUntil(30_000) { if (ready == 0L && app.all.value.ready) ready = gone(); rule.onAllNodesWithTag("streak", true).fetchSemanticsNodes().isNotEmpty() }; val seen = gone()
        val taps = (1..8L).map { i -> rule.onAllNodesWithTag("habit_$i", true).onFirst().performScrollTo(); val n = app.all.value.done.size; val s = System.nanoTime(); rule.onAllNodesWithTag("habit_$i", true).onFirst().performClick(); rule.waitUntil(10_000) { app.all.value.done.size != n }; (System.nanoTime() - s) / 1_000_000 }
        val tabs = listOf("HABITS", "LEARN", "ME", "TODAY").map { x -> val s = System.nanoTime(); rule.onAllNodesWithTag("tab_$x", true).onFirst().performClick(); rule.waitForIdle(); x to (System.nanoTime() - s) / 1_000_000 }
        File("build/shots").mkdirs(); File("build/shots/break_notes.txt").appendText("SPEED $what ($rows rows): activity up $launched ms, data ready $ready ms, Today on screen $seen ms; tick to store and back $taps ms; tabs $tabs\n")
        scene.close(); app.db.close()
    }
    @Test fun a_warmUp() = go("warm-up, 5 days", 5)
    @Test fun b_small() = go("20 days", 20)
    @Test fun c_threeYears() = go("three years", 1095)
    @Test fun d_smallAgain() = go("20 days again", 20)
    @Test fun e_threeYearsAgain() = go("three years again", 1095)
    @Test fun f_tenYears() = go("ten years", 3650)
}
