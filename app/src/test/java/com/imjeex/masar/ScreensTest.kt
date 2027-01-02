package com.imjeex.masar

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.util.TimeZone

/** Uses the real app like a hand would, and keeps a picture of every screen to be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scene: ActivityScenario<MainActivity>
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var now = 0L

    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app) }
    @After fun after() { if (::scene.isInitialized) scene.close(); app.end() }

    private fun time(s: String) { now = LocalDateTime.parse("2026-12-$s").atZone(Clock.zone).toInstant().toEpochMilli() }
    private fun fill(look: Int = 0) = runBlocking {
        val d = Days.of(now, 900)
        app.dao.putHabits(listOf("أذكار" to "sparkles", "قراءة" to "book", "مراجعة الدبلوم" to "study", "مشي" to "walk", "تدريب إكسل" to "chart").mapIndexed { i, (n, k) -> Habit(i + 1L, n, k, i, d - 20) })
        app.dao.putDone((1..18L).flatMap { b -> (1..5L).filter { (it * b) % 3 != 0L }.map { Done(it, d - b) } } + listOf(Done(1, d), Done(2, d), Done(4, d)))
        app.dao.putSessions((0..5L).flatMap { b -> listOf(Session(b * 10 + 1, d - b, "إكسل", 1500, true), Session(b * 10 + 2, d - b, if (b % 2 == 0L) "الدبلوم" else "إنجليزي", 1500, true)) })
        app.dao.putSettings(Prefs(true, "مجيد", 900, 900, 25, listOf("إكسل", "الدبلوم", "إنجليزي"), 0, 0, look, ver = 4).rows())
        app.all.first { it.ready && it.prefs.onboarded && it.habits.size == 5 && it.sessions.size == 12 }
    }
    private fun open() { scene = ActivityScenario.launch(MainActivity::class.java) }
    private fun see(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() } }
    private fun gone(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun tapDown(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performTextReplacement(s); rule.waitForIdle() }
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png"); rule.oneLine(name) }
    private fun until(what: String, f: (All) -> Boolean) { try { rule.waitUntil(10_000) { f(app.all.value) } } catch (e: Throwable) { throw AssertionError("$what: ${app.all.value}", e) }; rule.waitForIdle() }
    private fun down(tag: String, by: Float) { rule.onNodeWithTag(tag).performTouchInput { swipeUp(startY = height * .8f, endY = height * (.8f - by)) }; rule.waitForIdle() }

    @Test fun firstOpening() {
        time("24T16:50:00"); open(); see("welcome"); shot("01_welcome")
        type("w_name", "مجيد"); tap("w_next"); see("w_wake"); shot("02_times"); tap("w_wake"); see("time_ok"); shot("03_clock"); tap("time_ok")
        tap("w_next"); tap("w_habit_قراءة"); tap("w_habit_مشي"); shot("04_habits"); tapDown("w_own"); type("w_own", "وتر"); tap("w_next")
        tap("w_field_إكسل"); shot("05_learn"); tap("w_next"); 
        see("today"); until("saved") { it.prefs == Prefs(true, "مجيد", 420, 0, 25, emptyList(), ver = 11, medals = emptySet(), kinds = 2, trial = true) && it.learning.map { x -> x.name } == listOf("إكسل") && it.habits.map { h -> h.name } == listOf("قراءة", "مشي", "وتر") }
        shot("07_first_day")
    }

    private fun day(t: String, name: String, look: Int = 0) { time(t); fill(look); open(); see("greeting"); see("streak"); shot(name) }
    @Test fun dawn() = day("24T06:25:00", "10_dawn")
    @Test fun morning() = day("24T08:30:00", "11_morning")
    @Test fun noon() = day("24T12:10:00", "12_noon")
    @Test fun afternoon() = day("24T16:20:00", "13_afternoon")
    @Test fun sunset() = day("24T17:32:00", "14_sunset")
    @Test fun dusk() = day("24T18:00:00", "15_dusk")
    private fun reach(tag: String) { rule.onNodeWithTag("habits").performScrollToNode(hasTestTag(tag)); tap(tag) }
    private fun habits() { tap("tab_TODAY"); tapDown("to_habits"); see("habits") }
    @Test fun night() { day("24T21:30:00", "16_night"); down("today", .6f); shot("17_night_down"); tap("tab_LEARN"); shot("18_night_learn"); tap("tab_ME"); shot("19_night_me"); habits(); shot("19b_night_habits") }
    @Test fun lightAtNight() = day("24T21:30:00", "16b_night_light", 1)
    /** A narrow phone and large letters: what he types is in sight from the first step, and no number is cut away. */
    @Test @Config(qualifiers = "ar-w360dp-h640dp-xhdpi", fontScale = 1.3f) fun anOldPhoneWithBigLetters() {
        time("24T16:50:00"); open(); see("welcome"); shot("v0_welcome"); rule.onNodeWithTag("w_name").assertIsDisplayed(); type("w_name", "سالم"); tap("w_next"); see("w_wake"); shot("v1_times"); rule.onNodeWithTag("w_start").assertIsDisplayed(); tap("w_next"); see("w_own"); shot("v2_habits"); tap("w_next"); see("w_own_field"); shot("v3_fields"); tap("w_next"); see("today")
        rule.onNodeWithTag("streak", true).performScrollTo(); shot("v4_today"); assertTrue("the number goes on to the next line", rule.onNodeWithTag("streak", true).getBoundsInRoot().let { it.bottom - it.top } > androidx.compose.ui.unit.Dp(78f)); tap("tab_ME"); rule.onNodeWithTag("backup").performScrollTo(); shot("v5_backup")
    }
    @Test @Config(qualifiers = "ar-w360dp-h640dp-xhdpi") fun theFirstStepsOnASmallPhone() { time("24T16:50:00"); open(); see("welcome"); shot("v6_welcome"); tap("w_next"); see("w_start"); shot("v7_times"); tap("w_next"); see("w_own"); shot("v8_habits") }
    @Test @Config(sdk = [31]) fun olderPhone() = day("24T16:20:00", "13b_older")
    @Test @Config(fontScale = 1.5f) fun bigLetters() { day("24T16:20:00", "60_big"); down("today", .6f); shot("61_big_down"); habits(); shot("62_big_habits"); tap("tab_LEARN"); shot("63_big_learn"); tap("tab_ME"); shot("64_big_me") }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun smallPhone() { day("24T16:20:00", "65_small"); down("today", .6f); shot("66_small_down"); habits(); shot("67_small_habits"); tap("tab_LEARN"); shot("68_small_learn") }

    @Test fun aDayOfUse() {
        day("24T16:20:00", "20_today"); val d = Days.of(now, 900)
        tap("habit_3"); until("done") { Done(3, d) in it.done }; tap("habit_5"); until("all done") { it.doneOn(d) == 5 }; shot("21_all_done")
        tap("habit_5"); until("undone") { it.doneOn(d) == 4 }
        down("today", .6f); tap("mood_4"); until("mood") { it.mood(d)?.level == 4 }; see("mood_kept"); tapDown("good_1"); type("good_1", "كلمت أمي"); until("a blessing") { it.life.journalOn(d)?.good1 == "كلمت أمي" }; see("good_kept"); shot("22_mood")
        habits(); see("habits"); shot("23_habits"); tapDown("done_3"); until("today, off") { Done(3, d) !in it.done }; tapDown("done_3"); until("and on") { Done(3, d) in it.done }
        tap("edit_2"); see("habit_sheet"); shot("24_edit"); type("habit_name", "قراءة 20 صفحة"); tapDown("habit_save"); until("renamed") { it.habits.any { h -> h.name == "قراءة 20 صفحة" } }; gone("habit_sheet")
        val days = app.all.value.activeDays; tap("edit_1"); tapDown("habit_remove"); until("removed") { it.habits.size == 4 }; assertEquals("its days stay", days, app.all.value.activeDays); shot("25_removed")
        rule.onNodeWithText("تراجع").performClick(); until("back") { it.habits.size == 5 }
        reach("add_habit"); type("habit_name", "تمرين"); shot("26_new")
        // leaving with something written asks first; a sheet nothing was put into just goes
        press(); see("draft_save"); shot("26b_unsaved"); tap("draft_drop"); gone("habit_sheet"); assertEquals(5, app.all.value.habits.size); reach("add_habit"); see("habit_sheet"); press(); gone("habit_sheet")
        reach("add_habit"); type("habit_name", "تمرين"); press(); tap("draft_save"); gone("habit_sheet"); until("kept from the question") { it.habits.size == 6 }; reach("add_habit"); type("habit_name", "سباحة"); tapDown("habit_save"); until("added") { it.habits.size == 7 }
    }

    @Test fun aSession() {
        day("24T16:20:00", "30_today"); val d = Days.of(now, 900); val was = app.all.value.candles(d)
        tap("tab_LEARN"); see("start"); shot("31_learn"); tap("new_field"); type("field_name", "محاسبة"); tap("field_save"); until("field") { it.learning.any { x -> x.name == "محاسبة" } }; gone("field_sheet"); tapDown("minutes_more"); tapDown("start"); until("runs") { it.prefs.run?.let { r -> r.field == "محاسبة" && r.total == 1800 } == true }; see("going"); shot("32_going")
        now += 600_000; tapDown("pause"); until("paused") { it.prefs.run?.pausedLeft == 1200 }; shot("33_paused")
        now += 3_600_000; tapDown("resume"); until("goes on") { it.prefs.run?.let { r -> r.pausedLeft == null && r.left(now) == 1200 } == true }
        // the app is closed; the time runs out; the phone wakes the receiver
        scene.close(); now += 1_200_000; val k = runBlocking { app.dao.sessionList().size }; runBlocking { app.finishIfDue(); app.finishIfDue(); assertEquals("only once", k + 1, app.dao.sessionList().size) }
        until("lit") { it.candles(d) == was + 1 && it.prefs.run == null && it.sessions.last().let { s -> s.seconds == 1800 && s.candle && s.day == d } }
        open(); tap("tab_LEARN"); see("start"); shot("34_lit")
        // stopped by hand: the time counts, the candle does not
        tapDown("start"); until("again") { it.prefs.run != null }; now += 300_000; tapDown("stop"); shot("35_stop"); tap("yes"); until("kept") { it.prefs.run == null && it.sessions.last().let { s -> s.seconds == 300 && !s.candle } }; assertEquals(was + 1, app.all.value.candles(d))
        tapDown("start"); until("third") { it.prefs.run != null }; val n = app.all.value.sessions.size; now += 20_000; tapDown("stop"); tap("yes"); until("too short") { it.prefs.run == null }; assertEquals(n, app.all.value.sessions.size)
    }

    @Test fun mine() {
        day("24T16:20:00", "40_today"); tap("tab_ME"); see("me"); shot("41_me"); down("me", .6f); shot("42_me_down")
        tapDown("set_name"); type("name_field", "عبد المجيد"); shot("43_name"); tap("name_save"); until("name") { it.prefs.name == "عبد المجيد" }; gone("name_sheet")
        tapDown("set_learn"); see("learn_sheet"); shot("44_learn"); tap("goal_minutes_more"); until("goal") { it.prefs.sessionMinutes == 30 }; back("learn_sheet")
        tapDown("set_look"); tap("look_2"); until("dark") { it.prefs.look == 2 }; back("look_sheet"); shot("45_dark")
        val text = runBlocking { app.backup() }; val old = app.all.value
        runBlocking { app.db.replaceAll(BackupData(emptyList(), emptyList(), emptyList(), emptyList(), Prefs(true).rows())) }; until("empty") { it.done.isEmpty() && it.habits.isEmpty() }
        runBlocking { app.restore(Backup.read(text)!!) }; until("restored") { it.copy(prefs = it.prefs.copy(summed = 0, since = 0, rung = 0)) == old.copy(prefs = old.prefs.copy(summed = 0, since = 0, rung = 0)) }
        tap("tab_TODAY"); see("today"); shot("46_long_name")
    }
    /** Things the testers found: each failed before it was mended. */
    @Test fun aNewDayStartsWithoutYesterdaysLine() {
        day("24T16:20:00", "50_day"); val d = Days.of(now, 900); tapDown("mood_3"); until("mood") { it.mood(d)?.level == 3 }; tapDown("good_1"); type("good_1", "أمس"); habits(); until("kept though he left at once") { it.life.journalOn(d)?.good1 == "أمس" }
        tap("tab_TODAY"); tapDown("mood_5"); until("the face changes") { it.mood(d) == Mood(d, 5, "") }
        now += 24 * 3600_000L; scene.recreate(); see("today"); tapDown("mood_2"); until("new day") { it.mood(d + 1) != null }; assertEquals(Mood(d + 1, 2, ""), app.all.value.mood(d + 1)); assertEquals(Mood(d, 5, ""), app.all.value.mood(d)); assertNull("the new day begins empty", app.all.value.life.journalOn(d + 1)); assertEquals("أمس", app.all.value.life.journalOn(d)?.good1)
    }
    @Test fun theLastInstantAndTheOtherDay() {
        day("24T16:20:00", "51_day"); val d = Days.of(now, 900); val was = app.all.value.candles(d); tap("tab_LEARN"); tapDown("field_إنجليزي"); tapDown("minutes_more"); tap("tab_ME"); tap("tab_LEARN")
        tapDown("start"); until("what he chose outlives the tab") { it.prefs.run?.let { r -> r.field == "إنجليزي" && r.total == 1800 } == true }
        now += 1_800_000; app.pauseSession(); until("a pause at zero finishes it") { it.prefs.run == null && it.candles(d) == was + 1 }
        app.startSession("إكسل", 600); until("runs") { it.prefs.run != null }; now += 60_000; app.pauseSession(); until("paused") { it.prefs.run?.pausedLeft == 540 }
        now += 24 * 3600_000L; app.resumeSession(); until("again") { it.prefs.run?.pausedLeft == null }; now += 540_000; runBlocking { app.rearm() }; until("counted on the day it was begun") { it.candles(d) == was + 2 && it.prefs.run == null }
    }

    @Test fun whatTheSecondTestersFound() {
        day("24T14:50:00", "52_before_three"); val d = Days.of(now, 900); rule.onNodeWithTag("date").assertTextEquals("الخميس 24 ديسمبر (12)، ويومك للحين الأربعاء")
        tapDown("mood_2"); until("mood") { it.mood(d)?.level == 2 }; tapDown("mood_2"); until("taken back") { it.mood(d) == null }
        tap("tab_ME"); shot("53_me"); tapDown("set_learn"); tap("goal_minutes_more"); until("30") { it.prefs.sessionMinutes == 30 }; back("learn_sheet"); shot("55_budget"); tap("tab_LEARN")
        listOf("إكسل", "الدبلوم", "إنجليزي").forEach { tapDown("field_$it"); tapDown("edit_field"); see("field_sheet"); tapDown("field_remove"); if (it == "إكسل") shot("54_drop"); tap("yes"); until("dropped") { a -> a.learning.none { x -> x.name == it } }; gone("field_sheet"); rule.onNodeWithTag("message").performTouchInput { swipeLeft() } }
        shot("56_no_fields"); tapDown("new_field"); type("field_name", "تحليل"); tap("field_save"); gone("field_sheet"); tapDown("start"); until("runs for the new length") { it.prefs.run?.let { r -> r.field == "تحليل" && r.total == 1800 } == true }; shot("57_going"); app.stopSession(); until("over") { it.prefs.run == null }
        tapDown("minutes_more"); tap("tab_ME"); tapDown("set_learn"); tap("goal_minutes_more"); until("35") { it.prefs.sessionMinutes == 35 }; tap("goal_minutes_more"); until("40") { it.prefs.sessionMinutes == 40 }; back("learn_sheet"); tap("tab_LEARN"); tapDown("start"); until("the setting counts again") { it.prefs.run?.total == 2400 }; app.stopSession()
        val n = app.all.value.done.count { it.habitId == 2L }; habits(); tap("edit_2"); tapDown("habit_remove"); until("gone") { it.habits.none { h -> h.id == 2L } }; gone("habit_sheet"); shot("58_removed")
        app.saveHabit(null, "قراءة", "book"); until("back with its days") { it.habits.any { h -> h.id == 2L } && it.habits.size == 5 }; assertEquals(n, app.all.value.daysOf(app.all.value.habits.first { it.id == 2L }))
    }

    /** Half an emoji at the end of a new field once emptied the whole list of fields. */
    @Test fun anEmojiAtTheEdge() {
        day("24T16:20:00", "59_day"); tap("tab_LEARN"); tapDown("new_field"); type("field_name", "ش".repeat(29) + "\uD83D\uDE00"); tap("field_save"); gone("field_sheet")
        until("the emoji is left off, the rest stays") { it.learning.map { x -> x.name }.toSet() == setOf("إكسل", "الدبلوم", "إنجليزي", "ش".repeat(29)) }
    }

    /** The village above flowers with the habits, and the cards can be drawn down to see all of it. */
    @Test fun theVillageIsHisDay() {
        day("24T19:50:00", "70_night"); val d = Days.of(now, 900); fun top(tag: String) = rule.onNodeWithTag(tag, true).fetchSemanticsNode().boundsInRoot.top
        val shut = top("streak"); rule.onNodeWithTag("today").performTouchInput { swipeDown(startY = height * .45f, endY = height * .75f) }; rule.waitForIdle(); val open = top("streak")
        assertTrue("the cards went down: $shut to $open", open > shut + 150); shot("71_open_night")
        (1..5L).forEach { h -> if (Done(h, d) !in app.all.value.done) tapDown("habit_$h") }; until("all") { it.doneOn(d) == 5 }; rule.onNodeWithTag("today").performTouchInput { swipeDown(startY = height * .4f, endY = height * .9f) }; rule.waitForIdle(); shot("72_open_all")
        rule.onNodeWithTag("today").performTouchInput { swipeUp(startY = height * .9f, endY = height * .2f, durationMillis = 120) }; rule.waitForIdle(); assertEquals("a quick long swipe only puts the cards back", shut, top("streak"), 1f)
        down("today", .3f); assertTrue(top("streak") < shut - 50); rule.onNodeWithTag("today").performTouchInput { swipeDown(startY = height * .3f, endY = height * .9f, durationMillis = 150) }; rule.waitForIdle(); assertEquals("coming back to the top opens nothing", shut, top("streak"), 1f)
        rule.onNodeWithTag("today").performTouchInput { swipeDown(startY = height * .4f, endY = height * .9f) }; rule.waitForIdle(); tap("village"); assertEquals(shut, top("streak"), 1f)
        app.write { dao.wipeDone() }; until("none") { it.doneOn(d) == 0 }; shot("73_none"); tap("village"); assertTrue(top("streak") > shut + 150); shot("74_open_none"); tap("tab_LEARN"); shot("75_learn"); app.startSession("إكسل", 600); see("going"); shot("76_candle")
    }
    @Test fun theVillageByDay() { day("24T16:20:00", "77_day"); tap("village"); shot("78_open_day") }
    @Test @Config(sdk = [31]) fun theVillageOnAnOlderPhone() { day("24T21:20:00", "79_older_night"); tap("village"); shot("79b_open") }

    private fun press() { scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun back(tag: String) { scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; gone(tag) }

    /** The same second twice draws the same; another second does not: the village moves by itself. */
    @Test @Config(sdk = [31]) fun theVillageMoves() {
        time("24T16:20:00"); val l = com.imjeex.masar.scene.Light.at(now); val v = com.imjeex.masar.scene.Village(Art.get(app))
        fun at(t: Float) = android.graphics.Bitmap.createBitmap(640, 520, android.graphics.Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it), 640f, 520f, t, l) }
        assertTrue(at(2f).sameAs(at(2f))); assertFalse(at(2f).sameAs(at(3f)))
    }
}
