package com.imjeex.masar.logic

import com.imjeex.masar.data.Money
import com.imjeex.masar.data.amount
import com.imjeex.masar.data.amountText

/** One thing read from a line like "قهوة 15 وبنزين 50". */
data class Quick(val name: String, val amount: Long, val back: Boolean = false)

object QuickAdd {
    private val number = Regex("^(?:و|ب|بـ)?([0-9][0-9.,]*)(?:ريال|ريالات|ر\\.?س\\.?|ر)?$")
    private val noise = setOf("ريال", "ريالات", "ر.س", "رس", "ب", "بـ", "و", "بمبلغ", "على")
    private val returned = setOf("استرجاع", "استرداد", "مرتجع", "رجع", "رجعت", "رجعوا", "ارجاع")

    /** Words that say what kind of thing it is, by the picture of the category they belong to. */
    private val words = mapOf(
        "coffee" to "قهوه شاهي شاي كوفي لاتيه كابتشينو اسبريسو موكا ماتشا كرك كافيه بارنز ستاربكس دانكن",
        "food" to "مطعم مطاعم غداء غدا عشاء عشا فطور سحور وجبه برجر برقر بيتزا شاورما كبسه مندي بروست سندوتش سندويش ساندويتش فلافل سوشي هنقرستيشن جاهز كيتا البيك ماك كنتاكي ايسكريم حلا",
        "basket" to "بقاله بقاله تموينات تموين سوبرماركت بنده العثيم الدانوب خبز حليب مويه مويا ماء عصير خضار فواكه لحم دجاج رز بيض مقاضي",
        "car" to "سياره بنزين ديزل زيت كفر كفرات بطاريه صيانه ورشه غسيل مواقف ساهر",
        "phone" to "اشتراك نتفلكس شاهد سبوتيفاي يوتيوب ايكلاود شحن رصيد جوال تطبيق لعبه بلايستيشن",
        "shirt" to "مغسله كوي ثوب ثياب ملابس",
    ).flatMap { (k, l) -> l.split(' ').map { it to k } }.toMap()

    /** The same word however it was typed: أ and ا, ة and ه, with ال or without. */
    fun same(s: String): String = s.trim().lowercase().replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي').split(' ').filter { it.isNotEmpty() }.joinToString(" ") { if (it.length > 4 && it.startsWith("ال")) it.drop(2) else it }

    fun read(text: String): List<Quick> {
        val out = ArrayList<Quick>(); var said = ArrayList<String>(); var held: Long? = null     // held: a number that came before its words
        fun put(a: Long) {
            val back = said.any { same(it) in returned }; if (a > 0) out += Quick(said.filter { same(it) !in returned }.joinToString(" ").trim(), a, back); said = ArrayList()
        }
        for (raw in text.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); in '۰'..'۹' -> '0' + (it - '۰'); '٫' -> '.'; '،', '\n', '+' -> ' '; else -> it } }.joinToString("").split(' ').filter { it.isNotBlank() }) {
            val n = number.matchEntire(raw.trim(',', '.'))?.groupValues?.get(1)?.replace(",", "")
            if (n != null) {
                val a = amount(amountText(n)); val h = held
                if (h != null) { put(h); held = a } else if (said.isNotEmpty()) put(a) else held = a
            } else if (raw !in noise) {
                // "وبنزين" after another thing is "بنزين", but "وجبة" stays
                val w = if (said.isEmpty() && (out.isNotEmpty() || held != null) && raw.startsWith("و") && raw.length > 3 && same(raw) !in words) raw.drop(1) else raw
                said += w
            }
        }
        held?.let { put(it) }; return out
    }

    /** Where it belongs: as he put it the last time, else by the names of his own categories, else by what the word means. */
    fun place(name: String, m: Money): Pair<Long, Long>? {
        val n = same(name); val cats = m.categories; val open = cats.map { it.id }.toSet(); val items = m.everyItem.filter { !it.hidden && it.category in open }
        if (n.isNotEmpty()) {
            m.spends.lastOrNull { same(it.note) == n && it.category in open && (it.item == 0L || items.any { i -> i.id == it.item }) }?.let { return it.category to it.item }
            val said = n.split(' ')
            items.firstOrNull { same(it.name) == n || said.any { w -> w.length > 2 && w in same(it.name).split(' ') } }?.let { return it.category to it.id }
            cats.firstOrNull { c -> said.any { w -> w.length > 2 && w in same(c.name).split(' ').map { it.removePrefix("و") } } }?.let { return it.id to 0L }
            said.firstNotNullOfOrNull { w -> words[w] }?.let { k -> cats.firstOrNull { it.icon == k } }?.let { return it.id to 0L }
        }
        return (cats.firstOrNull { it.icon == "package" } ?: cats.lastOrNull())?.let { it.id to 0L }
    }
}
