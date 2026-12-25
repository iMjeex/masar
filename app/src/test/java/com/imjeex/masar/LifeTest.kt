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
        val gym = Event(1, "نادي", sun + 1, 2, 20 * 60, again = true); val once = Event(2, "أسنان", sun + 1, 0, 9 * 60); val free = Event(3, "تنظيف", sun + 1, 2); val l = Life(listOf(gym, once, free))
        assertEquals("by the hour, what has none first in its part", listOf("أسنان", "تنظيف", "نادي"), l.on(sun + 1).map { it.title }); assertEquals(listOf("نادي"), l.on(sun + 8).map { it.title }); assertTrue(l.on(sun - 6).isEmpty()); assertTrue(l.on(sun + 2).isEmpty())
        assertTrue("it ended", gym.copy(until = sun + 7).let { !it.on(sun + 8) && it.on(sun + 1) })
    }
    @Test fun carriedToAnotherPlace() {
        val e = Event(1, "أسنان", sun, 0, 9 * 60); assertEquals("the hour stays in the same part", listOf(e.copy(day = sun + 2)), moved(e, sun, sun + 2, 0)); assertEquals("and moves with the part", 20 * 60, moved(e, sun, sun, 2).single().minute); assertEquals(-1, moved(e.copy(minute = -1), sun, sun, 2).single().minute)
        val gym = e.copy(again = true); val l = moved(gym, sun + 14, sun + 16, 0); assertEquals("the weeks before keep their day", 2, l.size); assertTrue(l[0].on(sun + 7) && !l[0].on(sun + 14)); assertTrue(l[1].on(sun + 16) && l[1].on(sun + 23) && !l[1].on(sun + 14)); assertEquals(1, moved(gym, sun, sun + 1, 0).size)
    }
    @Test fun fourReminders() {
        val e = Event(1, "أسنان", sun, 2, 19 * 60); fun r(now: String, l: Life = Life(listOf(e))) = reminders(l, at(now)).map { ((it.third - it.first) / 60_000).toInt() }
        assertEquals(listOf(30, 20, 10, 1), r("2027-01-03T15:00:00")); assertEquals(listOf(10, 1), r("2027-01-03T18:45:00")); assertEquals(emptyList<Int>(), r("2027-01-03T19:00:00")); assertEquals("done, so nothing more", emptyList<Int>(), r("2027-01-03T15:00:00", Life(listOf(e), setOf(EventDone(1, sun)))))
        assertEquals("without an hour there is none", emptyList<Int>(), r("2027-01-03T10:00:00", Life(listOf(e.copy(minute = -1))))); assertEquals("this week, the next, and the one after the days ahead", 12, r("2027-01-03T15:00:00", Life(listOf(e.copy(again = true)))).size); assertEquals("just after midnight, from the evening before", at("2027-01-02T23:35:00"), reminders(Life(listOf(e.copy(minute = 5))), at("2027-01-02T23:00:00")).first().first)
    }
    @Test fun farAwayIsNotForgotten() { val e = Event(1, "أسنان", sun + 40, 1, 16 * 60); assertEquals(at("2027-02-12T15:30:00"), reminders(Life(listOf(e)), at("2027-01-03T10:00:00")).first().first); assertEquals(4, reminders(Life(listOf(e)), at("2027-01-03T10:00:00")).size) }
    @Test fun changedFromAWeekOn() {
        val gym = Event(1, "نادي", sun + 3, 2, 20 * 60, again = true); val seen = sun + 17
        val l = changed(gym, seen, gym.copy(day = seen + 1)); assertEquals(2, l.size); assertTrue("the weeks that were stay", l[0].on(sun + 3) && l[0].on(sun + 10) && !l[0].on(seen)); assertTrue(l[1].on(seen + 1) && l[1].on(seen + 8) && l[1].id != 1L)
        assertEquals("a name is one for all weeks", listOf(gym.copy(title = "سباحة")), changed(gym, seen, gym.copy(title = "سباحة", day = seen))); assertEquals("once from here", listOf(true, false), changed(gym, seen, gym.copy(day = seen, again = false)).map { it.again })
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
    private fun learn(d: Long, vararg f: String) = f.mapIndexed { i, n -> Session(d * 100 + i + n.hashCode() % 50 * 1000, d, n, 3600, true) }
    private fun course(id: Long, name: String, day: Long = sun, length: Int = 0) = Course(id, name, "study", length, day, day)
    @Test fun aWholeDayIsAllOfIt() {
        val two = listOf(course(1, "إكسل"), course(2, "إنجليزي")); fun g(vararg s: List<Session>) = grove(two, s.toList().flatten()).grown
        assertEquals(1.0, g(learn(sun, "إكسل", "إنجليزي")), 1e-9); assertEquals("half of it is half a day", .5, g(learn(sun, "إكسل")), 1e-9); assertEquals("twice the same is once", .5, g(learn(sun, "إكسل") + learn(sun, "إكسل").map { it.copy(id = 9) }), 1e-9)
        assertEquals("one ended early does not count", 0.0, g(learn(sun, "إكسل").map { it.copy(candle = false) }), 1e-9); assertEquals("a day away takes nothing", 2.0, g(learn(sun, "إكسل", "إنجليزي"), learn(sun + 30, "إكسل", "إنجليزي")), 1e-9)
        assertEquals("a new course leaves the days before it whole", 1.0, grove(two + course(3, "محاسبة", sun + 1), learn(sun, "إكسل", "إنجليزي")).grown, 1e-9); assertEquals("one taken off too", 1.0, grove(listOf(two[0], two[1].copy(goneDay = sun + 1)), learn(sun, "إكسل", "إنجليزي")).grown, 1e-9)
        assertEquals(0, Grove(2.9, emptyList()).shape); assertEquals(1, Grove(2.0 + 1 / 3.0 + 1 / 3.0 + 1 / 3.0, emptyList()).shape); assertEquals(2, Grove(4.4, emptyList()).left(2) - 1); assertEquals(12, shapeNames.size); assertEquals(12, com.imjeex.masar.ui.trees.size)
    }
    @Test fun aCourseIsFinished() {
        val s = (0L until 60L).flatMap { learn(sun + it, "إكسل") }; val x = course(1, "إكسل", length = 60); val end = x.copy(doneDay = sun + 59)
        assertEquals(60, learnedDays(x, s)); assertEquals("a day for every ten", 6, reward(end, s)); assertEquals(1, reward(x, s.take(3))); assertEquals("one never begun gives nothing", 0, reward(x, emptyList())); assertEquals(66.0, grove(listOf(end), s).grown, 1e-9)
        val both = listOf(end, course(2, "إنجليزي")); assertEquals("after its end it is no longer asked for", grove(both, s).grown + 1.0, grove(both, s + learn(sun + 70, "إنجليزي")).grown, 1e-9)
        val a = All(sessions = s, courses = listOf(end)); assertTrue("of:1" in earned(a)); assertTrue("course:1" in earned(a)); assertTrue("of:1" !in earned(a.copy(courses = listOf(x))))
    }
    @Test fun aNewSeedBesideTheGrownOne() {
        val s = (0L until 250L).flatMap { learn(sun + it, "إكسل") }; val g = grove(listOf(course(1, "إكسل")), s); assertEquals(listOf(sun + 239), g.done); assertEquals(10.0, g.grown, 1e-9); assertEquals(2, g.shape); assertTrue("tree:0" in earned(All(sessions = s, courses = listOf(course(1, "إكسل")))))
        assertEquals(11, Grove(239.9, emptyList()).next); assertEquals(1, Grove(239.9, emptyList()).left(11)); assertEquals(listOf<Long>(), grove(listOf(course(1, "إكسل")), s.take(239)).done)
    }
    @Test fun theYearSoFar() {
        val first = day("2027-01-01"); val l = Life(books = listOf(Book(1, "أ", "", 100, 100, 0, Book.DONE, first, first + 9)), readings = listOf(Reading(1, 1, first + 9, 100))); val y = yearSoFar(All(done = (0L..19L).map { Done(1, first + it) }.toSet(), sessions = listOf(Session(1, first - 5, "x", 3600, true)), life = l), first + 19)
        assertEquals(20, y.active); assertEquals(1, y.books); assertEquals(100, y.pages); assertEquals("last year is not this year", 0, y.learned); assertEquals("reading is a day too", 1, All(life = Life(readings = listOf(Reading(1, 1, first, 5)))).activeDays); assertEquals(0, All(life = Life(focus = listOf(Focus(1, first, "x")))).activeDays)
    }
    @Test fun everyDayAndEveryMonth() {
        val d = Event(1, "دواء", sun, 0, 540, true, every = Event.DAY); assertTrue((0L..40L).all { d.on(sun + it) } && !d.on(sun - 1)); assertFalse(d.copy(until = sun + 3).on(sun + 4))
        val m = Event(2, "فواتير", day("2027-01-27"), 1, 960, true, every = Event.MONTH); assertTrue(m.on(day("2027-02-27")) && m.on(day("2027-12-27")) && !m.on(day("2027-02-26")) && !m.on(day("2026-12-27")))
        val z = m.copy(day = day("2027-01-31")); assertTrue("the last day of a shorter month", z.on(day("2027-02-28")) && z.on(day("2027-04-30")) && z.on(day("2027-03-31")) && !z.on(day("2027-03-30")) && z.on(day("2028-02-29")))
        assertEquals(day("2027-02-27"), m.after(day("2027-01-27"))); assertEquals(day("2027-01-27"), m.after(sun)); assertEquals(sun + 40, Event(3, "x", sun + 40, 0).after(sun)); assertNull(Event(3, "x", sun, 0).after(sun))
        assertEquals("the reminder of next month is already known", at("2027-02-27T15:30:00"), reminders(Life(listOf(m)), at("2027-01-28T10:00:00")).first().first); assertEquals("every day, four each", 4, reminders(Life(listOf(d)), at("2027-01-03T10:00:00")).count { it.third == eventMs(sun + 1, 540) })
        // carried and changed: what was stays
        val c = moved(d, sun + 5, sun + 5, 2); assertEquals(2, c.size); assertTrue(c[0].on(sun + 4) && !c[0].on(sun + 5) && c[1].on(sun + 5) && c[1].minute == 1200); val e = moved(m, day("2027-03-27"), day("2027-03-28"), 1); assertTrue(e[0].on(day("2027-02-27")) && !e[0].on(day("2027-03-27")) && e[1].on(day("2027-04-28")))
        assertEquals(listOf(true, true), changed(d, sun + 5, d.copy(day = sun + 5, every = Event.WEEK)).map { it.again }); assertFalse(stopped(d, sun + 5).on(sun + 5)); assertTrue(stopped(d, sun + 5).on(sun + 4))
    }
    /** Made for the 31st and touched in February, it is for the 31st again in March. */
    @Test fun the31stIsNotLost() {
        val z = Event(1, "إيجار", day("2027-01-31"), 1, 960, true, every = Event.MONTH); val feb = day("2027-02-28"); val l = changed(z, feb, z.copy(day = feb, minute = 1200, part = 2)); assertEquals(2, l.size)
        assertTrue(l[1].on(feb) && l[1].on(day("2027-03-31")) && !l[1].on(day("2027-03-28")) && l[1].on(day("2027-04-30"))); assertTrue(moved(z, feb, feb, 0)[1].on(day("2027-03-31"))); assertTrue("another day is his own choice", moved(z, feb, feb - 3, 0)[1].let { it.on(day("2027-03-25")) && !it.on(day("2027-03-31")) })
        val again = changed(l[1], day("2027-04-30"), l[1].copy(day = day("2027-04-30"), minute = 600, part = 0)); assertTrue(again[1].on(day("2027-05-31"))); assertEquals("only its name", 31, changed(l[1], day("2027-04-30"), l[1].copy(title = "x", day = day("2027-04-30")))[0].anchor)
    }
    /** Given a day in a later week, month or on a later day, it goes on as it is until then: nothing falls out, and nothing comes twice. */
    @Test fun aLaterDayBeginsLater() {
        val w = Event(1, "نادي", sun + 3, 2, 1200, again = true); val l = changed(w, sun + 3, w.copy(day = sun + 9)); assertEquals(2, l.size); assertTrue(l[0].on(sun + 3) && !l[0].on(sun + 10) && l[1].on(sun + 9) && l[1].on(sun + 16))
        val far = changed(w, sun + 10, w.copy(day = sun + 23)); assertEquals(listOf(3L, 10, 17, 23, 30), (0L..32L).filter { d -> far.any { it.on(sun + d) } })
        val back = changed(w, sun + 24, w.copy(day = sun + 16)); assertEquals("an earlier week, and not twice", listOf(3L, 10, 16, 23, 30), (0L..32L).filter { d -> back.any { it.on(sun + d) } })
        val d = Event(1, "دواء", sun, 0, 540, true, every = Event.DAY); val on = changed(d, sun + 5, d.copy(day = sun + 8, minute = 600)); assertTrue((0L..20L).all { x -> on.count { it.on(sun + x) } == 1 } && on[1].on(sun + 8) && !on[1].on(sun + 7)); val ago = changed(d, sun + 5, d.copy(day = sun + 2, minute = 600)); assertTrue((0L..20L).all { x -> ago.count { it.on(sun + x) } == 1 })
        val m = Event(1, "فواتير", day("2026-12-27"), 1, 960, true, every = Event.MONTH); val next = changed(m, day("2027-01-27"), m.copy(day = day("2027-02-25"))); assertTrue(next[0].on(day("2027-01-27")) && !next[0].on(day("2027-02-27")) && next[1].on(day("2027-02-25")) && next[1].on(day("2027-03-25")))
        val same = changed(m, day("2027-01-27"), m.copy(day = day("2027-01-25"))); assertTrue("in its own month it is carried", !same[0].on(day("2027-01-27")) && same[1].on(day("2027-01-25")))
    }
    /** What it is to go on as can be put right from the one that is still there, and does not come twice. */
    @Test fun theOneItGoesOnAs() {
        val m = Event(1, "فواتير", day("2026-12-27"), 1, 960, true, every = Event.MONTH); val seen = day("2027-01-27"); val l = changed(m, seen, m.copy(day = day("2027-02-25"))); val life = Life(l); assertEquals(l[1], life.next(l[0], seen)); assertNull("begun already", life.next(l[0], day("2027-02-25"))); assertNull(life.next(l[1], seen))
        val again = changed(l[0], seen, l[0].copy(day = day("2027-02-26")), life.next(l[0], seen)); assertEquals(l[0], again[0]); assertEquals(l[1].id, again[1].id); assertTrue(again[1].on(day("2027-02-26")) && !again[1].on(day("2027-02-25")) && again[1].on(day("2027-03-26")))
        assertEquals("its end is not pushed on", l[0].until, stopped(l[0], day("2027-03-10")).until)
        // another way of coming back: what he did stays where it was
        val w = changed(Event(1, "x", sun + 2, 0, 600, true, every = Event.MONTH), sun + 2, Event(1, "x", sun + 17, 0, 600, true, every = Event.WEEK)); assertTrue(w[0].on(sun + 2) && w[0].until == sun + 16 && w[1].on(sun + 17) && w[1].on(sun + 24)); val d = changed(Event(1, "x", sun + 3, 0, 600, true), sun + 3, Event(1, "x", sun + 5, 0, 600, true, every = Event.DAY)); assertTrue(d[0].on(sun + 3) && !d[0].on(sun + 10) && d[1].on(sun + 5) && d[1].on(sun + 6))
    }
    @Test fun whatTheQuietHoldsBack() {
        val q = Quiet(true, 8 * 60, 15 * 60); fun ev(h: Int) = Event(h.toLong(), "م$h", sun, 1, h * 60)
        val l = Life(listOf(ev(7), ev(9), ev(11), ev(14), ev(16))); assertEquals(listOf(9L, 11), held(l, at("2027-01-03T13:30:00"), q).map { it.id }); assertTrue(held(l, at("2027-01-03T15:30:00"), q).isEmpty() || !q.has(at("2027-01-03T15:30:00")))
        val e = Event(5, "x", sun, 0, 8 * 60 + 5); assertTrue("he heard it when he had asked for it", missed(Life(listOf(e)), at("2027-01-03T06:00:00"), q, listOf(Later(5, at("2027-01-03T08:05:00"), at("2027-01-03T08:04:30"), true))).isEmpty()); assertEquals("put off, but the phone was off", 1, missed(Life(listOf(e)), at("2027-01-03T06:00:00"), q, listOf(Later(5, at("2027-01-03T08:05:00"), at("2027-01-03T08:04:30")))).size)
        assertEquals("told already, or rang before these hours were set", listOf(14L), missed(l, at("2027-01-03T06:00:00"), q, since = at("2027-01-03T13:30:00")).values.flatten().map { it.id })
    }
    @Test fun wordsAndNumbers() {
        assertEquals(listOf("يوم كامل", "يومين كاملين", "3 أيام كاملة", "11 يوم كامل"), listOf(1, 2, 3, 11).map { fullDays(it) }); assertEquals("103 ساعات", time(103 * 3600)); assertEquals("100 ساعة و5 د", time(100 * 3600 + 300)); assertEquals("ساعتين", time(7200))
        assertEquals(listOf("هدف واحد قدامك", "تحقق هدفك"), listOf(0L, sun).map { com.imjeex.masar.ui.reached(listOf(Aim(1, "a", "", 0, doneDay = it))) })
    }
    /** What he adds, takes off or takes up again does not make the tree smaller. */
    @Test fun theTreeOnlyGrows() {
        val old = learn(sun, "قديم") + learn(sun + 1, "قديم"); assertEquals("learned before there was a list", 2.0, grove(listOf(course(1, "إكسل", sun + 5)), old).grown, 1e-9)
        val s = (0L until 220L).flatMap { learn(sun + it, "إكسل") }; val x = course(1, "إكسل", length = 220).copy(doneDay = sun + 219); assertEquals(1, grove(listOf(x), s).done.size)
        val up = listOf(x.copy(goneDay = x.doneDay + 1), x.copy(id = 2, day = sun + 230, doneDay = 0)); assertEquals("taken up again, the grown tree stays", grove(listOf(x), s), grove(up, s))
        val more = s + (0L until 30L).flatMap { learn(sun + 230 + it, "إكسل") }; val twice = listOf(up[0], up[1].copy(doneDay = sun + 259)); assertEquals("finished again it gives what is new", 220 + 22 + 30 + 3 - 240.0, grove(twice, more).grown, 1e-9)
        assertTrue(!up[0].finished && !up[0].open && up[1].open); assertEquals("what the question promises is what comes", listOf(22, 3), listOf(gift(x, listOf(x), s), gift(twice[1].copy(doneDay = 0), up, more))); assertEquals(250, learnedDays(twice[1], more))
    }
    @Test fun askedToBeRemindedLater() {
        val e = Event(1, "أسنان", sun, 2, 19 * 60); val start = at("2027-01-03T19:00:00"); fun r(now: String, asked: String) = reminders(Life(listOf(e)), at(now), later = listOf(Later(1, start, at(asked)))).map { ((it.first - at("2027-01-03T18:00:00")) / 1000).toInt() }
        assertEquals("not twice in one minute", listOf(40 * 60 + 20, 50 * 60, 59 * 60), r("2027-01-03T18:30:20", "2027-01-03T18:40:20")); assertEquals("after it has begun too", listOf(60 * 60 + 20), r("2027-01-03T18:50:20", "2027-01-03T19:00:20")); assertEquals("moved meanwhile", listOf(30, 40, 50, 59).map { it * 60 }, r("2027-01-03T18:00:00", "2027-01-03T18:05:00").filter { it >= 1800 })
        assertEquals("he asked for it himself, so it is heard", at("2027-01-03T18:40:20"), reminders(Life(listOf(e)), at("2027-01-03T18:30:20"), Quiet(true, 18 * 60 + 35, 23 * 60), listOf(Later(1, start, at("2027-01-03T18:40:20")))).single().first)
    }
    @Test fun theQuietHours() {
        val q = Quiet(true, 8 * 60, 15 * 60); fun ev(h: Int, m: Int = 0, loud: Boolean = false) = Event(h * 100L + m, "م$h", sun, 1, h * 60 + m, loud = loud)
        fun r(e: Event) = reminders(Life(listOf(e)), at("2027-01-03T06:00:00"), q).map { ((it.third - it.first) / 60_000).toInt() }
        fun miss(e: Event) = missed(Life(listOf(e)), at("2027-01-03T06:00:00"), q)
        assertEquals("asleep", emptyList<Int>(), r(ev(13))); assertEquals("unless he marked it", 4, r(ev(13, loud = true)).size); assertEquals(listOf(10, 1), r(ev(15, 10))); assertEquals("before they begin it still rings", listOf(30, 20, 10, 1), r(ev(8))); assertEquals("only what lies before them", listOf(30, 20), r(ev(8, 15)))
        assertEquals(mapOf(at("2027-01-03T15:00:00") to listOf(ev(13))), miss(ev(13))); assertTrue("he was told", miss(ev(8)).isEmpty() && miss(ev(13, loud = true)).isEmpty() && miss(ev(16)).isEmpty()); assertEquals("its last ones were not heard", at("2027-01-03T15:00:00"), miss(ev(8, 15)).keys.single()); assertEquals("just at their end", at("2027-01-03T15:00:00"), miss(ev(15)).keys.single()); assertEquals(emptyList<Int>(), r(ev(15))); assertEquals(listOf(1), r(ev(15, 1))); assertTrue(miss(ev(15, 1)).isEmpty()); assertTrue(missed(Life(listOf(ev(13)), setOf(EventDone(1300, sun))), at("2027-01-03T06:00:00"), q).isEmpty())
        val n = Quiet(true, 23 * 60, 7 * 60); assertTrue(n.has(at("2027-01-03T23:30:00")) && n.has(at("2027-01-03T02:00:00")) && !n.has(at("2027-01-03T07:00:00"))); assertEquals(at("2027-01-04T07:00:00"), n.end(at("2027-01-03T23:30:00"))); assertEquals(at("2027-01-03T07:00:00"), n.end(at("2027-01-03T02:00:00"))); assertFalse(Quiet(true, 60, 60).has(at("2027-01-03T01:00:00")) || Quiet(false, 0, 600).has(at("2027-01-03T01:00:00")))
    }
    @Test fun whatWaitsAfterThisWeek() {
        val t = day("2027-01-05"); fun a(vararg e: Event) = com.imjeex.masar.ui.ahead(Life(e.toList()), t)
        assertEquals(0, a(Event(1, "x", t + 2, 0), Event(2, "نادي", t, 0, again = true), Event(3, "دواء", t, 0, again = true, every = Event.DAY))); assertEquals(2, a(Event(1, "x", t + 20, 0), Event(2, "y", day("2027-03-01"), 0))); assertEquals("this month's bills", 1, a(Event(1, "فواتير", day("2026-12-27"), 0, again = true, every = Event.MONTH))); assertEquals("a weekly one that begins later", 1, a(Event(1, "نادي", t + 9, 0, again = true))); assertEquals("these have gone by", 0, a(Event(1, "فواتير", day("2027-01-04"), 0, again = true, every = Event.MONTH)))
    }
    @Test fun badgesAreEarned() { assertTrue(badges(All()).none { it.got }); val a = All(sessions = listOf(Session(1, 1, "x", 60, true))); assertEquals(listOf("أول شمعة"), badges(a).filter { it.got }.map { it.title }) }
    @Test fun theBackupHoldsIt() {
        val l = Life(listOf(Event(1, "نادي \"أ\"", sun, 2, 1200, true, 3, sun + 70, Event.MONTH, "content://settings/7", true, 31, 9)), setOf(EventDone(1, sun)), listOf(Focus(2, sun, "x", true)), listOf(Review(sun, "أ", "ب", "ج")), listOf(Book(3, "ك", "م", 300, 20, 4, 1, sun)), listOf(Reading(4, 3, sun, 20)), listOf(Journal(sun, "سطر\nسطر", "١", "", "٣")), listOf(Aim(5, "هدف", "book", 2, 9, 0)), listOf(Step(6, 5, "خطوة", true)), listOf(Sleep(7, 9)))
        val text = Backup.write(BackupData(emptyList(), emptyList(), emptyList(), emptyList(), Prefs(true, scene = 5, medals = setOf("candle:1"), quiet = true).rows(), Money(), l, listOf(Course(5, "كورس \"أ\"", "book", 30, sun, sun, sun + 9, 0)))); val r = Backup.read(text)!!; assertEquals(l, r.life); assertEquals(listOf(Course(5, "كورس \"أ\"", "book", 30, sun, sun, sun + 9, 0)), r.courses); assertEquals(setOf("candle:1"), Prefs.of(r.settings).medals); assertTrue(Prefs.of(r.settings).quiet); assertEquals(5, Prefs.of(r.settings).scene); assertEquals("a file of the second stage", Life(), Backup.read(JSONObject(text).apply { remove("life"); remove("courses"); put("version", 2) }.toString())!!.life)
        assertEquals(4, l.journal[0].lines)
    }
    @Test fun fiveViews() { val n = at("2027-01-05T12:00:00"); assertTrue(Light.view(4, n).night > .95f); assertEquals(1f, Light.view(5, n).rain); assertTrue(Light.view(2, n).night == 0f && Light.view(3, n).glow > .3f); assertTrue("a passing rain comes now and then", (0..59).count { d -> (0..23).any { Light.passing(at("2027-01-01T00:30:00") + d * 86_400_000L + it * 3_600_000L) } } in 4..20) }
    @Test fun names() { assertEquals("3 صفحات", pagesCount(3)); assertEquals("كتابين", booksCount(2)); assertEquals("بكرة", com.imjeex.masar.ui.dayName(sun + 1, sun)); assertEquals("\u200E1:05", Days.span(65)) }
}
