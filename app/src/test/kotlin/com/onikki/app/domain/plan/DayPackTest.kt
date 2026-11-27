package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class DayPackTest {
    private val day = EnglishDay(LocalDate.of(2026, 11, 30), 1, "some / any", "Ovqat va ichimliklar — 20 so'z", "LearnEnglish A1", "Bookworms", "Describe your room.", "8 gap")

    @Test
    fun aiTextSplitsIntoSectionsAndBack() {
        val text = """
            Here you go:
            ### GRAMMAR
            some — tasdiq gapda.
            I have some apples. — Menda bir nechta olma bor.
            ### SPEAKING
            In my room there is…
            ## WRITING
            My room is small.
        """.trimIndent()
        val pack = DayPack.parse(text)
        assertEquals(setOf(PackSection.GRAMMAR, PackSection.SPEAKING, PackSection.WRITING), pack.keys)
        assertTrue(pack.getValue(PackSection.GRAMMAR).startsWith("some — tasdiq"))
        assertFalse(pack.getValue(PackSection.GRAMMAR).contains("Here you go"))
        assertEquals(pack, DayPack.parse(DayPack.encode(pack)))
        assertTrue(DayPack.parse("no headers at all").isEmpty())
    }

    @Test
    fun blocksShowExactlyThePlansWords() {
        assertEquals(listOf(EnglishField.GRAMMAR to "some / any"), DayPack.planText(BlockKind.GRAMMAR, "INGLIZ: Grammatika", day))
        assertEquals(listOf(EnglishField.LISTENING, EnglishField.READING, EnglishField.SPEAKING), DayPack.planText(BlockKind.LISTEN_READ, "x", day).map { it.first })
        assertEquals(listOf(null to "Tushlik"), DayPack.planText(BlockKind.FOOD, "Tushlik", day))
        assertEquals(listOf(null to "INGLIZ: Writing"), DayPack.planText(BlockKind.WRITING, "INGLIZ: Writing", null))
        assertEquals(PackSection.SPEAKING, DayPack.sectionFor(BlockKind.LISTEN_READ))
        assertEquals(null, DayPack.sectionFor(BlockKind.CLASS))
    }

    @Test
    fun editingThePlan() {
        val b1 = RoutineBlock(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "A", "O'qish")
        val b2 = RoutineBlock(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(8, 30), "B", "Shaxsiy")
        val plan = StudyPlan(listOf(b1), listOf(day), emptyList())
        val edited = DayPack.withEnglish(plan, DayPack.withField(day, EnglishField.SPEAKING, "Talk about your family."))
        assertEquals("Talk about your family.", edited.englishOn(day.date)!!.speaking)
        assertEquals(1, edited.english.size)
        val added = DayPack.withBlock(plan, null, b2)
        assertEquals(listOf("B", "A"), added.blocks.map { it.title })
        assertEquals(listOf("A2"), DayPack.withBlock(added, b1, b1.copy(title = "A2")).blocks.filter { it.start.hour == 9 }.map { it.title })
        assertEquals(listOf("A"), DayPack.withBlock(added, b2, null).blocks.map { it.title })
        val week = DayPack.week(LocalDate.of(2026, 12, 3)) // a Thursday
        assertEquals(LocalDate.of(2026, 11, 30), week.first())
        assertEquals(DayOfWeek.SUNDAY, week.last().dayOfWeek)
    }

    @Test
    fun titleChangedForOneDay() {
        val day = StudyPlanParser.layout(listOf(RoutineBlock(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), "Grammatika", "O'qish")))
        val key = DayAdjust.key(day[0])
        val changes = DayChanges(titles = mapOf(key to "Grammatika: test"))
        assertEquals("Grammatika: test", DayAdjust.apply(day, changes).single().title)
        assertEquals(changes.titles, DayChangesCodec.decode(DayChangesCodec.encode(changes)).titles)
    }
}
