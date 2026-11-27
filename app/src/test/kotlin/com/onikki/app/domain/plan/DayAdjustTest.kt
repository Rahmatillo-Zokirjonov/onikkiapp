package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class DayAdjustTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun b(s: LocalTime, e: LocalTime, title: String, cat: String) = RoutineBlock(DayOfWeek.MONDAY, s, e, title, cat)

    private val day = StudyPlanParser.layout(listOf(
        b(t(11), t(12, 30), "INGLIZ: Grammatika — hafta mavzusi", "O'qish"),
        b(t(12, 30), t(12, 45), "Dam olish", "Dam"),
        b(t(12, 45), t(13, 30), "Tushlik", "Ovqat"),
        b(t(13, 30), t(14), "150 so'z yodlash (Study Skills)", "O'qish"),
        b(t(14), t(15), "Dam olish", "Dam"),
        b(t(15), t(16), "INGLIZ: Lug'at — 20 ta yangi so'z", "O'qish"),
        b(t(20, 30), t(22, 30), "Bo'sh vaqt", "Dam")
    ))

    @Test
    fun extraTaskPushesOutBlocksAndGetsSuggestions() {
        val items = DayAdjust.apply(day, DayChanges())
        // A task 11:00–12:00 hits the grammar block (1.5 h): the 14:00–15:00 rest is too short, 20:30 fits.
        val pushed = DayAdjust.displaced(items, t(11), t(12), after = t(12))
        assertEquals(1, pushed.size)
        assertEquals(BlockKind.GRAMMAR, pushed[0].item.kind)
        assertEquals(t(20, 30) to t(22), pushed[0].suggestion)
        // A task over lunch and the chain: lunch is pushed too (the user decides), free time isn't.
        val two = DayAdjust.displaced(items, t(13), t(14, 30), after = t(14, 30))
        assertEquals(listOf(BlockKind.FOOD, BlockKind.CHAIN), two.map { it.item.kind })
        // Two suggestions never take the same time.
        val (a, c) = two.map { it.suggestion!! }
        assertTrue(!c.first.isBefore(a.second) || !a.first.isBefore(c.second))
    }

    @Test
    fun movesTrimFreeTimeAndSkipsHide() {
        val gramKey = DayAdjust.key(day[0])
        val changes = DayChanges(
            extras = listOf(ExtraTask("x1", "Dekanat", t(11), t(12))),
            moves = mapOf(gramKey to (t(20, 30) to t(22))),
            skipped = setOf(DayAdjust.key(day[5]))
        )
        val items = DayAdjust.apply(day, changes)
        val moved = items.first { it.key == gramKey }
        assertEquals(ItemSource.MOVED, moved.source)
        assertEquals(t(20, 30), moved.start)
        // The 20:30–22:30 free time keeps only 22:00–22:30.
        val free = items.filter { it.free && it.start >= t(20) }
        assertEquals(listOf(t(22) to t(22, 30)), free.map { it.start to it.end })
        assertFalse(items.any { it.title.startsWith("INGLIZ: Lug'at") })
        assertTrue(items.any { it.source == ItemSource.EXTRA && it.title == "Dekanat" })
        assertFalse(items.any { it.conflict })
    }

    @Test
    fun keepingBothMarksAConflict() {
        val items = DayAdjust.apply(day, DayChanges(extras = listOf(ExtraTask("x", "Uchrashuv", t(15, 30), t(16, 30)))))
        assertTrue(items.first { it.title.startsWith("INGLIZ: Lug'at") }.conflict)
        assertTrue(items.first { it.title == "Uchrashuv" }.conflict)
        assertFalse(items.first { it.title == "Tushlik" }.conflict)
    }

    @Test
    fun suggestRespectsTakenAndFit() {
        val items = DayAdjust.apply(day, DayChanges())
        assertEquals(t(14) to t(14, 30), DayAdjust.suggest(items, 30, t(13)))
        assertEquals(t(14, 30) to t(15), DayAdjust.suggest(items, 30, t(13), taken = listOf(t(14) to t(14, 30))))
        assertNull(DayAdjust.suggest(items, 180, t(9)))
    }

    @Test
    fun codecRoundTripAndDefaults() {
        val c = DayChanges(
            extras = listOf(ExtraTask("a1", "Do'kon\tga", t(9), t(9, 30), NotifyLevel.URGENT)),
            moves = mapOf("11:00|INGLIZ: Grammatika" to (t(20, 30) to t(22))),
            skipped = setOf("15:00|INGLIZ: Lug'at")
        )
        val back = DayChangesCodec.decode(DayChangesCodec.encode(c))
        assertEquals("Do'kon ga", back.extras.single().title)
        assertEquals(NotifyLevel.URGENT, back.extras.single().level)
        assertEquals(c.moves, back.moves)
        assertEquals(c.skipped, back.skipped)
        assertEquals(NotifyLevel.IMPORTANT, NotifyLevel.default(BlockKind.CLASS))
        assertEquals(NotifyLevel.OFF, NotifyLevel.default(BlockKind.FOOD))
        assertEquals(NotifyLevel.NORMAL, NotifyLevel.default(BlockKind.GRAMMAR))
    }
}
