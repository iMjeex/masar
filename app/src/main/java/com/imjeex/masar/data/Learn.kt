package com.imjeex.masar.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.math.ceil

/** Something he learns: a course with an end, or a field without one. Its sessions are known by its [name].
 *  [length]: the days of learning it should take, 0 when he gave none. [day]: it counts for the day's learning from here on. [since]: its own days are counted from here. [doneDay]: finished; [goneDay]: taken off the list. */
@Entity(tableName = "course")
data class Course(@PrimaryKey val id: Long, val name: String, val icon: String, val length: Int, val day: Long, val since: Long, val doneDay: Long = 0, val goneDay: Long = 0) {
    val open get() = doneDay == 0L && goneDay == 0L
    /** Finished, and not taken up again. */
    val finished get() = doneDay > 0L && goneDay == 0L
    fun on(d: Long) = d >= day && (doneDay == 0L || d <= doneDay) && (goneDay == 0L || d < goneDay)
    fun has(s: Session) = s.field == name && s.day >= since && (doneDay == 0L || s.day <= doneDay)
}

/** Whole days of learning at which the tree takes its next shape. With the last one it is grown, and a new seed is planted beside it. */
val shapeDays = listOf(0, 3, 7, 14, 25, 40, 60, 85, 115, 150, 190, 240)
val shapeNames = listOf("بذرة نابتة", "نبتة", "شتلة", "شتلة مورقة", "شجيرة", "شجيرة كثيفة", "شجرة صغيرة", "شجرة", "شجرة كبيرة", "شجرة ممتدة", "عرعرة", "عرعرة معمّرة")

