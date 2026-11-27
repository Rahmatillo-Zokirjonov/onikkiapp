package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class WeekEditTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private val mon = listOf(
        RoutineBlock(DayOfWeek.MONDAY, t(9), t(10), "INGLIZ: Grammatika", "O'qish"),
        RoutineBlock(DayOfWeek.MONDAY, t(13), t(13, 45), "Tushlik", "Ovqat")
    )
    private val tue = RoutineBlock(DayOfWeek.TUESDAY, t(8), t(9, 20), "DARS: Tarix", "Dars")

    @Test
    fun copyingADayReplacesOrAdds() {
        val plan = StudyPlan(mon + tue, emptyList(), emptyList())
        val replaced = WeekEdit.copyDay(plan, DayOfWeek.MONDAY, setOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY), replace = true)
        assertEquals(listOf("INGLIZ: Grammatika", "Tushlik"), WeekEdit.blocksOf(replaced, DayOfWeek.TUESDAY).map { it.title })
        assertEquals(2, WeekEdit.blocksOf(replaced, DayOfWeek.WEDNESDAY).size)
        val added = WeekEdit.copyDay(plan, DayOfWeek.MONDAY, setOf(DayOfWeek.TUESDAY), replace = false)
        assertEquals(listOf("DARS: Tarix", "INGLIZ: Grammatika", "Tushlik"), WeekEdit.blocksOf(added, DayOfWeek.TUESDAY).map { it.title })
        // Copying again adds no doubles; the source day never copies onto itself.
        val twice = WeekEdit.copyDay(added, DayOfWeek.MONDAY, setOf(DayOfWeek.TUESDAY, DayOfWeek.MONDAY), replace = false)
        assertEquals(3, WeekEdit.blocksOf(twice, DayOfWeek.TUESDAY).size)
        assertEquals(2, WeekEdit.blocksOf(twice, DayOfWeek.MONDAY).size)
        assertTrue(WeekEdit.blocksOf(WeekEdit.clearDay(plan, DayOfWeek.MONDAY), DayOfWeek.MONDAY).isEmpty())
        assertEquals(1, WeekEdit.clearDay(plan, DayOfWeek.MONDAY).blocks.size)
    }

    @Test
    fun repeatingLastWeek() {
        val last = DayChanges(
            extras = listOf(ExtraTask("a", "Sport zal", t(18), t(19)), ExtraTask("b", "Dekanat", t(12), t(12, 30))),
            moves = mapOf("09:00|INGLIZ: Grammatika" to (t(20) to t(21))),
            skipped = setOf("13:00|Tushlik")
        )
        val current = DayChanges(extras = listOf(ExtraTask("z", "Sport zal", t(18), t(19))), moves = mapOf("09:00|INGLIZ: Grammatika" to (t(10) to t(11))))
        val merged = WeekEdit.repeat(current, last) { i -> "new$i" }
        assertEquals(listOf("Sport zal", "Dekanat"), merged.extras.map { it.title }) // no double "Sport zal"
        assertEquals("new0", merged.extras[1].id)
        assertEquals(t(10) to t(11), merged.moves["09:00|INGLIZ: Grammatika"]) // this week's own change wins
        assertEquals(setOf("13:00|Tushlik"), merged.skipped)
        assertTrue(WeekEdit.isEmpty(DayChanges()))
    }
}
