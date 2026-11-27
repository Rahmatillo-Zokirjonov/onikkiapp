package com.onikki.app.ui.move

import com.onikki.app.domain.move.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitGapsTest {
    private fun p(sec: Long, lat: Double) = TrackPoint(sec * 1000, lat, 69.0, 10f)

    @Test fun longBreakBecomesGap() {
        // Dense every 5 s, then 10 min and ~1.1 km with nothing recorded, then dense again.
        val path = (0..6).map { p(it * 5L, 41.0 + it * 0.0001) } + (0..6).map { p(630 + it * 5L, 41.011 + it * 0.0001) }
        val (parts, holes) = splitGaps(path)
        assertEquals(2, parts.size)
        assertEquals(1, holes.size)
        assertEquals(30_000L, holes[0].first.t)
    }

    @Test fun shortPauseIsKept() {
        // Waiting 4 min at a traffic light (same spot) is not a gap.
        val path = listOf(p(0, 41.0), p(5, 41.0001), p(245, 41.0002), p(250, 41.0003))
        val (parts, holes) = splitGaps(path)
        assertEquals(1, parts.size)
        assertEquals(0, holes.size)
    }
}
