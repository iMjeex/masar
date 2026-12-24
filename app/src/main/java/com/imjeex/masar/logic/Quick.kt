package com.imjeex.masar.logic

import com.imjeex.masar.data.Money
import com.imjeex.masar.data.amount
import com.imjeex.masar.data.amountText
import kotlin.math.roundToLong

/** One thing read from a line like "قهوة 15 وبنزين 50". */
data class Quick(val name: String, val amount: Long, val back: Boolean = false)

object QuickAdd {
    private val noise = setOf("ريال", "ريالات", "ر.س", "رس", "ر", "sar", "sr", "بمبلغ", "مبلغ", "علي", "صرفت", "دفعت", "شريت", "اشتريت", "اليوم")
    private val returned = setOf("استرجاع", "استرداد", "مرتجع", "رجع", "رجعت", "رجعوا", "رجعولي", "رجعلي", "ارجاع", "استرجعت", "استرديت")
    private val numbers = mapOf("خمسه" to 5, "سته" to 6, "سبعه" to 7, "ثمانيه" to 8, "تسعه" to 9, "عشره" to 10, "خمسطعش" to 15, "عشرين" to 20, "ثلاثين" to 30, "اربعين" to 40, "خمسين" to 50, "ستين" to 60, "سبعين" to 70, "ثمانين" to 80, "تسعين" to 90,
        "ميه" to 100, "مئه" to 100, "ميتين" to 200, "ثلاثميه" to 300, "اربعميه" to 400, "خمسميه" to 500, "ستميه" to 600, "سبعميه" to 700, "ثمانميه" to 800, "تسعميه" to 900, "الفين" to 2000, "ثلاثه" to 3, "اربعه" to 4)
    private val thousand = setOf("الف", "الاف")

    /** Words that say what kind of thing it is, by the picture of the category they belong to. */
    private val words = mapOf(
        "coffee" to "قهوه شاهي شاي كوفي لاتيه كابتشينو اسبريسو موكا ماتشا كرك قهوتين كافيه بارنز ستاربكس دانكن",
        "food" to "مطعم مطاعم غداء غدا عشاء عشا فطور سحور وجبه برجر برقر بيتزا شاورما كبسه مندي بروست سندوتش سندويش ساندويتش فلافل سوشي هنقرستيشن جاهز كيتا البيك ماك ماكدونالدز كودو هرفي كنتاكي ايسكريم ايس كريم حلا وجبات",
        "basket" to "بقاله تموينات تموين سوبرماركت بنده العثيم الدانوب خبز حليب مويه مويا ماء عصير خضار فواكه لحم دجاج رز بيض زيتون سكر مقاضي",
        "car" to "سياره بنزين وقود ديزل زيت كفر كفرات بطاريه صيانه ورشه غسيل مواقف ساهر",
        "phone" to "اشتراك نتفلكس شاهد سبوتيفاي يوتيوب ايكلاود شحن رصيد جوال تطبيق لعبه بلايستيشن",
        "shirt" to "مغسله كوي ثوب ثياب ملابس",
    ).flatMap { (k, l) -> l.split(' ').map { same(it) to k } }.toMap()

    private fun bare(s: String): String = s.trim().lowercase().replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
    /** The same word however it was typed: أ and ا, ة and ه, with ال or without. */
    fun same(s: String): String = bare(s).split(' ').filter { it.isNotEmpty() }.joinToString(" ") { if (it.length > 4 && it.startsWith("ال")) it.drop(2) else it }

    /** A word, or a number when [value] is set. [price]: it was written with ب. */
    private class Bit(val text: String, val value: Double? = null, val price: Boolean = false)

