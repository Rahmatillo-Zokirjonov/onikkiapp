package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class ActualTimeTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private val day = StudyPlanParser.layout(listOf(
        RoutineBlock(DayOfWeek.MONDAY, t(12, 45), t(13, 30), "Tushlik", "Ovqat"),
        RoutineBlock(DayOfWeek.MONDAY, t(13, 30), t(14), "150 so'z", "O'qish"),
        RoutineBlock(DayOfWeek.MONDAY, t(14), t(14, 30), "INGLIZ: Lug'at", "O'qish"),
        RoutineBlock(DayOfWeek.MONDAY, t(15), t(16), "Dam olish", "Dam"),
        RoutineBlock(DayOfWeek.MONDAY, t(16), t(17), "INGLIZ: Writing", "O'qish")
    ))

    private fun at(items: List<PlanItem>, title: String) = items.first { it.title == title }.let { it.start to it.end }

    @Test
    fun finishingEarlyCutsTheTime() {
        val items = DayAdjust.apply(day, DayChanges())
        val lunch = items.first { it.title == "Tushlik" }
        val c = DayAdjust.finishAt(DayChanges(), lunch, t(13, 5))
        assertEquals(t(12, 45) to t(13, 5), at(DayAdjust.apply(day, c), "Tushlik"))
        // Outside the item: nothing changes.
        assertEquals(DayChanges(), DayAdjust.finishAt(DayChanges(), lunch, t(14)))
    }

    @Test
    fun extendingPushesWhatComesAfterUntilAGap() {
        val items = DayAdjust.apply(day, DayChanges())
        val lunch = items.first { it.title == "Tushlik" }
        val pushed = DayAdjust.apply(day, DayAdjust.extend(items, DayChanges(), lunch, 15, shiftRest = true))
        assertEquals(t(12, 45) to t(13, 45), at(pushed, "Tushlik"))
        assertEquals(t(13, 45) to t(14, 15), at(pushed, "150 so'z"))
        assertEquals(t(14, 15) to t(14, 45), at(pushed, "INGLIZ: Lug'at"))
        // The 14:30-15:00 gap absorbed the rest: writing keeps its time.
        assertEquals(t(16) to t(17), at(pushed, "INGLIZ: Writing"))
        val alone = DayAdjust.apply(day, DayAdjust.extend(items, DayChanges(), lunch, 15, shiftRest = false))
        assertEquals(t(13, 30) to t(14), at(alone, "150 so'z"))
        assertEquals(true, alone.first { it.title == "150 so'z" }.conflict)
    }
}
