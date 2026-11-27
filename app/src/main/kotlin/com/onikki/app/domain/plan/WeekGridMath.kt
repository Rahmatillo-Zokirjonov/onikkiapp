package com.onikki.app.domain.plan

import java.time.DayOfWeek
import java.time.LocalTime

/** The week as a timetable: moving and stretching blocks, and laying overlapping ones side by side. Pure. */
object WeekGridMath {
    const val STEP = 15
    private const val DAY_END = 24 * 60 - 1

    fun minuteOf(t: LocalTime): Int = t.hour * 60 + t.minute
    fun timeOf(m: Int): LocalTime = m.coerceIn(0, DAY_END).let { LocalTime.of(it / 60, it % 60) }
    fun snap(minutes: Int, step: Int = STEP): Int = Math.round(minutes / step.toFloat()) * step

    fun startMin(b: RoutineBlock): Int = minuteOf(b.start)
    fun endMin(b: RoutineBlock): Int = minuteOf(DayPack.endOf(b)).let { if (it <= startMin(b)) DAY_END else it }

    /** The block on [day] from [startMinute], keeping its length and staying inside the day. */
    fun moved(b: RoutineBlock, day: DayOfWeek, startMinute: Int): RoutineBlock {
        val len = endMin(b) - startMin(b)
        val start = snap(startMinute).coerceIn(0, (DAY_END - len) / STEP * STEP)
        return b.copy(day = day, start = timeOf(start), end = timeOf(start + len))
    }

    /** The block ending at [endMinute] (at least [STEP] minutes long). */
    fun resized(b: RoutineBlock, endMinute: Int): RoutineBlock {
        val end = snap(endMinute).coerceIn(startMin(b) + STEP, DAY_END)
        return b.copy(end = timeOf(end))
    }

    fun replace(plan: StudyPlan, old: RoutineBlock, new: RoutineBlock): StudyPlan = DayPack.withBlock(plan, old, new)

    /** Overlapping blocks of one day share the column: block → (its lane, lanes in its group). */
    fun lanes(blocks: List<RoutineBlock>): Map<RoutineBlock, Pair<Int, Int>> {
        val out = HashMap<RoutineBlock, Pair<Int, Int>>()
        val sorted = blocks.sortedWith(compareBy({ startMin(it) }, { -endMin(it) }))
        var group = ArrayList<Pair<RoutineBlock, Int>>()
        var groupEnd = -1
        val laneEnds = ArrayList<Int>()
        fun flush() {
            val n = (group.maxOfOrNull { it.second } ?: -1) + 1
            group.forEach { (b, lane) -> out[b] = lane to n }
            group = ArrayList(); laneEnds.clear()
        }
        sorted.forEach { b ->
            if (startMin(b) >= groupEnd) { flush(); groupEnd = -1 }
            val lane = laneEnds.indexOfFirst { it <= startMin(b) }.let { if (it < 0) { laneEnds += 0; laneEnds.size - 1 } else it }
            laneEnds[lane] = endMin(b)
            group += b to lane
            groupEnd = maxOf(groupEnd, endMin(b))
        }
        flush()
        return out
    }

    /** The hours to show: from the earliest start to the latest end (at least 07:00–22:00). */
    fun hourRange(blocks: List<RoutineBlock>): IntRange {
        val first = (blocks.minOfOrNull { startMin(it) } ?: (7 * 60)) / 60
        val last = ((blocks.maxOfOrNull { endMin(it) } ?: (22 * 60)) + 59) / 60
        return minOf(first, 7)..maxOf(last, 22).coerceAtMost(24)
    }
}
