package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyLessonTest {
    @Test
    fun levelGrowsWithTheProgramme() {
        assertEquals("A1", DailyLesson.levelFor(1))
        assertEquals("A1", DailyLesson.levelFor(3))
        assertEquals("A2", DailyLesson.levelFor(4))
        assertEquals("B1", DailyLesson.levelFor(8))
        assertEquals("B1", DailyLesson.levelFor(12))
    }

    @Test
    fun programWeeksInOrder() {
        fun d(m: Int, day: Int, w: Int) = EnglishDay(LocalDate.of(if (m >= 11) 2026 else 2027, m, day), w, "g", "v", "", "", "", "")
        val weeks = DailyLesson.weeks(listOf(d(12, 8, 2), d(11, 30, 1), d(12, 7, 2), d(12, 1, 1)))
        assertEquals(listOf(1, 2), weeks.map { it.first })
        assertEquals(listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1)), weeks[0].second.map { it.date })
    }

    @Test
    fun tasksAndSearches() {
        val e = EnglishDay(LocalDate.of(2026, 11, 30), 1, "some / any: tasdiq gapda some", "Ovqat — 20 so'z", "L", "R", "Describe your room.", "8 gap")
        assertEquals("Describe your room.", DailyLesson.task(LessonStep.SPEAKING, e))
        assertEquals("", DailyLesson.task(LessonStep.GRAMMAR, null))
        assertEquals("some / any", DailyLesson.topicPhrase(e.grammar))
        assertEquals("Present Perfect", DailyLesson.topicPhrase("Present Perfect: have / has + V3"))
        val yt = DailyLesson.youtubeUrl(e.grammar, "Ingliz tili oson")
        assertTrue(yt.startsWith("https://www.youtube.com/results?search_query="))
        assertTrue(yt.contains("some") && yt.contains("Ingliz+tili+oson"))
        assertTrue(DailyLesson.imageUrl("apple").endsWith("q=apple"))
        val done = setOf(LessonStep.GRAMMAR, LessonStep.TEST)
        assertEquals(done, DailyLesson.decode(DailyLesson.encode(done)))
        assertEquals(emptySet<LessonStep>(), DailyLesson.decode(null))
    }
}
