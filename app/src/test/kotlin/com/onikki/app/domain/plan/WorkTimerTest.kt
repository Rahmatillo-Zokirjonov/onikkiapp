package com.onikki.app.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkTimerTest {
    private val m = 60_000L

    @Test fun startPauseResumeFinish() {
        var logs = WorkTimer.start(emptyMap(), "a", "Grammatika", 60, 0)
        logs = logs + ("a" to WorkTimer.pause(logs.getValue("a"), 25 * m))
        assertFalse(logs.getValue("a").running)
        logs = WorkTimer.start(logs, "a", "Grammatika", 60, 30 * m)
        val f = WorkTimer.finish(logs.getValue("a"), 45 * m)
        assertEquals(40L, f.minutes(99 * m)) // 25 + 15, the pause not counted
        assertTrue(f.finished)
        assertEquals(Mark.PARTIAL, WorkTimer.markFor(f, 0))
        assertEquals(67, WorkTimer.share(f, 0))
    }

    @Test fun onlyOneRuns() {
        var logs = WorkTimer.start(emptyMap(), "a", "A", 30, 0)
        logs = WorkTimer.start(logs, "b", "B", 30, 10 * m)
        assertEquals("b", WorkTimer.running(logs)?.key)
        assertEquals(10L, logs.getValue("a").minutes(50 * m))
    }

    @Test fun nearlyAllIsDone() {
        val l = WorkTimer.setMinutes(WorkLog("a", "A", plannedMin = 60), 55)
        assertEquals(Mark.DONE, WorkTimer.markFor(l, 0))
    }

    @Test fun scoreUsesRealShare() {
        val t = java.time.LocalTime.of(9, 0)
        val item = PlanItem("k", "Dars", BlockKind.CLASS, t, t.plusMinutes(60), ItemSource.PLAN)
        val worked = DayScore.workedShares(mapOf("k" to WorkTimer.setMinutes(WorkLog("k", "Dars", plannedMin = 60), 40)), 0)
        assertEquals(67, DayScore.percent(listOf(item), mapOf("k" to Mark.PARTIAL), worked))
        assertEquals(50, DayScore.percent(listOf(item), mapOf("k" to Mark.PARTIAL)))
    }

    @Test fun codecRoundTrip() {
        val logs = mapOf(
            "09:00|Dars" to WorkLog("09:00|Dars", "Dars\tA", 120_000, 5L, false, 60),
            "b" to WorkLog("b", "B", 0, null, true, 30)
        )
        val back = WorkTimer.decode(WorkTimer.encode(logs))
        assertEquals("Dars A", back.getValue("09:00|Dars").title)
        assertEquals(5L, back.getValue("09:00|Dars").runningSince)
        assertNull(back.getValue("b").runningSince)
        assertTrue(back.getValue("b").finished)
    }
}

class MissReasonsTest {
    @Test fun roundTripAndTop() {
        val m = mapOf("09:00|Dars" to "⏰ Vaqt yetmadi", "14:00|Grammatika" to "Do'stim\tkeldi")
        val back = MissReasons.decode(MissReasons.encode(m))
        assertEquals("⏰ Vaqt yetmadi", back["09:00|Dars"])
        assertEquals("Do'stim keldi", back["14:00|Grammatika"])
        val top = MissReasons.top(listOf(m, mapOf("a" to "⏰ Vaqt yetmadi"), mapOf("b" to "😴 Charchadim")))
        assertEquals("⏰ Vaqt yetmadi" to 2, top.first())
    }
}

class WorkNotesTest {
    @Test fun roundTrip() {
        val notes = mapOf("09:00|Dars" to listOf(1L to "Flexbox\ttakror", 2L to "position"), "x" to listOf(3L to "ok"))
        val back = WorkNotes.decode(WorkNotes.encode(notes))
        assertEquals(listOf(1L to "Flexbox takror", 2L to "position"), back["09:00|Dars"])
        assertEquals(listOf(3L to "ok"), back["x"])
    }
}
