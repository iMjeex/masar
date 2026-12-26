package com.imjeex.masar.data

/** How the shelves are shown. */
enum class Look { COVERS, SPINES, LIST }
enum class Order { READ, ADDED, NAME, PROGRESS }

/** What he chose for his books and for reading. Kept beside the app's other settings, each under a name of its own. */
data class ReadPrefs(
    val look: Look = Look.COVERS,
    val order: Order = Order.READ,
    /** "ar", "en", or empty for all his books. */
    val lang: String = "",
    val font: String = "Amiri",
    val fontSize: Float = 21f,
    val spacing: Float = 1.6f,
    val textColor: Int = 0xFF2B2118.toInt(),
    val pageColor: Int = 0xFFF4ECD8.toInt(),
    /** Pages fold like paper, or slide. */
    val fold: Boolean = true,
    val justify: Boolean = false,
    /** The white around the text of an original page is cut away. */
    val crop: Boolean = true,
    /** A typeset book is read as its own pages, or as text in a letter and a size of his. */
    val asPages: Boolean = true,
    val hiddenTools: Set<String> = emptySet(),
    val voiceSpeed: Float = 1f,
    /** Who reads an Arabic book aloud; empty: the phone's own voice. */
    val voice: String = "ammar",
    val soundVolume: Float = 0.5f,
) {
    fun rows(): List<Setting> = mapOf("look" to look.name, "order" to order.name, "lang" to lang, "font" to font, "fontSize" to "$fontSize", "spacing" to "$spacing", "textColor" to "$textColor", "pageColor" to "$pageColor", "fold" to "$fold", "justify" to "$justify",
        "trim" to "$crop", "asPages" to "$asPages", "hiddenTools" to hiddenTools.joinToString(","), "voiceSpeed" to "$voiceSpeed", "voice" to voice, "soundVolume" to "$soundVolume").map { (k, v) -> Setting(BEFORE + k, v) }

    companion object {
        const val BEFORE = "read_"
        fun of(rows: List<Setting>): ReadPrefs {
            val m = rows.filter { it.name.startsWith(BEFORE) }.associate { it.name.removePrefix(BEFORE) to it.value }; val d = ReadPrefs()
            fun on(k: String, or: Boolean) = m[k]?.toBooleanStrictOrNull() ?: or
            fun num(k: String, or: Float, range: ClosedFloatingPointRange<Float>) = m[k]?.toFloatOrNull()?.takeIf { it in range } ?: or
            return ReadPrefs(Look.entries.firstOrNull { it.name == m["look"] } ?: d.look, Order.entries.firstOrNull { it.name == m["order"] } ?: d.order, m["lang"] ?: d.lang, m["font"] ?: d.font, num("fontSize", d.fontSize, 10f..60f), num("spacing", d.spacing, 1f..3f),
                m["textColor"]?.toIntOrNull() ?: d.textColor, m["pageColor"]?.toIntOrNull() ?: d.pageColor, on("fold", d.fold), on("justify", d.justify), on("trim", d.crop), on("asPages", d.asPages),
                m["hiddenTools"].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(), num("voiceSpeed", d.voiceSpeed, .5f..2f), m["voice"] ?: d.voice, num("soundVolume", d.soundVolume, 0f..1f))
        }
    }
}

/** The reader's buttons, each of which he can put away. */
val READER_TOOLS = listOf("pin" to "المسمار", "marker" to "قلم التظليل", "listen" to "الاستماع", "sounds" to "أصوات الخلفية", "chapters" to "الفصول", "font" to "الخط والألوان", "mode" to "التبديل بين النص والصفحة الأصلية", "jump" to "الانتقال لصفحة", "search" to "البحث والتصحيح", "highlights" to "محفوظات الكتاب")

/** The one colour of highlighting: fluorescent yellow. */
const val MARKER = 0xFFF2FF3D.toInt()

/** The library as its screens see it. [ready] is false until it has been read for the first time. */
data class Shelves(val ready: Boolean = false, val books: List<Book> = emptyList(), val shelves: List<Shelf> = emptyList(), val highlights: List<Highlight> = emptyList(), val words: List<Word> = emptyList(), val prefs: ReadPrefs = ReadPrefs()) {
    fun book(id: Long) = books.firstOrNull { it.id == id }
}