    fun read(text: String): List<Quick> {
        val clean = text.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); in '۰'..'۹' -> '0' + (it - '۰'); '٫' -> '.'; '٬' -> ','; else -> it } }.joinToString("").replace("﷼", " ريال ")
            .replace(Regex("(?<=\\d)[,،](?=\\d{3}(?!\\d))"), "").replace(Regex("(?<=\\d)[,،](?=\\d{1,2}(?!\\d))"), ".")     // 2,500 is thousands; 15,5 is a half
            .replace(Regex("(?<=[\\u0621-\\u0652])(?=\\d)|(?<=\\d)(?=[\\u0621-\\u0652])"), " ").replace(Regex("[,،؛\\n+]"), " | ")
        // each part holds one thing, or a few said without anything between them
        val parts = arrayListOf(ArrayList<Bit>()); var by = false; var spelled = false; val digits = clean.any { it in '0'..'9' }     // "مية 5" is water, "مية" alone may be a hundred
        fun part() = parts.last()
        fun cut() { if (part().any { it.value != null }) parts += ArrayList<Bit>() }
        fun add(v: Double, t: String) { part() += Bit(t, v, by); by = false }
        for (raw in clean.split(' ').filter { it.isNotBlank() }) {
            val w = raw.trim('.', ':', '(', ')'); val b = bare(w); val last = part().lastOrNull(); val said = if (digits) null else numbers[b] ?: numbers[b.removePrefix("و")]
            when {
                b == "|" || b == "-" || b == "و" || b.isEmpty() -> cut()
                b == "ب" -> by = true
                Regex("\\d+(\\.\\d+)*").matches(w) && w.substringBefore('.').length <= 7 -> { add(amount(amountText(w)) / 100.0, w); spelled = false }
                b in thousand && last?.value != null -> { part()[part().size - 1] = Bit(last.text + " " + w, last.value * 1000, last.price); spelled = true }
                said != null || (!digits && b in thousand) -> { val v = (said ?: 1000).toDouble()     // "ألف وخمسمية" is one number
                    if (spelled && last?.value != null && b.startsWith("و")) part()[part().size - 1] = Bit(last.text + " " + w, last.value + v, last.price) else { if (b.startsWith("و")) cut(); add(v, w) }; spelled = true }
                b in noise -> {}
                else -> {
                    // "وبنزين" after another thing is "بنزين", but "وجبة" stays
                    val new = w.startsWith("و") && same(w) !in QuickAdd.words && part().any { it.value != null } && (same(w.drop(1)) in QuickAdd.words || w.length > 3)
                    if (new) cut(); part() += Bit(if (new) w.drop(1) else w); by = false; spelled = false
                }
            }
        }
        val out = ArrayList<Quick>(); val waiting = ArrayList<Bit>()     // words whose number comes in the next part
        fun put(l: List<Bit>, price: Bit) {
            val back = l.any { same(it.text) in returned }; val h = (price.value!! * 100).roundToLong()
            if (h > 0) out += Quick(l.filter { it !== price && !(back && (same(it.text) in returned || bare(it.text) in setOf("لي", "من"))) }.joinToString(" ") { it.text }, h, back)
        }
        for (p in parts) {
            val l = waiting + p; waiting.clear(); val n = l.filter { it.value != null }
            when {
                n.isEmpty() -> waiting += l
                n.size == 1 -> put(l, n[0])
                n.size == l.size -> n.forEach { put(listOf(it), it) }
                // "15 قهوة 50 بنزين"
                l[0].value != null && l.last().value == null && n.all { it.price == n[0].price } -> { val at = l.indices.filter { l[it].value != null } + l.size; at.zipWithNext { i, j -> put(l.subList(i, j), l[i]) } }
                // "3 قهوة ب45", "ايفون 17 4500", "قهوة 15 بنزين 50": the price is the one with ب, else the last before new words
                else -> { var from = 0; val marked = n.any { it.price }
                    l.forEachIndexed { i, x -> if (x.value != null && (x.price || (!marked && l.getOrNull(i + 1)?.value == null && l.subList(from, i).any { it.value == null }))) { put(l.subList(from, i + 1), x); from = i + 1 } } }
            }
        }
        return out
    }

    /** Where it belongs: as he put it the last time, else by the names of his own categories, else by what the word means. */
    fun place(name: String, m: Money): Pair<Long, Long>? {
        val n = same(name); val cats = m.categories; val open = cats.map { it.id }.toSet(); val items = m.everyItem.filter { !it.hidden && it.category in open }
        if (n.isNotEmpty()) {
            m.spends.lastOrNull { same(it.note) == n && it.category in open && (it.item == 0L || items.any { i -> i.id == it.item }) }?.let { return it.category to it.item }
            val said = n.split(' ')
            fun of(name: String) = same(name).split(' ')
            items.firstOrNull { of(it.name).let { w -> w == said || said.containsAll(w) } }?.let { return it.category to it.id }
            cats.firstOrNull { c -> said.any { w -> w.length > 2 && w in of(c.name).map { it.removePrefix("و") } } }?.let { return it.id to 0L }
            if (said.size == 1) items.firstOrNull { n.length > 2 && n in of(it.name) }?.let { return it.category to it.id }     // "زيت" is "تغيير زيت"; "زيت زيتون" is not
            said.asReversed().firstNotNullOfOrNull { w -> words[w] }?.let { k -> cats.firstOrNull { it.icon == k } }?.let { return it.id to 0L }
        }
        return (cats.firstOrNull { it.icon == "package" } ?: cats.lastOrNull())?.let { it.id to 0L }
    }
}
