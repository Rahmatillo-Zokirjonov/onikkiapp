package com.onikki.app.domain.move

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A location fix: [t] epoch millis, [acc] metres. */
data class TrackPoint(val t: Long, val lat: Double, val lon: Double, val acc: Float, val speed: Float? = null)

/** Steps counted up to [t] since the previous sample. */
data class StepSample(val t: Long, val steps: Int)

/** Staying in one place for a while. */
data class Stay(val start: Long, val end: Long, val lat: Double, val lon: Double, val steps: Int) {
    val minutes: Long get() = (end - start) / 60_000
}

enum class MoveMode(val label: String, val icon: String) {
    WALK("Piyoda", "🚶"),
    FAST("Tez (yugurish / velo)", "🏃"),
    VEHICLE("Transportda", "🚌")
}

/** Going from one place to another. [path] is the route as drawn. */
data class Move(val start: Long, val end: Long, val meters: Double, val mode: MoveMode, val steps: Int, val maxKmh: Double, val path: List<TrackPoint>) {
    val minutes: Long get() = (end - start) / 60_000
    val avgKmh: Double get() = if (end > start) meters / ((end - start) / 3_600_000.0) / 1000 else 0.0
}

/** A day of movement, worked out from the recorded fixes and steps. */
data class MoveDay(
    val stays: List<Stay>,
    val moves: List<Move>,
    val steps: Int,
    val meters: Double,
    /** Minutes with real walking (enough steps in that minute). */
    val activeMinutes: Int,
    /** Stretches without walking, at least [MovementAnalysis.INACTIVE_MIN] minutes each. */
    val inactive: List<Pair<Long, Long>>,
    val maxKmh: Double
) {
    val inactiveMinutes: Long get() = inactive.sumOf { (a, b) -> (b - a) / 60_000 }
    val longestInactive: Long get() = inactive.maxOfOrNull { (a, b) -> (b - a) / 60_000 } ?: 0
}

/** Pure analysis of a day's track. */
object MovementAnalysis {
    /** Fixes worse than this are left out. */
    const val MAX_ACC = 120f
    /** A place: within this many metres of its middle… */
    const val STAY_RADIUS = 80.0
    /** …for at least this long. */
    const val STAY_MIN_MS = 10 * 60_000L
    /** Steps in a minute that count as walking. */
    const val ACTIVE_STEPS_PER_MIN = 30
    /** Shorter breaks between walks don't count as sitting. */
    const val INACTIVE_MIN = 30L
    /** Faster than this between two fixes is a GPS jump, not movement (m/s). */
    private const val JUMP_MPS = 70.0

    fun meters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    private fun dist(a: TrackPoint, b: TrackPoint) = meters(a.lat, a.lon, b.lat, b.lon)

    /** Good fixes in time order, without GPS jumps. */
    fun clean(points: List<TrackPoint>): List<TrackPoint> {
        val out = ArrayList<TrackPoint>()
        points.filter { it.acc <= MAX_ACC }.sortedBy { it.t }.forEach { p ->
            val last = out.lastOrNull()
            if (last == null) { out += p; return@forEach }
            val sec = (p.t - last.t) / 1000.0
            if (sec <= 0) return@forEach
            if (dist(last, p) / sec <= JUMP_MPS) out += p
        }
        return out
    }

    fun analyse(points: List<TrackPoint>, steps: List<StepSample>, until: Long? = null): MoveDay {
        val pts = clean(points)
        val stays = stays(pts, steps)
        val moves = moves(pts, stays, steps)
        val totalSteps = steps.sumOf { it.steps }
        val active = activeMinutes(steps)
        val end = until ?: listOfNotNull(pts.lastOrNull()?.t, steps.lastOrNull()?.t).maxOrNull() ?: 0L
        val start = listOfNotNull(pts.firstOrNull()?.t, steps.firstOrNull()?.t).minOrNull() ?: end
        return MoveDay(
            stays = stays,
            moves = moves,
            steps = totalSteps,
            meters = moves.sumOf { it.meters },
            activeMinutes = active.size,
            inactive = inactive(active, start, end, INACTIVE_MIN),
            maxKmh = moves.maxOfOrNull { it.maxKmh } ?: 0.0
        )
    }

