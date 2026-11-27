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
        // 300 steps reported after 5 minutes = 60/min → 5 active minutes
        val steps = listOf(StepSample(min(0), 1), StepSample(min(5), 300))
        assertEquals(5, MovementAnalysis.activeMinutes(steps).size)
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
