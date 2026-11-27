package com.onikki.app.domain.grammar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GrammarLessonsTest {
    private fun first(text: String) = GrammarLessons.match(text).firstOrNull()?.id

    @Test
    fun excelDayTextsFindTheirLesson() {
        // Real lines from the user's "Ingliz kunlik dastur".
        assertEquals("a2-countable", first("some / any: tasdiq gapda some, inkor va so'roqda any"))
        assertEquals("a2-countable", first("much / many / a lot of; How much? / How many?"))
        assertEquals("a2-comparatives", first("Qiyosiy daraja: -er, more, than; good→better, bad→worse"))
        assertEquals("a2-present-perfect", first("Present Perfect: ever / never, already / yet / just"))
        assertEquals("b1-perfect-vs-past", first("since / for; Present Perfect va Past Simple farqi"))
        assertEquals("b1-first-conditional", first("First conditional: If + Present, will; unless"))
        assertEquals("b1-passive", first("Passive: was / were + V3 (Past Simple), by"))
        assertEquals("a2-past-continuous", first("Past Simple va Past Continuous: when / while"))
        assertEquals("b2-wish", first("I wish + Past Simple"))
        assertEquals("b2-future-perfect", first("Future Perfect: will have + V3"))
        assertEquals("b1-relative", first("Relative clauses: who / which / that"))
        // Topics the app has no lesson for stay unmatched (the day's prepared notes cover them).
        assertTrue(GrammarLessons.match("do va make: asosiy birikmalar").isEmpty())
        assertTrue(GrammarLessons.match("Sifatlar tartibi: fikr–o'lcham–yosh").isEmpty())
    }

    @Test
    fun stagesGoEasyToHardAndOpenInTurn() {
        val pool = GrammarBank.builtIn("a2-countable")
        assertTrue(pool.size >= 6)
        val rec = GrammarLessons.exercises(pool, LessonStage.RECOGNISE, emptyList(), Random(1))
        assertEquals(GrammarLessons.STAGE_SIZE, rec.size.coerceAtMost(GrammarLessons.STAGE_SIZE))
        assertTrue(rec.isNotEmpty())
        // The stage's own kind comes first.
        assertEquals(GrammarKind.CHOICE, rec.first().kind)
        assertEquals(rec.size, rec.distinctBy { it.key }.size)
        assertTrue(GrammarLessons.open(LessonStage.RECOGNISE, 0))
        assertFalse(GrammarLessons.open(LessonStage.PRACTISE, 0))
        assertEquals(1, GrammarLessons.passed(0, LessonStage.RECOGNISE, 85))
        assertEquals(0, GrammarLessons.passed(0, LessonStage.RECOGNISE, 70))
        assertEquals(3, GrammarLessons.passed(3, LessonStage.RECOGNISE, 90)) // never goes back
    }
}
