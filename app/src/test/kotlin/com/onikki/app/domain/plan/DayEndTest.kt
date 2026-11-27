package com.onikki.app.domain.plan

import com.onikki.app.domain.vocab.ImportedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.random.Random

class DayEndTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun w(e: String) = ImportedWord(e, "uz-$e", null, null)

    private val items = DayAdjust.apply(StudyPlanParser.layout(listOf(
        RoutineBlock(DayOfWeek.MONDAY, t(9), t(10, 30), "INGLIZ: Grammatika", "O'qish"),   // 90 min
        RoutineBlock(DayOfWeek.MONDAY, t(10, 30), t(11), "Dam olish", "Dam"),
        RoutineBlock(DayOfWeek.MONDAY, t(11), t(11, 30), "Oilaga telefon qilish", "Shaxsiy"), // 30 min
        RoutineBlock(DayOfWeek.MONDAY, t(23), null, "Uxlash", "Dam")
    )), DayChanges())

    @Test
    fun percentIsWeightedByTime() {
        val markable = DayScore.markable(items)
        assertEquals(2, markable.size) // no free time, no sleep
        val gram = markable[0].key
        val call = markable[1].key
        assertNull(DayScore.percent(items, emptyMap()))
        assertEquals(75, DayScore.percent(items, mapOf(gram to Mark.DONE, call to Mark.MISSED)))
        assertEquals(63, DayScore.percent(items, mapOf(gram to Mark.PARTIAL, call to Mark.DONE))) // (45+30)/120
        assertEquals(100, DayScore.percent(items, mapOf(call to Mark.DONE))) // only marked ones count
        assertEquals(50, DayScore.englishPercent(items, mapOf(gram to Mark.PARTIAL, call to Mark.DONE)))
        val back = DayScore.decodeMarks(DayScore.encodeMarks(mapOf(gram to Mark.DONE, call to Mark.PARTIAL)))
        assertEquals(mapOf(gram to Mark.DONE, call to Mark.PARTIAL), back)
    }

    @Test
    fun testMixesSectionsAndScores() {
        val day = (1..20).map { w("d$it") }
        val chain = (1..5).map { w("c$it") }
        val grammar = DayTest.parseGrammar(
            """
            I have ___ apples. | some | any | a | an | 1
            bad line
            Is there ___ milk? | some | any | many | a few | 2
            Wrong | a | b | c | d | 7
            """.trimIndent()
        )
        assertEquals(2, grammar.size)
        assertEquals(1, grammar[1].answer)
        val qs = DayTest.build(day, chain, grammar, Random(1))
        assertEquals(DayTest.VOCAB_QUESTIONS + DayTest.CHAIN_QUESTIONS + 2, qs.size)
        val vocab = qs.filter { it.section == TestSection.VOCAB }
        assertTrue(vocab.any { it.typed } && vocab.any { !it.typed })
        vocab.filter { !it.typed }.forEach { assertEquals(4, it.options.size); assertTrue(it.answer in it.options) }
        assertTrue(qs.filter { it.section == TestSection.CHAIN }.all { it.typed })
        val g = qs.first { it.section == TestSection.GRAMMAR }
        assertTrue(DayTest.isRight(g, g.answer))
        val typed = vocab.first { it.typed }
        assertTrue(DayTest.isRight(typed, " ${typed.answer.uppercase()} "))
        assertFalse(DayTest.isRight(typed, "zzz"))
        val (overall, per) = DayTest.score(qs.mapIndexed { i, q -> q to (q.section != TestSection.CHAIN || i % 5 == 0) })
        assertEquals(TestSection.entries.toSet(), per.keys)
        assertEquals(100, per[TestSection.VOCAB])
        assertTrue(overall!! in 70..95)
        assertNull(DayTest.score(emptyList()).first)
        // Too few words to make options: everything is typed.
        assertTrue(DayTest.build(day.take(3), emptyList(), emptyList()).all { it.typed })
    }
}
