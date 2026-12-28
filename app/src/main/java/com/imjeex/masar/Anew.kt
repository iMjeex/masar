package com.imjeex.masar

import com.imjeex.masar.data.*
import java.io.File

/** What he can begin anew, each by itself. */
enum class Anew(val title: String) {
    MEDALS("الميداليات"), TREE("الشجرة"), DAYS("أيام الإنجاز وعلامات العادات"), CANDLES("الشموع ودقائق التعلّم"), COURSES("الكورسات المنتهية"),
    PLACES("وين وصلت في كتبك"), MARKS("تظليل كتبك وملاحظاتها ومفرداتها"), MOODS("المزاج"), DIARY("اليوميات");

    /** How much of it there is now, in words; null when there is nothing. */
    fun held(all: All): String? {
        val l = all.life
        fun n(x: Int, one: String, two: String, few: String, many: String) = when { x == 0 -> null; x == 1 -> one; x == 2 -> two; x % 100 in 3..10 -> "$x $few"; else -> "$x $many" }
        return when (this) {
            MEDALS -> medals(all).let { if (it == 0 && counts(all).none { (k, x) -> x > (all.prefs.base[k] ?: 0) } && all.habits.none { h -> all.medalDays(h) > 0 }) null else if (it == 0) "ما أخذت شي للحين، بس فيه تقدّم" else n(it, "ميدالية وحدة", "ميداليتين", "ميداليات", "ميدالية") }
            TREE -> all.grove.let { g -> if (g.total < Grove.EPS) null else shapeNames[g.shape] + (n(g.done.size, "، ومعها شجرة مكتملة", "، ومعها شجرتين مكتملتين", "أشجار مكتملة", "شجرة مكتملة")?.let { if (it.startsWith("،")) it else "، ومعها $it" } ?: "") }
            DAYS -> if (all.done.isEmpty() && all.activeDays == 0) null else "${days(all.activeDays)}، و${n(all.done.size, "علامة وحدة", "علامتين", "علامات", "علامة") ?: "بدون علامات"}"
            CANDLES -> if (all.sessions.isEmpty()) null else listOfNotNull(n(all.sessions.count { it.candle }, "شمعة وحدة", "شمعتين", "شموع", "شمعة"), time(all.sessions.sumOf { it.seconds })).joinToString("، ")
            COURSES -> n(all.courses.count { it.finished }, "كورس واحد يرجع لمجالاتك", "كورسين يرجعون لمجالاتك", "كورسات ترجع لمجالاتك", "كورس ترجع لمجالاتك")
            PLACES -> n(l.books.count { it.page > 0 || it.state != Book.WANT }, "كتاب واحد", "كتابين", "كتب", "كتاب") ?: if (l.readings.isEmpty()) null else "صفحات قريتها"
            MARKS -> n(l.marks.size + l.words.size + l.books.count { it.nail != null }, "علامة وحدة", "علامتين", "علامات", "علامة")
            MOODS -> n(all.moods.size, "يوم واحد", "يومين", "أيام", "يوم")
            DIARY -> n(l.journal.count { !it.empty }, "يوم واحد", "يومين", "أيام", "يوم")
        }
    }
    companion object { fun medals(all: All) = earned(all).count { !it.startsWith("tree:") } }
}

private val App.kept get() = File(filesDir, "before_anew.json")
/** When what is kept from before the last time was kept, or 0. */
fun App.keptAt(): Long = kept.let { if (it.exists()) it.lastModified() else 0 }

/** Begins what is in [which] anew. All of it is kept in a file first, and nothing is touched when that fails. What he did not choose stays as he saw it, also where it is counted from what goes. */
suspend fun App.beginAnew(which: Set<Anew>): Boolean {
    if (which.isEmpty() || !runCatching { val text = backup(); val f = File(filesDir, "before_anew.tmp"); f.writeText(text); check(Backup.read(f.readText()) != null); kept.delete(); check(f.renameTo(kept)) }.isSuccess) return false
    write {
        val was = allNow(); db.wipe(which)
        val p = was.prefs; val now = allNow().let { it.copy(prefs = p) }; val fresh = Anew.MEDALS in which
        val raw = counts(was) + was.everyHabit.associate { "habit:${it.id}" to was.daysOf(it) }; val left = counts(now) + now.everyHabit.associate { "habit:${it.id}" to now.daysOf(it) }
        val base = left.mapValues { (k, n) -> if (fresh) n else n - (raw.getValue(k) - (p.base[k] ?: 0)).coerceAtLeast(0) }.toMutableMap()
        base["active"] = now.everyActiveDay.size - if (Anew.DAYS in which) 0 else was.activeDays
        val over = now.courses.filter { it.finished }.map { "of:${it.id}" }; over.filter { fresh || it in p.base }.forEach { base[it] = 1 }
        val tree = Anew.TREE in which; val had = grove(now.courses, now.sessions).total
        val q = p.copy(base = base.filterValues { it != 0 }, treeBase = had - if (tree) 0.0 else was.grove.total, treesKept = if (tree) emptyList() else was.grove.done)
        val have = earned(now.copy(prefs = q)).toSet(); prefs { it.copy(base = q.base, treeBase = q.treeBase, treesKept = q.treesKept, medals = it.medals.orEmpty().filter { k -> k in have }.toSet()) }
    }.join()
    return true
}
/** Everything as it was before the last time he began something anew. */
suspend fun App.takeBack(): Boolean { val b = runCatching { Backup.read(kept.readText()) }.getOrNull() ?: return false; restore(b); kept.delete(); return true }
