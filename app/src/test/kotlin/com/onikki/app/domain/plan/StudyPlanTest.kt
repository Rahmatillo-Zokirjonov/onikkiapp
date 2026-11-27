package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StudyPlanTest {
    private val today = LocalDate.of(2026, 11, 27)

    private val routine = listOf(
        listOf("Haftalik kun tartibi"),
        listOf("Dushanba"),
        listOf("06:00–07:00", "Turish, tish yuvish", "Shaxsiy"),
        listOf("07:30–08:00", "Darsga tayyorgarlik", "Shaxsiy"),
        listOf("08:00–09:20", "DARS: Information Technology Systems (327)", "Dars"),
        listOf("11:00–12:30", "INGLIZ: Grammatika — hafta mavzusi, qoida + misol gaplar", "O'qish"),
        listOf("13:30–14:00", "150 so'z yodlash (Study Skills) — tinch joyda", "O'qish"),
        listOf("15:00–16:00", "INGLIZ: Lug'at — 20 ta yangi so'z (+ 5 ta V3)", "O'qish"),
        listOf("19:00–19:45", "Kechki ovqat", "Ovqat"),
        listOf("23:00", "Uxlash", "Dam"),
        listOf("Yakshanba (bo'sh kun)"),
        listOf("07:00–08:30", "INGLIZ: Hafta grammatikasini takrorlash + mini test", "O'qish"),
        listOf("10:30–11:30", "INGLIZ: Haftaning 120 so'zini takrorlash", "O'qish")
    )

    private val program = listOf(
        listOf("Ingliz tili — kunlik dastur"),
        listOf("Hafta", "Sana", "Kun", "Grammatika (1.5 soat)", "Lug'at (1 soat): 20 so'z mavzusi", "Listening (30 daq)", "Reading (20 daq)", "Speaking (10 daq)", "Writing (30 daq)", "✓"),
        listOf("1", "30.11", "Dushanba", "some / any", "Ovqat va ichimliklar — 20 so'z\n+ V3: 1-guruh (9 ta: cut, put, let...)", "LearnEnglish → Listening A1–A2", "LearnEnglish → Reading A1–A2", "Describe your room.", "8 gap", ""),
        listOf("5", "01.01", "Juma", "Do you know if?", "Yo'l so'rash — 20 so'z", "elllo.org: 1 suhbat", "Oxford Bookworms", "Rol: yo'l so'rang.", "8 savol", "")
    )

    @Test
    fun routineByWeekday() {
        val blocks = StudyPlanParser.routine(routine)
        val monday = blocks.filter { it.day == DayOfWeek.MONDAY }
        assertEquals(8, monday.size)
        assertEquals(BlockKind.PERSONAL, monday[1].kind) // "Darsga tayyorgarlik" is not a class
        assertEquals(LocalTime.of(8, 0), monday[2].start)
        assertEquals(LocalTime.of(9, 20), monday[2].end)
        assertEquals(listOf(BlockKind.CLASS, BlockKind.GRAMMAR, BlockKind.CHAIN, BlockKind.VOCAB, BlockKind.FOOD, BlockKind.SLEEP), monday.drop(2).map { it.kind })
        assertNull(monday[7].end)
        val sunday = blocks.filter { it.day == DayOfWeek.SUNDAY }
        assertEquals(listOf(BlockKind.ENGLISH, BlockKind.VOCAB), sunday.map { it.kind })
    }

    @Test
    fun englishProgrammeByDateAcrossNewYear() {
        val days = StudyPlanParser.english(program, today)
        assertEquals(2, days.size)
        assertEquals(LocalDate.of(2026, 11, 30), days[0].date)
        assertEquals(LocalDate.of(2027, 1, 1), days[1].date)
        assertEquals("some / any", days[0].grammar)
        assertEquals("Describe your room.", days[0].speaking)
        assertEquals(5, days[1].week)
        assertEquals("Ovqat va ichimliklar — 20 so'z / + V3: 1-guruh (9 ta: cut, put, let...)", days[0].vocab)
    }

    @Test
    fun layoutNowAndNext() {
        val monday = StudyPlanParser.routine(routine).filter { it.day == DayOfWeek.MONDAY }
        val day = StudyPlanParser.layout(monday)
        assertEquals(LocalTime.MAX, day.last().end) // 23:00 Uxlash runs to midnight
        val (now, next) = StudyPlanParser.nowAndNext(day, LocalTime.of(11, 40))
        assertEquals(BlockKind.GRAMMAR, now?.block?.kind)
        assertEquals(BlockKind.CHAIN, next?.block?.kind)
        val (gap, after) = StudyPlanParser.nowAndNext(day, LocalTime.of(10, 0))
        assertNull(gap)
        assertEquals(LocalTime.of(11, 0), after?.start)
        assertEquals(90L, now?.minutes)
    }

    @Test
    fun guideUsesTheDaysProgramme() {
        val plan = StudyPlan(StudyPlanParser.routine(routine), StudyPlanParser.english(program, today), listOf("Har gapni katta harf bilan boshlash"))
        val monday = LocalDate.of(2026, 11, 30)
        val day = StudyPlanParser.layout(plan.blocksOn(monday))
        val grammar = BlockGuide.explain(day.first { it.block.kind == BlockKind.GRAMMAR }, plan.englishOn(monday), plan.tips)
        assertEquals("some / any", grammar.headline)
        assertTrue(grammar.steps.any { it.contains("katta harf") })
        val vocab = BlockGuide.explain(day.first { it.block.kind == BlockKind.VOCAB }, plan.englishOn(monday), plan.tips)
        assertTrue(GuideAction.VOCAB_AI in vocab.actions)
        assertTrue(vocab.steps.any { it.startsWith("Irregular verbs (V3): 1-guruh") })
        assertEquals(listOf(BlockGuide.BRITISH_LISTENING, BlockGuide.BRITISH_READING), BlockGuide.links(plan.englishOn(monday)).map { it.second })
        assertEquals(listOf(BlockGuide.ELLLO), BlockGuide.links(plan.englishOn(LocalDate.of(2027, 1, 1))).map { it.second })
        val (title, text) = BlockGuide.morningSummary(plan, monday)!!
        assertTrue(title.contains("1 ta dars"))
        assertTrue(text.contains("📘 some / any"))
        assertTrue(text.contains("📗 Ovqat va ichimliklar — 20 so'z"))
        assertNull(BlockGuide.morningSummary(plan, LocalDate.of(2026, 12, 1))) // Tuesday: nothing in this sample
    }

    @Test
    fun codecRoundTrip() {
        val plan = StudyPlan(StudyPlanParser.routine(routine), StudyPlanParser.english(program, today), listOf("tip\tone"))
        val back = StudyPlanCodec.decode(StudyPlanCodec.encode(plan))
        assertEquals(plan.blocks, back.blocks)
        assertEquals(plan.english, back.english)
        assertEquals(listOf("tip one"), back.tips)
    }

    @Test
    fun timesAndDates() {
        assertEquals(LocalTime.of(6, 0) to LocalTime.of(7, 0), StudyPlanParser.timeRange("06:00–07:00"))
        assertEquals(LocalTime.of(9, 0) to LocalTime.of(9, 25), StudyPlanParser.timeRange("9:00 - 9:25"))
        assertEquals(LocalTime.of(23, 0) to null, StudyPlanParser.timeRange("23:00"))
        assertNull(StudyPlanParser.timeRange("Dushanba"))
        assertEquals(LocalDate.of(2027, 2, 21), StudyPlanParser.date("21.02", today))
        assertEquals(LocalDate.of(2026, 12, 5), StudyPlanParser.date("5.12.2026", today))
        assertNull(StudyPlanParser.date("Sana", today))
    }

    @Test
    fun readsARealXlsxZip() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                fun put(name: String, xml: String) { z.putNextEntry(ZipEntry(name)); z.write(xml.toByteArray()); z.closeEntry() }
                put("xl/workbook.xml", """<?xml version="1.0"?><workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Kunlik reja" sheetId="1" r:id="rId1"/></sheets></workbook>""")
                put("xl/_rels/workbook.xml.rels", """<?xml version="1.0"?><Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""")
                put("xl/sharedStrings.xml", """<?xml version="1.0"?><sst><si><t>Dushanba</t></si><si><t>06:00–07:00</t></si><si><r><t>Turish, </t></r><r><t>tish yuvish</t></r></si><si><t>Shaxsiy</t></si></sst>""")
                put("xl/worksheets/sheet1.xml", """<?xml version="1.0"?><worksheet><sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c></row>
                    <row r="3"><c r="A3" t="s"><v>1</v></c><c r="B3" t="s"><v>2</v></c><c r="D3"><v>42</v></c><c r="C3" t="inlineStr"><is><t>Shaxsiy</t></is></c></row>
                    </sheetData></worksheet>""")
            }
        }.toByteArray()
        val sheets = XlsxReader.read(bytes.inputStream())
        val rows = sheets.getValue("Kunlik reja")
        assertEquals(3, rows.size)
        assertEquals(listOf("Dushanba"), rows[0])
        assertTrue(rows[1].isEmpty())
        assertEquals("Turish, tish yuvish", rows[2][1])
        assertEquals("Shaxsiy", rows[2][2])
        val blocks = StudyPlanParser.parse(sheets, today).blocks
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.PERSONAL, blocks[0].kind)
        assertEquals(27, XlsxReader.column("AB1"))
    }
}
