package com.onikki.app.domain.move

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementAnalysisTest {
    private val t0 = 1_800_000_000_000L
    private fun min(m: Int) = t0 + m * 60_000L
    // ~111 m per 0.001° latitude
    private fun p(m: Int, lat: Double, lon: Double = 69.0, acc: Float = 20f) = TrackPoint(min(m), lat, lon, acc)

    /** At home 0–30, walk north ~1.1 km in 15 min, at university 45–90. */
    private val walkDay = buildList {
        (0..30 step 5).forEach { add(p(it, 41.0)) }
        (31..44).forEach { add(p(it, 41.0 + (it - 30) * 0.0007)) }
        (45..90 step 5).forEach { add(p(it, 41.0105)) }
    }
    private val walkSteps = (31..44).map { StepSample(min(it), 100) }

    @Test fun findsStaysAndWalk() {
        val d = MovementAnalysis.analyse(walkDay, walkSteps)
        assertEquals(2, d.stays.size)
        assertEquals(1, d.moves.size)
        assertEquals(MoveMode.WALK, d.moves[0].mode)
        assertTrue(d.meters in 900.0..1300.0)
        assertEquals(1400, d.steps)
    }

    @Test fun fastTripIsVehicle() {
        val pts = listOf(p(0, 41.0), p(12, 41.0)) + (13..20).map { p(it, 41.0 + (it - 12) * 0.006) } + listOf(p(21, 41.048), p(35, 41.048))
        val d = MovementAnalysis.analyse(pts, emptyList())
        assertEquals(MoveMode.VEHICLE, d.moves.single().mode)
        assertTrue(d.maxKmh > 30)
    }

    @Test fun dropsJumpsAndBadFixes() {
        val pts = listOf(p(0, 41.0), p(1, 42.0), p(2, 41.0001), p(3, 41.5, acc = 500f))
        assertEquals(2, MovementAnalysis.clean(pts).size)
    }

    @Test fun inactiveStretches() {
        val steps = listOf(StepSample(min(10), 60), StepSample(min(100), 60))
        val active = MovementAnalysis.activeMinutes(steps)
        assertEquals(2, active.size)
        val gaps = MovementAnalysis.inactive(active, min(0), min(150), 30)
        assertEquals(listOf(min(10) to min(99), min(100) to min(150)), gaps)
    }

    @Test fun batchedStepsSpreadOverMinutes() {
        // 300 steps reported after 5 minutes: walked at walking pace, ~3 minutes of it
        val steps = listOf(StepSample(min(0), 1), StepSample(min(5), 300))
        assertEquals(3, MovementAnalysis.activeMinutes(steps).size)
    }

    @Test fun codecRoundTrip() {
        val a = TrackPoint(t0, 41.123456, 69.654321, 12.5f, 1.4f)
        val b = TrackPoint(t0 + 1, 41.0, 69.0, 8f, null)
        val s = StepSample(t0 + 2, 42)
        val text = listOf(TrackCodec.point(a), TrackCodec.point(b), TrackCodec.steps(s), "garbage").joinToString("\n")
        val (pts, st) = TrackCodec.decode(text)
        assertEquals(listOf(a, b), pts)
        assertEquals(listOf(s), st)
    }

    @Test fun classTimeWalkingIsFlagged() {
        val d = MovementAnalysis.analyse(walkDay, walkSteps)
        val checks = PlanMoveCheck.check(d, walkSteps, listOf(
            Triple("Dars: Matematika", min(30), min(50)),
            Triple("Dars: Fizika", min(50), min(90))
        ))
        assertTrue(checks[0].moving)
        assertTrue(checks[0].walkMinutes >= 10)
        assertTrue(checks[0].meters > 500)
        assertFalse(checks[1].moving)
        assertEquals(0, checks[1].steps)
    }
}

class IndoorStayTest {
    private val t0 = 1_800_000_000_000L
    private fun min(m: Int) = t0 + m * 60_000L
    // Indoors a phone reports ~100 m accuracy.
    private fun p(m: Int, lat: Double, acc: Float = 100f) = TrackPoint(min(m), lat, 69.0, acc)

    @Test fun indoorJumpsDoNotBreakTheStay() {
        // At the university 0–240 min; Wi-Fi fixes wander up to ~120 m and one jumps 300 m and back.
        val pts = (0..240 step 20).map { m -> p(m, 41.0 + (if (m % 40 == 0) 0.0 else 0.0011)) } + p(101, 41.0027) + p(103, 41.0)
        val d = MovementAnalysis.analyse(pts.sortedBy { it.t }, emptyList())
        assertEquals(1, d.stays.size)
        assertEquals(240L, d.stays[0].minutes)
    }

    @Test fun heartbeatsCarryTheStayToNow() {
        // One fix on arrival, then only the service's heartbeats (no movement → no new fixes).
        val pts = listOf(p(0, 41.0))
        val beats = (5..180 step 5).map { min(it) }
        val d = MovementAnalysis.analyse(pts, emptyList(), until = min(182), beats = beats)
        assertEquals(1, d.stays.size)
        assertEquals(182L, d.stays[0].minutes)
        assertTrue(d.gaps.isEmpty())
    }

    @Test fun stoppedAppShowsAsGap() {
        val pts = listOf(p(0, 41.0))
        val beats = listOf(min(5), min(10), min(15), min(100), min(105))
        val d = MovementAnalysis.analyse(pts, emptyList(), until = min(106), beats = beats)
        assertEquals(listOf(min(15) to min(100)), d.gaps)
        // The stay isn't stretched over the unknown time.
        assertEquals(15L, d.stays.single().minutes)
        // Unknown time isn't counted as sitting.
        assertTrue(d.inactive.none { (a, b) -> a < min(100) && b > min(15) })
    }

    @Test fun shortCorridorWalkAfterLongSitCounts() {
        // 9 minutes still, then 110 steps in a minute.
        val steps = listOf(StepSample(min(0), 5), StepSample(min(10), 110))
        assertTrue(MovementAnalysis.activeMinutes(steps).isNotEmpty())
    }

    @Test fun walkingInsideDoesNotEndTheStayEarly() {
        // At the uni from 0; walks the corridor at 60; leaves at 200 (walking 200–210); next fix far away at 212.
        val pts = listOf(p(0, 41.0), p(120, 41.0003), p(212, 41.02))
        val steps = listOf(StepSample(min(61), 120), StepSample(min(62), 120)) + (201..210).map { StepSample(min(it), 110) }
        val d = MovementAnalysis.analyse(pts, steps)
        // Ends when the walk out began (±2 min of step batching), not at the corridor walk at 60.
        assertTrue(kotlin.math.abs(d.stays[0].end - min(200)) <= 2 * 60_000)
    }
}
