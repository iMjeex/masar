package com.imjeex.masar.data

/** How the shelves are shown. */
enum class Look { COVERS, SPINES, LIST }
/** Two looks that are ready: warm paper for a lit room, dark paper for a dark one. */
enum class Mode(val title: String, val about: String, val page: Int, val ink: Int) { EYE("راحة العين", "نهار أو غرفة منوّرة", 0xFFF4ECD8.toInt(), 0xFF2B2118.toInt()), NIGHT("الليل", "غرفة مظلمة", 0xFF16130F.toInt(), 0xFFCFC4B1.toInt()) }
enum class Order { MINE, READ, ADDED, NAME, PROGRESS }

/** What he chose for his books and for reading. Kept beside the app's other settings, each under a name of its own. */
data class ReadPrefs(
    val look: Look = Look.COVERS,
    val order: Order = Order.READ,
    /** "ar", "en", or empty for all his books. */
    val lang: String = "",
    /** The letter his books are written in; empty: the one each book has. */
    val letter: String = "",
    /** How much larger than on the book's own page, and how much further apart its lines. */
    val size: Float = 1f,
    val spacing: Float = 1f,
    val textColor: Int = 0xFF2B2118.toInt(),
    val pageColor: Int = 0xFFF4ECD8.toInt(),
    /** Pages fold like paper, or slide. */
    val fold: Boolean = true,
    val justify: Boolean = false,
    /** The white around the text of an original page is cut away. */
    val crop: Boolean = true,
    val hiddenTools: Set<String> = emptySet(),
    val voiceSpeed: Float = 1f,
    /** Who reads an Arabic book aloud; empty: the phone's own voice. */
    val voice: String = "ammar",
    val soundVolume: Float = 0.5f,
    /** How bright he keeps the screen in each of the two ready looks; 0: as the phone has it. */
    val eyeLight: Float = 0f,
    val nightLight: Float = 0f,
) {
    /** The ready look he reads in, or null when he chose colours of his own. */
    val mode get() = Mode.entries.firstOrNull { it.page == pageColor && it.ink == textColor }
    val light: Float? get() = when (mode) { Mode.EYE -> eyeLight; Mode.NIGHT -> nightLight; null -> 0f }.takeIf { it > 0f }
    /** [v]: the brightness he has just set; it belongs to the look he is in. */
    fun lit(v: Float) = when (mode) { Mode.EYE -> copy(eyeLight = v); Mode.NIGHT -> copy(nightLight = v); null -> this }
    /** Does he want the page laid out anew, or as the book has it? */
    val relaid get() = letter.isNotEmpty() || size != 1f || spacing != 1f
    fun rows(): List<Setting> = mapOf("look" to look.name, "order" to order.name, "lang" to lang, "letter" to letter, "size" to "$size", "gap" to "$spacing", "textColor" to "$textColor", "pageColor" to "$pageColor", "fold" to "$fold", "justify" to "$justify",
        "trim" to "$crop", AWAY to hiddenTools.joinToString(","), "voiceSpeed" to "$voiceSpeed", "voice" to voice, "soundVolume" to "$soundVolume", "eyeLight" to "$eyeLight", "nightLight" to "$nightLight").map { (k, v) -> Setting(BEFORE + k, v) }

    companion object {
        const val BEFORE = "read_"; /** under a new name since what is put away stays in the menu: what was hidden before stands on the page again */ private const val AWAY = "toolsAway"; const val SIZE_MAX = 2.6f
        fun of(rows: List<Setting>): ReadPrefs {
            val m = rows.filter { it.name.startsWith(BEFORE) }.associate { it.name.removePrefix(BEFORE) to it.value }; val d = ReadPrefs()
            fun on(k: String, or: Boolean) = m[k]?.toBooleanStrictOrNull() ?: or
            fun num(k: String, or: Float, range: ClosedFloatingPointRange<Float>) = m[k]?.toFloatOrNull()?.takeIf { it in range } ?: or
            return ReadPrefs(Look.entries.firstOrNull { it.name == m["look"] } ?: d.look, Order.entries.firstOrNull { it.name == m["order"] } ?: d.order, m["lang"] ?: d.lang, m["letter"] ?: d.letter, num("size", d.size, 1f..SIZE_MAX), num("gap", d.spacing, 1f..2f),
                m["textColor"]?.toIntOrNull() ?: d.textColor, m["pageColor"]?.toIntOrNull() ?: d.pageColor, on("fold", d.fold), on("justify", d.justify), on("trim", d.crop),
                m[AWAY].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(), num("voiceSpeed", d.voiceSpeed, .5f..2f), m["voice"] ?: d.voice, num("soundVolume", d.soundVolume, 0f..1f), num("eyeLight", 0f, 0f..1f), num("nightLight", 0f, 0f..1f))
        }
    }
}

/** The reader's buttons, each of which he can move into the menu, by the names that stand on them. */
val READER_TOOLS = listOf("pin" to "المسمار", "marker" to "قلم التظليل", "listen" to "استماع", "sounds" to "أصوات", "chapters" to "الفصول", "font" to "العرض", "jump" to "روح لصفحة", "search" to "بحث", "highlights" to "محفوظات الكتاب")

fun toolName(id: String) = READER_TOOLS.first { it.first == id }.second

/** The one colour of highlighting: fluorescent yellow. */
const val MARKER = 0xFFF2FF3D.toInt()

/** The library as its screens see it. [ready] is false until it has been read for the first time. */
data class Shelves(val ready: Boolean = false, val books: List<Book> = emptyList(), val shelves: List<Shelf> = emptyList(), val highlights: List<Highlight> = emptyList(), val words: List<Word> = emptyList(), val prefs: ReadPrefs = ReadPrefs(), /** a book he only looks into */ val guests: List<Book> = emptyList()) {
    fun book(id: Long) = (if (id < 0) guests else books).firstOrNull { it.id == id }
    /** In the order he chose for them. */
    fun ordered(l: List<Book>): List<Book> = when (prefs.order) {
        Order.MINE -> l.sortedWith(compareBy<Book> { it.position }.thenByDescending { maxOf(it.addedAt, it.id) }); Order.READ -> l.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt, it.id) }; Order.ADDED -> l.sortedByDescending { maxOf(it.addedAt, it.id) }; Order.NAME -> l.sortedBy { it.title }; Order.PROGRESS -> l.sortedByDescending { it.share }
    }
}
