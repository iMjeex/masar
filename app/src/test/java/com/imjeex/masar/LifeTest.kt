package com.imjeex.masar

import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Light
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LifeTest {
    init { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")) }
    private fun at(s: String) = LocalDateTime.parse(s).atZone(ZoneId.of("Asia/Riyadh")).toInstant().toEpochMilli()
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()
    private val sun = day("2027-01-03")

    @Test fun aWeekBeginsOnSunday() { (0L..6L).forEach { assertEquals(sun, weekOf(sun + it)) }; assertEquals(sun + 7, weekOf(sun + 7)); assertEquals(day("1969-12-28"), weekOf(day("1969-12-31"))) }
    @Test fun whatComesBackEveryWeek() {
        val gym = Event(1, "نادي", sun + 1, 2, 20 * 60, weekly = true); val once = Event(2, "أسنان", sun + 1, 0, 9 * 60); val free = Event(3, "تنظيف", sun + 1, 2); val l = Life(listOf(gym, once, free))
        assertEquals("by the hour, what has none first in its part", listOf("أسنان", "تنظيف", "نادي"), l.on(sun + 1).map { it.title }); assertEquals(listOf("نادي"), l.on(sun + 8).map { it.title }); assertTrue(l.on(sun - 6).isEmpty()); assertTrue(l.on(sun + 2).isEmpty())
        assertTrue("it ended", gym.copy(until = sun + 7).let { !it.on(sun + 8) && it.on(sun + 1) })
    }
    @Test fun carriedToAnotherPlace() {
        val e = Event(1, "أسنان", sun, 0, 9 * 60); assertEquals("the hour stays in the same part", listOf(e.copy(day = sun + 2)), moved(e, sun, sun + 2, 0)); assertEquals("and moves with the part", 20 * 60, moved(e, sun, sun, 2).single().minute); assertEquals(-1, moved(e.copy(minute = -1), sun, sun, 2).single().minute)
        val gym = e.copy(weekly = true); val l = moved(gym, sun + 14, sun + 16, 0); assertEquals("the weeks before keep their day", 2, l.size); assertTrue(l[0].on(sun + 7) && !l[0].on(sun + 14)); assertTrue(l[1].on(sun + 16) && l[1].on(sun + 23) && !l[1].on(sun + 14)); assertEquals(1, moved(gym, sun, sun + 1, 0).size)
    }
    @Test fun fourReminders() {
        val e = Event(1, "أسنان", sun, 2, 19 * 60); fun r(now: String, l: Life = Life(listOf(e))) = reminders(l, at(now)).map { ((it.third - it.first) / 60_000).toInt() }
        assertEquals(listOf(30, 20, 10, 1), r("2027-01-03T15:00:00")); assertEquals(listOf(10, 1), r("2027-01-03T18:45:00")); assertEquals(emptyList<Int>(), r("2027-01-03T19:00:00")); assertEquals("done, so nothing more", emptyList<Int>(), r("2027-01-03T15:00:00", Life(listOf(e), setOf(EventDone(1, sun)))))
        assertEquals("without an hour there is none", emptyList<Int>(), r("2027-01-03T10:00:00", Life(listOf(e.copy(minute = -1))))); assertEquals(8, r("2027-01-03T15:00:00", Life(listOf(e.copy(weekly = true)))).size); assertEquals("just after midnight, from the evening before", at("2027-01-02T23:35:00"), reminders(Life(listOf(e.copy(minute = 5))), at("2027-01-02T23:00:00")).first().first)
    }
    @Test fun farAwayIsNotForgotten() { val e = Event(1, "أسنان", sun + 40, 1, 16 * 60); assertEquals(at("2027-02-12T15:30:00"), reminders(Life(listOf(e)), at("2027-01-03T10:00:00")).first().first); assertEquals(4, reminders(Life(listOf(e)), at("2027-01-03T10:00:00")).size) }
    @Test fun changedFromAWeekOn() {
        val gym = Event(1, "نادي", sun + 3, 2, 20 * 60, weekly = true); val seen = sun + 17
        val l = changed(gym, seen, gym.copy(day = seen + 1)); assertEquals(2, l.size); assertTrue("the weeks that were stay", l[0].on(sun + 3) && l[0].on(sun + 10) && !l[0].on(seen)); assertTrue(l[1].on(seen + 1) && l[1].on(seen + 8) && l[1].id != 1L)
        assertEquals("a name is one for all weeks", listOf(gym.copy(title = "سباحة")), changed(gym, seen, gym.copy(title = "سباحة", day = seen))); assertEquals("once from here", listOf(true, false), changed(gym, seen, gym.copy(day = seen, weekly = false)).map { it.weekly })
        val end = stopped(gym, seen); assertTrue(end.on(sun + 10) && !end.on(seen)); assertFalse("carried back inside its last week it does not come again", moved(end, sun + 10, sun + 9, 2).last().on(sun + 16)); assertTrue("given a day after its end it goes on", changed(end, sun + 10, end.copy(day = sun + 20)).last().on(sun + 20))
    }
    @Test fun aNightIsOneDay() {
        val l = Life(listOf(Event(1, "مكالمة", sun + 1, 0, 120), Event(2, "نادي", sun, 2, 1200)), setOf(EventDone(1, sun + 1), EventDone(2, sun))); assertEquals("two in the morning still belongs to the evening before", setOf(sun), l.activeDays(900)); assertEquals(1, All(prefs = Prefs(dayStart = 900), done = setOf(Done(1, sun)), life = l).activeDays)
    }
    @Test fun howHeSleeps() {
        fun s(d: Int, f: String, u: String) = Sleep(at("2027-01-0${d}T$f"), at("2027-01-0${d}T$u"))
        val l = listOf(s(1, "08:00:00", "15:00:00"), s(2, "08:30:00", "15:30:00"), s(3, "07:30:00", "14:30:00"), s(4, "08:00:00", "15:00:00"))
        assertNull("too few to say", nights(l)); assertEquals(Nights(420, 480, 900), nights(l + s(5, "08:00:00", "15:00:00")))
        val over = listOf("23:30" to 1, "00:30" to 3, "23:30" to 3, "00:30" to 5, "00:00" to 6).map { (h, d) -> val a = at("2027-01-0${d}T$h:00"); Sleep(a, a + 28_800_000) }; assertTrue("around midnight", nights(over)!!.from.let { it == 0 || it == 1439 })
    }
    @Test fun theTreeOfTheYear() {
        val first = day("2027-01-01"); val l = Life(books = listOf(Book(1, "أ", "", 100, 100, 0, Book.DONE, first, first + 9)), readings = listOf(Reading(1, 1, first + 9, 100))); val all = All(done = (0L..19L).map { Done(1, first + it) }.toSet(), sessions = listOf(Session(1, first - 5, "x", 3600, true)), life = l)
        val now = yearAt(all, first + 19, first + 19); assertEquals(20, now.active); assertEquals(1, now.books); assertEquals("last year is not this year", 0, now.learned); assertFalse(now.guess); assertEquals("before the book", 0, yearAt(all, first + 8, first + 19).books); assertEquals(9, yearAt(all, first + 8, first + 19).active)
        val end = yearAt(all, first + 364, first + 19); assertTrue(end.guess); assertEquals(365, end.active); assertEquals("a month at least", 12, end.books); assertEquals(5, treeStage(end.active)); assertEquals(0, treeStage(2)); assertEquals(1, treeStage(3))
        assertEquals("nothing yet, nothing guessed", 0, yearAt(All(), first + 100, first).active); assertEquals("reading is a day too", 1, All(life = Life(readings = listOf(Reading(1, 1, first, 5)))).activeDays); assertEquals(0, All(life = Life(focus = listOf(Focus(1, first, "x")))).activeDays)
    }
    @Test fun badgesAreEarned() { assertTrue(badges(All()).none { it.got }); val a = All(sessions = listOf(Session(1, 1, "x", 60, true))); assertEquals(listOf("أول شمعة"), badges(a).filter { it.got }.map { it.title }) }
    @Test fun theBackupHoldsIt() {
        val l = Life(listOf(Event(1, "نادي \"أ\"", sun, 2, 1200, true, 3, sun + 70)), setOf(EventDone(1, sun)), listOf(Focus(2, sun, "x", true)), listOf(Review(sun, "أ", "ب", "ج")), listOf(Book(3, "ك", "م", 300, 20, 4, 1, sun)), listOf(Reading(4, 3, sun, 20)), listOf(Journal(sun, "سطر\nسطر", "١", "", "٣")), listOf(Aim(5, "هدف", "book", 2, 9, 0)), listOf(Step(6, 5, "خطوة", true)), listOf(Sleep(7, 9)))
        val text = Backup.write(BackupData(emptyList(), emptyList(), emptyList(), emptyList(), Prefs(true, scene = 5).rows(), Money(), l)); val r = Backup.read(text)!!; assertEquals(l, r.life); assertEquals(5, Prefs.of(r.settings).scene); assertEquals("a file of the second stage", Life(), Backup.read(JSONObject(text).apply { remove("life"); put("version", 2) }.toString())!!.life)
        assertEquals(4, l.journal[0].lines)
    }
    @Test fun fiveViews() { val n = at("2027-01-05T12:00:00"); assertTrue(Light.view(4, n).night > .95f); assertEquals(1f, Light.view(5, n).rain); assertTrue(Light.view(2, n).night == 0f && Light.view(3, n).glow > .3f); assertTrue("a passing rain comes now and then", (0..59).count { d -> (0..23).any { Light.passing(at("2027-01-01T00:30:00") + d * 86_400_000L + it * 3_600_000L) } } in 4..20) }
    @Test fun names() { assertEquals("3 صفحات", pagesCount(3)); assertEquals("كتابين", booksCount(2)); assertEquals("بكرة", com.imjeex.masar.ui.dayName(sun + 1, sun)); assertEquals("\u200E1:05", Days.span(65)) }
}