    /** Runs of fixes that stay near their middle for at least [STAY_MIN_MS]. */
    fun stays(pts: List<TrackPoint>, steps: List<StepSample>): List<Stay> {
        val out = ArrayList<Stay>()
        var i = 0
        while (i < pts.size) {
            var j = i
            var lat = pts[i].lat
            var lon = pts[i].lon
            while (j + 1 < pts.size && meters(lat, lon, pts[j + 1].lat, pts[j + 1].lon) <= STAY_RADIUS) {
                j++
                val n = (j - i + 1).toDouble()
                lat += (pts[j].lat - lat) / n
                lon += (pts[j].lon - lon) / n
            }
            // A stay lasts until the next fix outside it was taken (the phone reports little while still).
            val end = if (j + 1 < pts.size) maxOf(pts[j].t, pts[j + 1].t - 60_000) else pts[j].t
            if (end - pts[i].t >= STAY_MIN_MS) {
                out += Stay(pts[i].t, end, lat, lon, stepsBetween(steps, pts[i].t, end))
                i = j + 1
            } else i++
        }
        return out
    }

    /** Between consecutive stays (and before the first / after the last): the way travelled. */
    fun moves(pts: List<TrackPoint>, stays: List<Stay>, steps: List<StepSample>): List<Move> {
        if (pts.size < 2) return emptyList()
        val bounds = ArrayList<Pair<Long, Long>>()
        var from = pts.first().t
        stays.forEach { s -> if (s.start > from) bounds += from to s.start; from = s.end }
        if (pts.last().t > from) bounds += from to pts.last().t
        return bounds.mapNotNull { (a, b) ->
            val path = pts.filter { it.t in a..b }
            if (path.size < 2) return@mapNotNull null
            var m = 0.0
            var max = 0.0
            val speeds = ArrayList<Double>()
            path.zipWithNext().forEach { (p, q) ->
                val d = dist(p, q)
                val sec = (q.t - p.t) / 1000.0
                m += d
                if (sec > 0) {
                    val v = d / sec
                    speeds += v
                    max = maxOf(max, v)
                }
                q.speed?.let { max = maxOf(max, it.toDouble()) }
            }
            if (m < 150) return@mapNotNull null // standing about, not a trip
            val median = speeds.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }
            val mode = when {
                median < 2.5 -> MoveMode.WALK
                median < 7.0 -> MoveMode.FAST
                else -> MoveMode.VEHICLE
            }
            Move(path.first().t, path.last().t, m, mode, stepsBetween(steps, a, b), max * 3.6, path)
        }
    }

    fun stepsBetween(steps: List<StepSample>, a: Long, b: Long): Int = steps.filter { it.t in a..b }.sumOf { it.steps }

    /** Minute starts (epoch ms) with at least [ACTIVE_STEPS_PER_MIN] steps (a batched sample is spread over its minutes). */
    fun activeMinutes(steps: List<StepSample>): List<Long> {
        val perMinute = HashMap<Long, Double>()
        var prev: Long? = null
        steps.sortedBy { it.t }.forEach { s ->
            val start = prev?.takeIf { s.t - it in 1..10 * 60_000L } ?: (s.t - 60_000)
            val minutes = ((s.t - start) / 60_000).coerceAtLeast(1)
            for (k in 0 until minutes) {
                val minute = (start / 60_000 + k) * 60_000
                perMinute[minute] = (perMinute[minute] ?: 0.0) + s.steps.toDouble() / minutes
            }
            prev = s.t
        }
        return perMinute.filterValues { it >= ACTIVE_STEPS_PER_MIN }.keys.sorted()
    }

    /** Gaps of at least [minMinutes] without an active minute, between [from] and [to]. */
    fun inactive(active: List<Long>, from: Long, to: Long, minMinutes: Long): List<Pair<Long, Long>> {
        val gaps = ArrayList<Pair<Long, Long>>()
        // Gaps between the end of one active minute and the start of the next.
        var cursor = from
        active.forEach { a -> if (a - cursor >= minMinutes * 60_000) gaps += cursor to a; cursor = maxOf(cursor, a + 60_000) }
        if (to - cursor >= minMinutes * 60_000) gaps += cursor to to
        return gaps
    }

    /** How long since the last walking minute (for the "turing, yuring" reminder). */
    fun sittingFor(active: List<Long>, since: Long, now: Long): Long = (now - maxOf(since, (active.lastOrNull() ?: since) + 60_000)).coerceAtLeast(0) / 60_000
}

