package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class DayMoveTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private val day = StudyPlanParser.layout(listOf(
        RoutineBlock(DayOfWeek.MONDAY, t(9), t(10, 30), "Grammatika", "O'qish"),
        RoutineBlock(DayOfWeek.MONDAY, t(11), t(11, 30), "Telefon", "Shaxsiy"),
        RoutineBlock(DayOfWeek.MONDAY, t(14), t(16), "Dam olish", "Dam"),
        RoutineBlock(DayOfWeek.MONDAY, t(20), t(20, 30), "Bo'sh vaqt", "Dam")
    ))

    @Test
    fun swapKeepsEachLength() {
        val items = DayAdjust.apply(day, DayChanges())
        val gram = items.first { it.title == "Grammatika" }
        val call = items.first { it.title == "Telefon" }
        val after = DayAdjust.apply(day, DayAdjust.swap(DayChanges(), gram, call))
        assertEquals(t(11) to t(12, 30), after.first { it.title == "Grammatika" }.let { it.start to it.end })
        assertEquals(t(9) to t(9, 30), after.first { it.title == "Telefon" }.let { it.start to it.end })
        // Extra tasks swap too.
        val withExtra = DayChanges(extras = listOf(ExtraTask("x", "Dekanat", t(12), t(12, 15))))
        val items2 = DayAdjust.apply(day, withExtra)
        val ex = items2.first { it.title == "Dekanat" }
        val swapped = DayAdjust.swap(withExtra, ex, items2.first { it.title == "Telefon" })
        assertEquals(t(11), swapped.extras.single().start)
        assertEquals(t(11, 15), swapped.extras.single().end)
    }

    @Test
    fun freeSlotsFitTheLength() {
        val items = DayAdjust.apply(day, DayChanges())
        assertEquals(listOf(t(14) to t(15)), DayAdjust.freeSlots(items, 60))
        assertEquals(listOf(t(14) to t(14, 30), t(20) to t(20, 30)), DayAdjust.freeSlots(items, 30))
        assertEquals(listOf(t(20) to t(20, 30)), DayAdjust.freeSlots(items, 30, after = t(17)))
        assertEquals(listOf(t(15) to t(15, 30), t(20) to t(20, 30)), DayAdjust.freeSlots(items, 30, after = t(15)))
        assertTrue(DayAdjust.freeSlots(items, 180).isEmpty())
    }

    @Test
    fun movingToAnotherDay() {
        val items = DayAdjust.apply(day, DayChanges())
        val gram = items.first { it.title == "Grammatika" }
        val out = DayAdjust.takeOut(DayChanges(), gram)
        assertFalse(DayAdjust.apply(day, out).any { it.title == "Grammatika" })
        val target = DayAdjust.putIn(DayChanges(), gram, t(14) to t(15, 30), "m1", NotifyLevel.NORMAL)
        assertEquals("Grammatika", target.extras.single().title)
        assertEquals(t(15, 30), target.extras.single().end)
        val extra = DayChanges(extras = listOf(ExtraTask("x", "Dekanat", t(12), t(13))))
        assertTrue(DayAdjust.takeOut(extra, DayAdjust.apply(day, extra).first { it.title == "Dekanat" }).extras.isEmpty())
    }
}
