package com.onikki.app.domain.plan

import org.w3c.dom.Element
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * A small .xlsx reader: every sheet's cells as text, by sheet name. Enough for a plan written in
 * Excel (strings and plain numbers); formulas give their cached value, styles are ignored.
 */
object XlsxReader {
    fun read(input: InputStream): Map<String, List<List<String>>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory) files[e.name.trimStart('/')] = zip.readBytes()
            }
        }
        val workbook = files["xl/workbook.xml"] ?: error("Bu Excel (.xlsx) fayl emas")
        val shared = files["xl/sharedStrings.xml"]?.let(::sharedStrings).orEmpty()
        val targets = files["xl/_rels/workbook.xml.rels"]?.let { xml ->
            elements(xml, "Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        }.orEmpty()
        val out = LinkedHashMap<String, List<List<String>>>()
        elements(workbook, "sheet").forEachIndexed { i, sheet ->
            val rid = sheet.getAttribute("r:id").ifEmpty { sheet.attributes.let { a -> (0 until a.length).map(a::item).firstOrNull { it.nodeName.endsWith(":id") }?.nodeValue.orEmpty() } }
            val target = targets[rid]?.let { if (it.startsWith("/")) it.trimStart('/') else "xl/$it" } ?: "xl/worksheets/sheet${i + 1}.xml"
            files[target]?.let { out[sheet.getAttribute("name")] = rows(it, shared) }
        }
        return out
    }

    private fun parse(xml: ByteArray) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        .newDocumentBuilder().parse(xml.inputStream())

    private fun elements(xml: ByteArray, tag: String): List<Element> {
        val list = parse(xml).getElementsByTagName(tag)
        return (0 until list.length).map { list.item(it) as Element }
    }

    /** Each shared string: all its text runs joined (rich text keeps only the letters). */
    private fun sharedStrings(xml: ByteArray): List<String> = elements(xml, "si").map { si ->
        val ts = si.getElementsByTagName("t")
        (0 until ts.length).map { ts.item(it) }
            .filter { it.parentNode.nodeName != "rPh" } // phonetic hints are not part of the text
            .joinToString("") { it.textContent }
    }

    private fun rows(xml: ByteArray, shared: List<String>): List<List<String>> {
        val out = ArrayList<List<String>>()
        elements(xml, "row").forEach { row ->
            val index = row.getAttribute("r").toIntOrNull()?.minus(1) ?: out.size
            while (out.size < index) out += emptyList<String>()
            val cells = ArrayList<String>()
            val cs = row.getElementsByTagName("c")
            for (k in 0 until cs.length) {
                val c = cs.item(k) as Element
                val col = column(c.getAttribute("r")) ?: cells.size
                while (cells.size <= col) cells += ""
                cells[col] = value(c, shared)
            }
            out += cells
        }
        return out
    }

    private fun value(c: Element, shared: List<String>): String {
        val v = c.getElementsByTagName("v").let { if (it.length > 0) it.item(0).textContent else "" }
        return when (c.getAttribute("t")) {
            "s" -> v.toIntOrNull()?.let(shared::getOrNull).orEmpty()
            "inlineStr" -> c.getElementsByTagName("t").let { ts -> (0 until ts.length).joinToString("") { ts.item(it).textContent } }
            else -> v
        }
    }

    /** "C12" → 2 (0-based column). */
    fun column(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return null
        return letters.fold(0) { acc, ch -> acc * 26 + (ch - 'A' + 1) } - 1
    }
}
