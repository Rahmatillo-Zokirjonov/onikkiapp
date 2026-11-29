package com.onikki.app.domain.ielts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IeltsListeningTest {
    @Test fun answersAreCheckedLikeIelts() {
        val q = ListeningQuestion(QuestionType.GAP, "Time: ___ minutes", listOf("15"), wordLimit = 1)
        assertTrue(IeltsListening.isRight(q, "fifteen"))
        assertTrue(IeltsListening.isRight(q, " 15 "))
        assertFalse(IeltsListening.isRight(q, "16"))
        val name = ListeningQuestion(QuestionType.GAP, "Surname: ___", listOf("Hartley"), wordLimit = 1)
        assertTrue(IeltsListening.isRight(name, "hartley"))
        val two = ListeningQuestion(QuestionType.GAP, "Bring a ___", listOf("passport photo"), wordLimit = 2)
        assertTrue(IeltsListening.isRight(two, "Passport photo"))
        // As in IELTS, an article counts as a word: 3 words break a 2-word limit.
        assertFalse(IeltsListening.isRight(two, "a passport photo"))
        assertFalse(IeltsListening.isRight(two, "one recent passport photo")) // over the limit
        val c = ListeningQuestion(QuestionType.CHOICE, "?", listOf("B a school"), listOf("A x", "B a school", "C y"))
        assertTrue(IeltsListening.isRight(c, "B a school"))
        assertFalse(IeltsListening.isRight(c, "A x"))
    }

    @Test fun bandAndLevel() {
        assertEquals(9.0, IeltsListening.band(8, 8), 0.0)
        assertEquals(6.0, IeltsListening.band(5, 8), 0.0)
        assertEquals("B2", IeltsListening.nextLevel("B1", 7.0))
        assertEquals("A2", IeltsListening.nextLevel("B1", 4.5))
        assertEquals("C1", IeltsListening.nextLevel("C1", 9.0))
    }

    @Test fun builtInTestsAreWellFormed() {
        IeltsBank.ALL.forEach { t ->
            assertTrue(t.questions.size >= 8)
            t.questions.forEach { q ->
                assertTrue("${t.title}: ${q.prompt}", q.line in t.lines.indices)
                assertTrue(q.answers.isNotEmpty())
                if (q.type == QuestionType.CHOICE) assertTrue(q.options.containsAll(q.answers))
                // Each answer passes its own check (word limits fit).
                assertTrue("${q.prompt} / ${q.answers.first()}", IeltsListening.isRight(q, q.answers.first()))
            }
            t.lines.forEach { assertTrue(it.speaker in t.voices.indices) }
        }
    }

    @Test fun jsonRoundTrip() {
        val t = IeltsBank.PART3
        val back = IeltsListening.fromStored(IeltsListening.toJson(t))
        assertNotNull(back)
        assertEquals(t.questions, back!!.questions)
        assertEquals(t.voices, back.voices)
        assertEquals(t.lines, back.lines)
    }
}