/** His trees. [grown]: what the one growing now has had, in whole days. [done]: the days on which the ones before it were grown. */
data class Grove(val grown: Double, val done: List<Long>) {
    /** All that his trees have had. */
    val total get() = grown + shapeDays.last() * done.size.toDouble()
    val shape = shapeDays.indexOfLast { grown + EPS >= it }.coerceIn(0, shapeDays.size - 1)
    /** Whole days still to go until shape [i]. */
    fun left(i: Int): Int = ceil(shapeDays[i] - grown - EPS).toInt().coerceAtLeast(0)
    val next = (shape + 1).coerceAtMost(shapeDays.size - 1)
    /** The way from this shape to the next, 0..1. */
    val way: Float = ((grown - shapeDays[shape]) / (shapeDays[next] - shapeDays[shape]).coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    companion object { const val EPS = 1e-6 }
}

/** The days on which a course was learned to the end of a session. */
fun learnedDays(x: Course, sessions: List<Session>): Int = sessions.filter { it.candle && x.has(it) }.map { it.day }.distinct().size
/** What finishing a course gives the tree: a day for every ten it took, and one at least; nothing for a course never begun. */
fun reward(x: Course, sessions: List<Session>): Int = learnedDays(x, sessions).let { if (it == 0) 0 else maxOf(1, it / 10) }

/** What finishing [x] gives beyond what it gave the time before, if it was taken up again. */
fun gift(x: Course, courses: List<Course>, sessions: List<Session>): Int = maxOf(0, reward(x, sessions) - (courses.filter { it.id != x.id && it.name == x.name && it.since == x.since && it.doneDay > 0 && (x.doneDay == 0L || it.doneDay < x.doneDay) }.maxOfOrNull { reward(it, sessions) } ?: 0))

/** Every day gives the share of its courses that was finished; the whole of them is a whole day. What he learned while nothing was on his list is whole too.
 *  [base]: what is taken off since he began the tree anew. [kept]: the days of grown trees that are counted in it already. */
fun grove(courses: List<Course>, sessions: List<Session>, base: Double = 0.0, kept: List<Long> = emptyList()): Grove {
    val lit = sessions.filter { it.candle }.groupBy({ it.day }, { it.field }).mapValues { it.value.toSet() }; val ends = courses.filter { it.doneDay > 0 }.sortedBy { it.doneDay }
    val gifts = ends.map { it.doneDay to gift(it, courses, sessions) }
    var sum = -base; val done = kept.toMutableList()
    (lit.keys + ends.map { it.doneDay }).distinct().sorted().forEach { d ->
        val on = courses.filter { it.on(d) }; val names = lit[d].orEmpty()
        sum += if (on.isEmpty()) (if (names.isEmpty()) 0.0 else 1.0) else on.count { it.name in names || it.doneDay == d }.toDouble() / on.size
        gifts.forEach { (day, n) -> if (day == d) sum += n }
        while (sum - shapeDays.last() * done.size + Grove.EPS >= shapeDays.last()) done += d
    }
    return Grove((sum - shapeDays.last() * done.size).coerceAtLeast(0.0), done)
}

fun fullDays(n: Int) = if (n == 1) "يوم كامل" else if (n == 2) "يومين كاملين" else if (n % 100 in 3..10) "$n أيام كاملة" else "$n يوم كامل"

/** A medal: earned for something the app counts, or made for a course he wrote himself. [how]: what it is for. */
data class Badge(val key: String, val title: String, val pic: String, val now: Int, val need: Int, val how: String) { val got get() = now >= need }
/** Everything medals are given for, as it stands in his records. */
fun counts(all: All): Map<String, Int> = all.life.let { l -> mapOf("candle" to all.sessions.count { it.candle }, "course" to all.courses.filter { it.doneDay > 0 }.distinctBy { it.name to it.since }.size, "hours" to all.sessions.sumOf { it.seconds } / 3600, "days" to all.everyActiveDay.size,
    "book" to l.books.count { it.state == Book.DONE }, "good" to l.journal.sumOf { it.goods.size }, "week" to l.reviews.size, "goal" to l.aims.count { it.doneDay > 0 }, "debt" to all.money.plans.count { it.kind == Due.DEBT && !it.hidden && it.target > 0 && all.money.reached(it) >= it.target }) }
fun badges(all: All): List<Badge> {
    val counted = counts(all).mapValues { (k, n) -> (n - (all.prefs.base[k] ?: 0)).coerceAtLeast(0) }
    fun set(pic: String, how: String, vararg l: Pair<Int, String>) = l.map { (n, title) -> Badge("$pic:$n", title, pic, counted.getValue(pic), n, how) }
    return set("candle", "كل جلسة تعلّم تكملها لآخرها تضوي شمعة، وكل شمعة تنحسب هنا.", 1 to "أول شمعة", 25 to "25 شمعة", 100 to "100 شمعة") +
        set("course", "كل كورس تقول في التعلّم إنك خلصته ينحسب هنا.", 1 to "أول كورس", 3 to "3 كورسات", 5 to "5 كورسات", 10 to "10 كورسات") +
        set("hours", "مجموع وقتك في جلسات التعلّم، بكل مجالاتك.", 10 to "10 ساعات تعلّم", 50 to "50 ساعة تعلّم") +
        set("days", "يوم الإنجاز هو أي يوم سويت فيه شي واحد على الأقل: عادة، أو جلسة تعلّم، أو قراءة، أو يوميات، أو نشاط من أسبوعك.", 7 to "7 أيام إنجاز", 30 to "30 يوم إنجاز", 100 to "100 يوم إنجاز", 200 to "200 يوم إنجاز") +
        set("book", "كل كتاب تخلصه ويوقف على رفّك.", 1 to "أول كتاب", 5 to "5 كتب", 12 to "12 كتاب") +
        set("good", "من «نِعَم يومك» في الصفحة الرئيسية. كل نعمة تكتبها تنحسب وحدة.", 30 to "30 نعمة") +
        set("week", "زر «راجع أسبوعك» تحت جدول الأسبوع. كل أسبوع تكتب مراجعته ينحسب.", 4 to "4 مراجعات أسبوع") +
        set("goal", "لما تحقق هدف من لوحة أهدافك.", 1 to "هدف تحقق") +
        set("debt", "لما تسدد دين كامل من شاشة الميزانية.", 1 to "دين انتهى")
}
/** Everything he has earned until now, by its key: medals, finished courses and grown trees. */
fun earned(all: All): List<String> = badges(all).filter { it.got }.map { it.key } + all.courses.filter { it.finished && all.prefs.base["of:${it.id}"] == null }.map { "of:${it.id}" } + all.grove.done.indices.map { "tree:$it" } +
    all.habits.flatMap { h -> val n = all.medalDays(h); stations.filter { n >= it }.map { "habit:${h.id}:$it" } }
