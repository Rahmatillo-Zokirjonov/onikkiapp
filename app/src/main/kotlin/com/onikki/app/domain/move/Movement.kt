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
    val maxKmh: Double,
    /** Stretches with no record at all (the phone stopped the app) — nothing is known about them. */
    val gaps: List<Pair<Long, Long>> = emptyList()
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

    /** Without any record (fix, steps or the service's 5-minute heartbeat) for this long, the app wasn't running. */
    const val GAP_MS = 20 * 60_000L

    /**
     * [beats] — the service's heartbeats (it was running, nothing moved enough for a new fix):
     * they carry the place you're at forward in time, and show where recording stopped.
     */
    fun analyse(points: List<TrackPoint>, steps: List<StepSample>, until: Long? = null, beats: List<Long> = emptyList()): MoveDay {
        val pts = clean(points)
        val end = until ?: listOfNotNull(pts.lastOrNull()?.t, steps.lastOrNull()?.t, beats.maxOrNull()).maxOrNull() ?: 0L
        val start = listOfNotNull(pts.firstOrNull()?.t, steps.firstOrNull()?.t, beats.minOrNull()).minOrNull() ?: end
        val gaps = if (beats.isEmpty()) emptyList() else gaps((pts.map { it.t } + steps.map { it.t } + beats).sorted(), end)
        val active = activeMinutes(steps)
        val stays = merge(stays(pts, steps, beats, until, gaps))
        val moves = moves(pts, stays, steps)
        return MoveDay(
            stays = stays,
            moves = moves,
            steps = steps.sumOf { it.steps },
            meters = moves.sumOf { it.meters },
            activeMinutes = active.size,
            // Unknown time isn't counted as sitting.
            inactive = subtract(inactive(active, start, end, INACTIVE_MIN), gaps).filter { (a, b) -> b - a >= INACTIVE_MIN * 60_000 },
            maxKmh = moves.maxOfOrNull { it.maxKmh } ?: 0.0,
            gaps = gaps
        )
    }

    /** Silences longer than [GAP_MS] between records, and from the last record to [end]. */
    fun gaps(times: List<Long>, end: Long): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        times.zipWithNext().forEach { (a, b) -> if (b - a > GAP_MS) out += a to b }
        times.lastOrNull()?.let { last -> if (end - last > GAP_MS) out += last to end }
        return out
    }

    /** [ranges] minus [holes]. */
    fun subtract(ranges: List<Pair<Long, Long>>, holes: List<Pair<Long, Long>>): List<Pair<Long, Long>> =
        holes.fold(ranges) { acc, (ha, hb) ->
            acc.flatMap { (a, b) ->
                if (hb <= a || ha >= b) listOf(a to b)
                else listOfNotNull((a to ha).takeIf { ha > a }, (hb to b).takeIf { b > hb })
            }
        }

    /** How far a fix may wander from the place's middle and still be "there" (indoor fixes jump). */
    private fun radiusFor(p: TrackPoint): Double = maxOf(STAY_RADIUS, minOf(p.acc.toDouble(), 150.0) + 40.0)

    /** A fix away from the place that comes back within this time was a jump, not a trip. */
    private const val RETURN_MS = 5 * 60_000L
    private const val JUMP_LIMIT = 400.0

    /**
     * Places: fixes that keep near their middle for at least [STAY_MIN_MS]. A fix or two jumping away
     * and back within [RETURN_MS] doesn't end the stay. A stay lasts until you walk off (the steps show
     * it) or the next fix elsewhere; the last one runs on while the service's heartbeats say it was on.
     */
    fun stays(pts: List<TrackPoint>, steps: List<StepSample>, beats: List<Long> = emptyList(), until: Long? = null, gaps: List<Pair<Long, Long>> = emptyList()): List<Stay> {
        val out = ArrayList<Stay>()
        val active = activeMinutes(steps)
        var i = 0
        while (i < pts.size) {
            var lat = pts[i].lat
            var lon = pts[i].lon
            var n = 1
            var last = i
            var k = i + 1
            while (k < pts.size) {
                val p = pts[k]
                if (meters(lat, lon, p.lat, p.lon) <= radiusFor(p)) {
                    n++
                    lat += (p.lat - lat) / n
                    lon += (p.lon - lon) / n
                    last = k
                    k++
                    continue
                }
                // Away: a jump if a later fix is back here soon and nothing went far.
                val back = (k + 1 until pts.size).firstOrNull { j ->
                    pts[j].t - p.t <= RETURN_MS && meters(lat, lon, pts[j].lat, pts[j].lon) <= radiusFor(pts[j])
                }
                if (back != null && (k until back).all { j -> meters(lat, lon, pts[j].lat, pts[j].lon) <= JUMP_LIMIT }) {
                    k = back
                    continue
                }
                break
            }
            val from = pts[i].t
            val next = pts.getOrNull(last + 1)
            val end = if (next != null) {
                // Left when the last walk before the next fix elsewhere began (walks around the place
                // earlier don't count), or a minute before that fix.
                val walking = active.filter { it >= pts[last].t && it < next.t }
                val leaving = if (walking.isEmpty() || next.t - walking.last() > 10 * 60_000) null else {
                    var from = walking.last()
                    for (m in walking.asReversed()) if (from - m <= 2 * 60_000) from = m else break
                    from
                }
                maxOf(pts[last].t, leaving ?: (next.t - 60_000))
            } else {
                // The current place: on while the service was alive (its heartbeats), up to now.
                val alive = beats.filter { it >= pts[last].t }.maxOrNull() ?: pts[last].t
                val gapAfter = gaps.firstOrNull { (a, _) -> a >= pts[last].t }?.first
                when {
                    gapAfter != null -> minOf(alive, gapAfter).coerceAtLeast(pts[last].t)
                    until != null && beats.isNotEmpty() && until - alive <= GAP_MS -> until
                    else -> alive
                }
            }
            if (end - from >= STAY_MIN_MS) {
                out += Stay(from, end, lat, lon, stepsBetween(steps, from, end))
                i = last + 1
            } else i++
        }
        return out
    }

    /** Neighbouring stays at the same place with a short break between them are one stay. */
    fun merge(stays: List<Stay>): List<Stay> {
        val out = ArrayList<Stay>()
        stays.sortedBy { it.start }.forEach { s ->
            val prev = out.lastOrNull()
            if (prev != null && s.start - prev.end <= 15 * 60_000 && meters(prev.lat, prev.lon, s.lat, s.lon) <= 150) {
                val w1 = (prev.end - prev.start).coerceAtLeast(1).toDouble()
                val w2 = (s.end - s.start).coerceAtLeast(1).toDouble()
                out[out.size - 1] = Stay(
                    prev.start, maxOf(prev.end, s.end),
                    (prev.lat * w1 + s.lat * w2) / (w1 + w2), (prev.lon * w1 + s.lon * w2) / (w1 + w2),
                    prev.steps + s.steps
                )
            } else out += s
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

    /** Steps per minute when walking — a sample is spread over just the minutes it takes to walk them. */
    private const val CADENCE = 100

    /**
     * Minute starts (epoch ms) with at least [ACTIVE_STEPS_PER_MIN] steps. A sample counts the steps since
     * the one before; they are put in the last minutes before it at walking pace (100 steps ≈ 1 minute),
     * never further back than the previous sample — so a short walk after a long sit still counts.
     */
    fun activeMinutes(steps: List<StepSample>): List<Long> {
        val perMinute = HashMap<Long, Double>()
        var prev: Long? = null
        steps.sortedBy { it.t }.forEach { s ->
            val room = prev?.let { ((s.t - it) / 60_000).coerceIn(1, 10) } ?: 1
            val minutes = Math.ceil(s.steps / CADENCE.toDouble()).toLong().coerceIn(1, room)
            // The steps were walked before the sample: its minute is the one ending at it.
            val end = (s.t - 1) / 60_000
            for (k in 0 until minutes) {
                val minute = (end - k) * 60_000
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
    fun beat(t: Long): String = "H\t$t"

    /** Fixes, step samples and heartbeats. */
    fun decode(text: String): Triple<List<TrackPoint>, List<StepSample>, List<Long>> {
        val pts = ArrayList<TrackPoint>()
        val st = ArrayList<StepSample>()
        val beats = ArrayList<Long>()
        text.lineSequence().forEach { line ->
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "P" -> pts += TrackPoint(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toFloat(), f.getOrNull(5)?.toFloatOrNull())
                    "S" -> st += StepSample(f[1].toLong(), f[2].toInt())
                    "H" -> beats += f[1].toLong()
                }
            }
        }
        return Triple(pts, st, beats)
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
    /** A stay this close to a named place is at that place (a campus has buildings far apart). */
    const val RADIUS = 300.0
    /** Unnamed stays this close together are one spot. */
    private const val SPOT = 150.0

    fun at(lat: Double, lon: Double, places: List<Place>): Place? =
        places.map { it to MovementAnalysis.meters(lat, lon, it.lat, it.lon) }.filter { it.second <= RADIUS }.minByOrNull { it.second }?.first

    /** Stays grouped by place (unnamed stays near each other count as one spot), longest first. */
    fun totals(stays: List<Stay>, places: List<Place>): List<PlaceTotal> {
        val groups = ArrayList<Triple<Place?, Pair<Double, Double>, MutableList<Stay>>>()
        stays.forEach { s ->
            val named = at(s.lat, s.lon, places)
            val g = groups.firstOrNull { (p, c, _) ->
                if (named != null) p == named else p == null && MovementAnalysis.meters(s.lat, s.lon, c.first, c.second) <= SPOT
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
