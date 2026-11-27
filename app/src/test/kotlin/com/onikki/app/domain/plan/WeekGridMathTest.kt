package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class WeekGridMathTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun b(day: DayOfWeek, s: LocalTime, e: LocalTime?, title: String = "X") = RoutineBlock(day, s, e, title, "O'qish")

    @Test fun moveKeepsLengthAndSnaps() {
        val m = WeekGridMath.moved(b(DayOfWeek.MONDAY, t(9), t(10, 30)), DayOfWeek.WEDNESDAY, 14 * 60 + 7)
        assertEquals(DayOfWeek.WEDNESDAY, m.day)
        assertEquals(t(14, 0), m.start)
        assertEquals(t(15, 30), m.end)
    }

    @Test fun moveStaysInsideTheDay() {
        val m = WeekGridMath.moved(b(DayOfWeek.MONDAY, t(9), t(11)), DayOfWeek.MONDAY, 23 * 60)
        assertEquals(t(21, 45), m.start)
    }

    @Test fun resizeHasMinimum() {
        val x = b(DayOfWeek.MONDAY, t(9), t(10))
        assertEquals(t(11, 15), WeekGridMath.resized(x, 11 * 60 + 10).end)
        assertEquals(t(9, 15), WeekGridMath.resized(x, 8 * 60).end)
    }

    @Test fun overlappingShareColumn() {
        val a = b(DayOfWeek.MONDAY, t(9), t(11), "a")
        val c = b(DayOfWeek.MONDAY, t(10), t(12), "c")
        val d = b(DayOfWeek.MONDAY, t(11), t(12), "d")
        val e = b(DayOfWeek.MONDAY, t(13), t(14), "e")
        val l = WeekGridMath.lanes(listOf(a, c, d, e))
        assertEquals(0 to 2, l[a]); assertEquals(1 to 2, l[c]); assertEquals(0 to 2, l[d]); assertEquals(0 to 1, l[e])
    }

    @Test fun plainTimeCountsAnHour() {
        assertEquals(23 * 60 + 59, WeekGridMath.endMin(b(DayOfWeek.MONDAY, t(23), null)))
        assertEquals(6..24, WeekGridMath.hourRange(listOf(b(DayOfWeek.MONDAY, t(6, 30), t(7)), b(DayOfWeek.MONDAY, t(23), null))))
    }
}
