package com.imjeex.masar.logic

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** One page of an Excel file. A cell is text, [Riyals], a [Moment] or a whole number. */
class Page(val name: String, val head: List<String>, val rows: List<List<Any?>>)
@JvmInline value class Riyals(val halalas: Long)
@JvmInline value class Moment(val ms: Long)

/** Writes a small .xlsx by hand: right to left, the first row bold and fixed, with filters. No library is needed for this much. */
object Xlsx {
    private fun esc(s: String) = s.filter { it >= ' ' || it == '\n' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun col(i: Int): String = if (i < 26) "${'A' + i}" else col(i / 26 - 1) + ('A' + i % 26)
    private fun text(s: String, ref: String, style: Int) = "<c r=\"$ref\" t=\"inlineStr\" s=\"$style\"><is><t xml:space=\"preserve\">${esc(s)}</t></is></c>"

    private fun sheet(p: Page): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>")
        p.head.forEachIndexed { i, h -> val w = (listOf(h.length + 4) + p.rows.map { r -> when (val v = r.getOrNull(i)) { is String -> v.length + 2; is Moment -> 18; else -> 12 } }).max().coerceIn(10, 42); append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
        append("</cols><sheetData><row r=\"1\">"); p.head.forEachIndexed { i, h -> append(text(h, "${col(i)}1", 1)) }; append("</row>")
        p.rows.forEachIndexed { n, r ->
            append("<row r=\"${n + 2}\">")
            r.forEachIndexed { i, v -> val ref = "${col(i)}${n + 2}"
                when (v) {
                    null -> {}
                    is Riyals -> append("<c r=\"$ref\" s=\"2\"><v>${v.halalas / 100.0}</v></c>")
                    is Moment -> { val local = v.ms + Clock.zone.rules.getOffset(Instant.ofEpochMilli(v.ms)).totalSeconds * 1000L; append("<c r=\"$ref\" s=\"3\"><v>${local / 86_400_000.0 + 25569}</v></c>") }
                    is Int, is Long -> append("<c r=\"$ref\"><v>$v</v></c>")
                    else -> append(text(v.toString(), ref, 0))
                }
            }
            append("</row>")
        }
        append("</sheetData>"); if (p.rows.isNotEmpty()) append("<autoFilter ref=\"A1:${col(p.head.size - 1)}${p.rows.size + 1}\"/>"); append("</worksheet>")
    }

    fun write(pages: List<Page>): ByteArray {
        val out = ByteArrayOutputStream(); val x = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"; val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"; val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"; val type = "application/vnd.openxmlformats-officedocument.spreadsheetml"
        ZipOutputStream(out).use { z ->
            fun put(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray()); z.closeEntry() }
            put("[Content_Types].xml", x + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"$type.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"$type.styles+xml\"/>" + pages.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"$type.worksheet+xml\"/>" } + "</Types>")
            put("_rels/.rels", x + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            put("xl/workbook.xml", x + "<workbook xmlns=\"$main\" xmlns:r=\"$rel\"><sheets>" + pages.mapIndexed { i, p -> "<sheet name=\"${esc(p.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", x + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" + pages.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } + "<Relationship Id=\"rId${pages.size + 1}\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>")
            put("xl/styles.xml", x + "<styleSheet xmlns=\"$main\"><numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"yyyy\\-mm\\-dd\\ hh:mm\"/></numFmts><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFFBE8B8\"/></patternFill></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"4\"><xf/><xf fontId=\"1\" fillId=\"2\" applyFont=\"1\" applyFill=\"1\"/><xf numFmtId=\"4\" applyNumberFormat=\"1\"/><xf numFmtId=\"164\" applyNumberFormat=\"1\"/></cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
            pages.forEachIndexed { i, p -> put("xl/worksheets/sheet${i + 1}.xml", sheet(p)) }
        }
        return out.toByteArray()
    }
}