/** A day's track as text lines (one fix or step sample per line), appended as it's recorded. */
object TrackCodec {
    fun point(p: TrackPoint): String = "P\t${p.t}\t${p.lat}\t${p.lon}\t${p.acc}\t${p.speed ?: ""}"
    fun steps(s: StepSample): String = "S\t${s.t}\t${s.steps}"

    fun decode(text: String): Pair<List<TrackPoint>, List<StepSample>> {
        val pts = ArrayList<TrackPoint>()
        val st = ArrayList<StepSample>()
        text.lineSequence().forEach { line ->
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "P" -> pts += TrackPoint(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toFloat(), f.getOrNull(5)?.toFloatOrNull())
                    "S" -> st += StepSample(f[1].toLong(), f[2].toInt())
                }
            }
        }
        return pts to st
    }
}

/** What the user did during one plan block (a class, study time…), by the track. */
data class BlockCheck(val title: String, val start: Long, val end: Long, val walkMinutes: Int, val steps: Int, val moves: List<Move>, val meters: Double) {
    /** Walked or travelled noticeably when sitting still was planned. */
    val moving: Boolean get() = walkMinutes >= 5 || meters >= 300 || moves.any { it.mode == MoveMode.VEHICLE }
}

object PlanMoveCheck {
    /** For each focus block (title, start..end in epoch ms): the walking minutes, steps and trips inside it. */
    fun check(day: MoveDay, steps: List<StepSample>, blocks: List<Triple<String, Long, Long>>): List<BlockCheck> {
        val active = MovementAnalysis.activeMinutes(steps)
        return blocks.filter { (_, a, b) -> b > a }.map { (title, a, b) ->
            val inside = day.moves.filter { it.start < b && a < it.end }
            BlockCheck(
                title = title,
                start = a,
                end = b,
                walkMinutes = active.count { it in a until b },
                steps = MovementAnalysis.stepsBetween(steps, a, b),
                moves = inside,
                meters = inside.sumOf { m ->
                    m.path.zipWithNext().filter { (p, q) -> p.t >= a && q.t <= b }.sumOf { (p, q) -> MovementAnalysis.meters(p.lat, p.lon, q.lat, q.lon) }
                }
            )
        }
    }
}

/** A place the user named ("Uy", "Universitet"…). */
data class Place(val name: String, val lat: Double, val lon: Double)

/** Time spent at one place over the day (a named place, or a spot visited without a name). */
data class PlaceTotal(val place: Place?, val lat: Double, val lon: Double, val minutes: Long, val visits: Int)

object Places {
    /** A stay this close to a named place is at that place. */
    const val RADIUS = 150.0

    fun at(lat: Double, lon: Double, places: List<Place>): Place? =
        places.map { it to MovementAnalysis.meters(lat, lon, it.lat, it.lon) }.filter { it.second <= RADIUS }.minByOrNull { it.second }?.first

    /** Stays grouped by place (unnamed stays near each other count as one spot), longest first. */
    fun totals(stays: List<Stay>, places: List<Place>): List<PlaceTotal> {
        val groups = ArrayList<Triple<Place?, Pair<Double, Double>, MutableList<Stay>>>()
        stays.forEach { s ->
            val named = at(s.lat, s.lon, places)
            val g = groups.firstOrNull { (p, c, _) ->
                if (named != null) p == named else p == null && MovementAnalysis.meters(s.lat, s.lon, c.first, c.second) <= RADIUS
            }
            if (g != null) g.third += s else groups += Triple(named, (named?.lat ?: s.lat) to (named?.lon ?: s.lon), mutableListOf(s))
        }
        return groups.map { (p, c, list) -> PlaceTotal(p, c.first, c.second, list.sumOf { it.minutes }, list.size) }.sortedByDescending { it.minutes }
    }

    fun encode(places: List<Place>): String = places.joinToString("\n") { "${it.name.replace('\t', ' ').replace('\n', ' ')}\t${it.lat}\t${it.lon}" }

    fun decode(text: String): List<Place> = text.lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        if (f.size < 3 || f[0].isBlank()) null else runCatching { Place(f[0], f[1].toDouble(), f[2].toDouble()) }.getOrNull()
    }.toList()
}
