package com.imjeex.masar.data

import org.json.JSONArray

/** At most [n] letters on one line, and never half of an emoji: half a letter spoils what is stored after it. */
fun String.cut(n: Int): String = replace('\n', ' ').let { if (it.length > n && it[n - 1].isHighSurrogate()) it.take(n - 1) else it.take(n) }

/** A learning session that is going on. It is told by the clock, so it goes on when the app is closed. */
data class Run(val startedAt: Long, val field: String, val total: Int, val endAt: Long, val pausedLeft: Int? = null) {
    fun left(now: Long): Int = pausedLeft ?: ((endAt - now + 999) / 1000).toInt().coerceIn(0, total)
}

/** He asked to be reminded again: of what, which time of it, and when; and whether that has been done. */
data class Later(val event: Long, val start: Long, val at: Long, val told: Boolean = false)

data class Prefs(
    val onboarded: Boolean = false,
    val name: String = "",
    /** Minutes after midnight. */
    val wake: Int = 7 * 60,
    val dayStart: Int = 0,
    val sessionMinutes: Int = 25,
    /** What he learns, as an older version kept it, and as the first opening hands it over; it is made into courses at once. */
    val fields: List<String> = emptyList(),
    /** Whole riyals; 0 = not given. */
    val salary: Long = 0,
    val budget: Long = 0,
    /** 0 = with the sun, 1 = light, 2 = dark. */
    val look: Int = 0,
    val run: Run? = null,
    /** The day of the month the salary comes. */
    val payday: Int = 27,
    /** Which set of ready categories he has. */
    val kinds: Int = 1,
    /** 0 = with the real sky; 1 dawn, 2 morning, 3 golden afternoon, 4 night, 5 rain. */
    val scene: Int = 0,
    /** When he said he goes to sleep; 0 = awake. */
    val asleepAt: Long = 0,
    /** The version whose changes his settings have had. */
    val ver: Int = 0,
    /** The medals he has been shown; null before they were counted for the first time. */
    val medals: Set<String>? = null,
    /** Hours in which no appointment rings. */
    val quiet: Boolean = false,
    val quietFrom: Int = 8 * 60,
    val quietTo: Int = 15 * 60,
    /** Until when what he missed in them has been told. */
    val summed: Long = 0,
    /** From when these hours are as they are: what began before has rung, or has been told. */
    val since: Long = 0,
    val later: List<Later> = emptyList(),
    /** When the day begins at midnight for him, who came from a version in which it began at three; 0 when that is behind him. */
    val turn: Long = 0,
    /** The last month whose summary he has opened, by its first day. */
    val summary: Long = 0,
    /** The clock with 24 hours. */
    val h24: Boolean = false,
    /** He is trying the money out until the first salary is entered; then what was tried is thrown away, once. */
    val trial: Boolean = false,
    /** The salary and what is left of it are covered, as banks do. */
    val hide: Boolean = false,
    /** What is not counted any more, or still is although its record is gone, since he began something anew: by the key of its count. */
    val base: Map<String, Int> = emptyMap(),
    /** The same for the tree, in whole days of learning; and the grown trees whose days are gone. */
    val treeBase: Double = 0.0,
    val treesKept: List<Long> = emptyList(),
    /** Until when his appointments have been told; 0 before that was kept. */
    val rung: Long = 0,
) {
    fun rows(): List<Setting> = listOf(
        Setting("onboarded", "$onboarded"), Setting("name", name), Setting("wake", "$wake"), Setting("dayStart", "$dayStart"),
        Setting("sessionMinutes", "$sessionMinutes"), Setting("fields", JSONArray(fields).toString()),
        Setting("salary", "$salary"), Setting("budget", "$budget"), Setting("look", "$look"), Setting("payday", "$payday"), Setting("kinds", "$kinds"), Setting("scene", "$scene"), Setting("asleepAt", "$asleepAt"),
        Setting("ver", "$ver"), Setting("medals", medals?.let { JSONArray(it.sorted()).toString() } ?: ""), Setting("quiet", "$quiet"), Setting("quietFrom", "$quietFrom"), Setting("quietTo", "$quietTo"), Setting("summed", "$summed"), Setting("since", "$since"), Setting("later", later.joinToString(";") { "${it.event},${it.start},${it.at},${if (it.told) 1 else 0}" }), Setting("turn", "$turn"), Setting("summary", "$summary"), Setting("h24", "$h24"), Setting("trial", "$trial"), Setting("hide", "$hide"),
        Setting("base", base.entries.joinToString(";") { "${it.key}=${it.value}" }), Setting("treeBase", "$treeBase"), Setting("treesKept", treesKept.joinToString(",")), Setting("rung", "$rung"),
        Setting("run", run?.let { JSONArray(listOf(it.startedAt, it.field, it.total, it.endAt, it.pausedLeft ?: -1)).toString() } ?: ""),
    )

    companion object {
        fun of(rows: List<Setting>): Prefs {
            val m = rows.associate { it.name to it.value }; val d = Prefs()
            fun int(k: String, or: Int, range: IntRange) = m[k]?.toIntOrNull()?.takeIf { it in range } ?: or
            return Prefs(
                m["onboarded"] == "true", m["name"].orEmpty(), int("wake", d.wake, 0..1439), int("dayStart", d.dayStart, 0..1439),
                int("sessionMinutes", d.sessionMinutes, 5..180),
                runCatching { JSONArray(m["fields"]).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(emptyList()),
                m["salary"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0, m["budget"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0, int("look", 0, 0..2),
                runCatching { JSONArray(m["run"]).let { a -> Run(a.getLong(0), a.getString(1), a.getInt(2), a.getLong(3), a.getInt(4).takeIf { it >= 0 }) } }.getOrNull(), int("payday", d.payday, 1..31), int("kinds", 1, 1..9), int("scene", 0, 0..5), m["asleepAt"]?.toLongOrNull() ?: 0,
                int("ver", 0, 0..99), m["medals"]?.takeIf { it.isNotEmpty() }?.let { runCatching { JSONArray(it).let { a -> List(a.length()) { i -> a.getString(i) }.toSet() } }.getOrNull() },
                m["quiet"] == "true", int("quietFrom", d.quietFrom, 0..1439), int("quietTo", d.quietTo, 0..1439), m["summed"]?.toLongOrNull() ?: 0, m["since"]?.toLongOrNull() ?: 0,
                m["later"].orEmpty().split(";").mapNotNull { x -> x.split(",").mapNotNull { it.toLongOrNull() }.takeIf { it.size == 4 }?.let { Later(it[0], it[1], it[2], it[3] == 1L) } }, m["turn"]?.toLongOrNull() ?: 0, m["summary"]?.toLongOrNull() ?: 0, m["h24"] == "true", m["trial"] == "true", m["hide"] == "true",
                m["base"].orEmpty().split(";").mapNotNull { x -> x.substringAfterLast("=", "").toIntOrNull()?.let { x.substringBeforeLast("=") to it } }.toMap(), m["treeBase"]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0, m["treesKept"].orEmpty().split(",").mapNotNull { it.toLongOrNull() }, m["rung"]?.toLongOrNull() ?: 0,
            )
        }
    }
}

/** Everything the screens show, read together so they never disagree. */
data class All(
    val ready: Boolean = false,
    val prefs: Prefs = Prefs(),
    val everyHabit: List<Habit> = emptyList(),
    val done: Set<Done> = emptySet(),
    val sessions: List<Session> = emptyList(),
    val moods: List<Mood> = emptyList(),
    val money: Money = Money(),
    val life: Life = Life(),
    val courses: List<Course> = emptyList(),
    /** What he chose for his books and for reading. */
    val read: ReadPrefs = ReadPrefs(),
    /** A book he only looks into, with what he marked in it: it is not part of his life here. */
    val aside: Life = Life(),
) {
    val habits: List<Habit> = everyHabit.filter { !it.hidden }

    /** Days on which something was done. A missed day takes nothing away: the count waits and goes on. */
    val everyActiveDay: Set<Long> = (done.map { it.day } + sessions.map { it.day }).toSet() + life.activeDays(prefs.dayStart)
    val activeDays: Int = (everyActiveDay.size - (prefs.base["active"] ?: 0)).coerceAtLeast(0)
    /** What he is learning now. */
    val learning: List<Course> = courses.filter { it.open }
    /** His books, for the screens in which he reads. */
    val library: Shelves by lazy { Shelves(ready, life.books, life.shelves, life.marks + aside.marks, life.words + aside.words, read, aside.books) }
    val grove: Grove by lazy { grove(courses, sessions, prefs.treeBase, prefs.treesKept) }
    /** How many times each was finished on a day. */
    fun times(day: Long): Map<String, Int> = sessions.filter { it.day == day && it.candle }.groupingBy { it.field }.eachCount()

    fun isDone(h: Habit, day: Long) = Done(h.id, day) in done
    fun doneOn(day: Long): Int = habits.count { isDone(it, day) }
    fun daysOf(h: Habit): Int = done.count { it.habitId == h.id }
    /** The days of a habit that count for its medals. */
    fun medalDays(h: Habit): Int = (daysOf(h) - (prefs.base["habit:${h.id}"] ?: 0)).coerceAtLeast(0)
    fun candles(day: Long): Int = sessions.count { it.day == day && it.candle }
    fun mood(day: Long): Mood? = moods.lastOrNull { it.day == day }

    /** Seconds learned per field over the seven days that end with [today], most first. */
    fun week(today: Long): List<Pair<String, Int>> = sessions.filter { it.day in today - 6..today }
        .groupBy { it.field }.map { (f, l) -> f to l.sumOf { it.seconds } }.sortedByDescending { it.second }
}

/** "ساعتين و5 د" */
fun time(seconds: Int): String {
    val m = seconds / 60; val h = m / 60; val r = m % 60
    val hs = when (h) { 0 -> ""; 1 -> "ساعة"; 2 -> "ساعتين"; else -> if (h % 100 in 3..10) "$h ساعات" else "$h ساعة" }
    return when { h == 0 -> "$r د"; r == 0 -> hs; else -> "$hs و$r د" }
}
/** Minutes as a length: from an hour up it is said in hours and minutes. */
fun length(minutes: Int) = if (minutes < 60) minutes(minutes) else time(minutes * 60)
private fun count(n: Int, one: String, two: String, few: String, many: String) = when { n == 1 -> one; n == 2 -> two; n % 100 in 3..10 -> "$n $few"; else -> "$n $many" }
fun days(n: Int) = if (n == 0) "0 يوم" else count(n, "يوم واحد", "يومين", "أيام", "يوم")
fun candles(n: Int) = if (n == 0) "0 شمعة" else count(n, "شمعة وحدة", "شمعتين", "شمعات", "شمعة")
fun habitsCount(n: Int) = if (n == 0) "بدون عادات" else count(n, "عادة وحدة", "عادتين", "عادات", "عادة")
fun doneCount(n: Int) = if (n == 0) "بدون إنجازات" else count(n, "إنجاز واحد", "إنجازين", "إنجازات", "إنجاز")
fun sessionsCount(n: Int) = if (n == 0) "بدون جلسات" else count(n, "جلسة وحدة", "جلستين", "جلسات", "جلسة")
fun minutes(n: Int) = count(n, "دقيقة", "دقيقتين", "دقايق", "دقيقة")
