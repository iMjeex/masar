package com.imjeex.masar.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.imjeex.masar.epub.Epub
import com.imjeex.masar.epub.EpubError
import com.imjeex.masar.epub.EpubPages
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.pdf.Chapters
import com.imjeex.masar.pdf.TextLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

sealed interface Added {
    data class New(val book: Book) : Added
    /** [back]: its file was missing, and this was it. [moved]: it went to the shelf it was asked for. */
    data class Already(val book: Book, val back: Boolean = false, val moved: Boolean = false) : Added
    data class Failed(val why: String) : Added
}

/** The one way a book comes in: a PDF or an EPUB of his, copied into the app. Its name, cover, pages and language come from the file. */
class BookImporter(private val ctx: Context, private val lib: Library) {

    /** [waiting]: a book that is here without its file; the file is for it. [guest]: he only wants to look into it. */
    suspend fun add(uri: Uri, shelfId: Long = 0, waiting: Book? = null, guest: Boolean = false): Added = oneByOne.withLock { bring(uri, shelfId, waiting, guest) }
    /** The same file sent twice in a row must find itself here the second time. */
    private val oneByOne = Mutex()
    private suspend fun bring(uri: Uri, shelfId: Long, waiting: Book?, guest: Boolean): Added = withContext(Dispatchers.IO) {
        val tmp = File(ctx.cacheDir, "import-${System.nanoTime()}"); var made = 0L
        try {
            (ctx.contentResolver.openInputStream(uri) ?: return@withContext Added.Failed("ما قدرت أفتح الملف")).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            val hash = sha256(tmp); val had = lib.dao.bookWithHash(hash)
            if (had != null && had.id != waiting?.id) {
                // a backup brings a book back without its file: this is how the file returns
                val back = !lib.file(had.id).exists(); val moved = shelfId != 0L && had.shelfId != shelfId
                if (back) { keep(tmp, had.id); said(had.id) }; if (back || moved) lib.updateBook(had.id) { it.copy(coverAt = if (back) Clock.now() else it.coverAt, shelfId = if (moved) shelfId else it.shelfId) }
                return@withContext Added.Already(had, back, moved)
            }
            if (guest) lib.dropGuests()
            var name = cleanName(fileName(uri)) ?: "كتاب بدون اسم"; var author = ""; var spoken: String? = null
            val pages = if (Epub.isOne(tmp)) try { EpubPages.open(ctx, tmp).use { e -> if (e.count == 0) throw EpubError("الكتاب فاضي"); e.book.title.takeIf { Chapters.named(it) }?.let { name = it }; author = e.book.author; if (e.hasText) spoken = e.language; e.count } }
                catch (e: CancellationException) { throw e } catch (e: EpubError) { return@withContext Added.Failed(e.message!!) } catch (e: java.io.IOException) { return@withContext Added.Failed("الملف مو (EPUB) سليم") }
                else try { ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } } } catch (e: Exception) { return@withContext Added.Failed("هالملف مو كتاب (PDF) أو (EPUB) سليم، أو محمي بكلمة سر") }
            // a file name in Latin letters says little about an Arabic book (DOC-WA0003.pdf): its own text decides
            val lang = spoken ?: (if (Epub.isOne(tmp)) null else TextLayer.language(ctx, tmp)) ?: languageOf(name) ?: "ar"
            if (waiting != null) {
                keep(tmp, waiting.id); lib.folder(waiting.id).resolve("chapters.json").delete(); lib.gaveUp(waiting.id).delete()
                // the marks of a book that had another file before belong to other pages, but they are his: they stay
                lib.updateBook(waiting.id) { it.copy(pages = pages, page = it.page.coerceAtMost(pages), language = lang, hash = hash, coverAt = Clock.now(), text = Book.NOT_LOOKED) }; said(waiting.id)
                return@withContext Added.New(lib.dao.book(waiting.id) ?: waiting)
            }
            val id = if (guest) -Ids.next() else Ids.next(); made = id; keep(tmp, id)
            val b = Book(id, name.cut(120), author.cut(80), pages, 0, Math.floorMod(id, 8), Book.WANT, language = lang, shelfId = shelfId, hash = hash, addedAt = Clock.now(), coverAt = Clock.now(), position = lib.front())
            lib.dao.putBook(b); said(id); Added.New(b)
        } catch (e: CancellationException) { throw e } catch (e: Throwable) {
            if (made != 0L) lib.folder(made).deleteRecursively()
            Added.Failed(sayError(e))
        } finally { tmp.delete(); EpubPages.beside(tmp).delete() }
    }

    /** The words of an EPUB are there at once; those of a PDF take their time, and wait in line for it. */
    private suspend fun said(id: Long) { if (Epub.isOne(lib.file(id))) lib.takeText(ctx, id) }
    private fun keep(tmp: File, id: Long) {
        val dir = lib.folder(id).also { it.mkdirs() }; val pages = EpubPages.beside(tmp); dir.listFiles { x -> x.name.startsWith("book.") }?.forEach { it.delete() }
        val file = File(dir, if (Epub.isOne(tmp)) "book.epub" else "book.pdf"); if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
        if (pages.exists() && !pages.renameTo(EpubPages.beside(file))) pages.copyTo(EpubPages.beside(file), true)
        if (!lib.cover(id).exists()) runCatching { drawCover(ctx, file, lib.cover(id), 0) }
    }

    private fun fileName(uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Any picture as the cover. */
    fun coverFromPicture(uri: Uri, out: File): Boolean = runCatching {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, size) }
        // a camera picture is read small: whole, it can be bigger than the app's memory
        val opts = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((size.outWidth / COVER_WIDTH).coerceAtLeast(1)) }
        val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }!!
        save(Bitmap.createScaledBitmap(src, COVER_WIDTH, (COVER_WIDTH.toLong() * src.height / src.width).toInt().coerceAtLeast(1), true), out)
    }.isSuccess

    companion object {
        private const val COVER_WIDTH = 720

        fun cleanName(file: String?): String? = file?.replace(Regex("(?i)\\.(?:pdf|epub)$"), "")?.replace(Regex("[-_]"), " ")?.replace("ـ", "")?.replace(Regex("(?i)\\b(?:pdf|epub)\\b"), " ")?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null }

        fun languageOf(name: String): String? = when {
            name.any { it in '\u0600'..'\u06FF' } -> "ar"
            name.replace(Regex("(?i)doc|wa|img|scan|file|document|book|copy|[^\\p{L}]"), "").length >= 3 -> "en"
            else -> null
        }

        fun drawCover(ctx: Context, pdf: File, out: File, page: Int, width: Int = COVER_WIDTH) {
            if (Epub.isOne(pdf)) return EpubPages.open(ctx, pdf).use { e ->
                val own = if (page > 0) null else e.book.cover()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                save(own?.let { Bitmap.createScaledBitmap(it, width, (width.toLong() * it.height / it.width).toInt().coerceIn(1, width * 3), true) } ?: kotlinx.coroutines.runBlocking { e.render(page.coerceIn(0, e.count - 1), width) }.bitmap, out) }
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { r -> r.openPage(page.coerceIn(0, r.pageCount - 1)).use { p ->
                val b = Bitmap.createBitmap(width, (width.toLong() * p.height / p.width).toInt().coerceIn(1, width * 3), Bitmap.Config.ARGB_8888)
                b.eraseColor(Color.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); save(b, out)
            } } }
        }

        private fun save(b: Bitmap, out: File) {
            val tmp = File(out.parentFile, out.name + ".part"); tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            check(tmp.renameTo(out)) { "cover" }
        }

        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s -> val buf = ByteArray(1 shl 16); while (true) { val n = s.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(java.util.Locale.US, it) }
        }
    }
}
