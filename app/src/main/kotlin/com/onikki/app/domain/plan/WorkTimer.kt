package com.onikki.app.domain.plan

/** What the user really spent on one plan item: ▶ started, ⏸ paused, ■ finished — or typed by hand. */
data class WorkLog(
    val key: String,
    val title: String,
    /** Time counted before the current run (ms). */
    val workedMs: Long = 0,
    /** Running since (epoch ms); null = paused or not started. */
    val runningSince: Long? = null,
    val finished: Boolean = false,
    /** The planned length (minutes), to compare with. */
    val plannedMin: Long = 0
) {
    val running: Boolean get() = runningSince != null
    val started: Boolean get() = running || workedMs > 0 || finished
    fun elapsedMs(now: Long): Long = workedMs + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0)
    fun minutes(now: Long): Long = elapsedMs(now) / 60_000
}

/** ▶ ⏸ ■ for the day's items. Only one item runs at a time. Pure. */
object WorkTimer {
    /** Finished with at least this share of the plan = done, otherwise half done. */
    const val DONE_SHARE = 0.9

    /** ▶: starts (or resumes) [key]; whatever else was running is paused. */
    fun start(logs: Map<String, WorkLog>, key: String, title: String, plannedMin: Long, now: Long): Map<String, WorkLog> {
        val paused = logs.mapValues { (_, l) -> if (l.running && l.key != key) pause(l, now) else l }
        val cur = paused[key] ?: WorkLog(key, title, plannedMin = plannedMin)
        if (cur.running) return paused
        return paused + (key to cur.copy(runningSince = now, finished = false, title = title, plannedMin = plannedMin))
    }

    fun pause(l: WorkLog, now: Long): WorkLog = if (!l.running) l else l.copy(workedMs = l.elapsedMs(now), runningSince = null)

    fun finish(l: WorkLog, now: Long): WorkLog = pause(l, now).copy(finished = true)

    /** Typed by hand: "I did 40 minutes". */
    fun setMinutes(l: WorkLog, minutes: Long): WorkLog = l.copy(workedMs = minutes.coerceAtLeast(0) * 60_000, runningSince = null, finished = true)

    fun running(logs: Map<String, WorkLog>): WorkLog? = logs.values.firstOrNull { it.running }

    /** The mark a finished item gets from its real time. */
    fun markFor(l: WorkLog, now: Long): Mark = when {
        l.plannedMin <= 0 -> Mark.DONE
        l.minutes(now) >= l.plannedMin * DONE_SHARE -> Mark.DONE
        l.minutes(now) <= 0 -> Mark.MISSED
        else -> Mark.PARTIAL
    }

    /** "60 daq rejada · 40 daq qilindi (67%)". */
    fun share(l: WorkLog, now: Long): Int? = if (l.plannedMin <= 0) null else Math.round(l.minutes(now) * 100.0 / l.plannedMin).toInt()

    /** Totals over the day: (planned minutes of the items worked on, minutes really done). */
    fun totals(logs: Collection<WorkLog>, now: Long): Pair<Long, Long> =
        logs.filter { it.started }.let { list -> list.sumOf { it.plannedMin } to list.sumOf { it.minutes(now) } }

    fun encode(logs: Map<String, WorkLog>): String = logs.values.joinToString("\n") { l ->
        listOf(l.key, l.title, l.workedMs, l.runningSince ?: "", if (l.finished) 1 else 0, l.plannedMin)
            .joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') }
    }

    fun decode(text: String): Map<String, WorkLog> = text.lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        if (f.size < 6) null else runCatching {
            WorkLog(f[0], f[1], f[2].toLong(), f[3].toLongOrNull(), f[4] == "1", f[5].toLong())
        }.getOrNull()
    }.associateBy { it.key }
}

/** "Nima qilindi" — short notes written while doing an item: (epoch ms, text). Pure. */
object WorkNotes {
    fun encode(notes: Map<String, List<Pair<Long, String>>>): String = notes.flatMap { (key, list) ->
        list.map { (t, text) -> "$key\t$t\t${text.replace('\t', ' ').replace('\n', ' ')}" }
    }.joinToString("\n")

    fun decode(text: String): Map<String, List<Pair<Long, String>>> = text.lineSequence().mapNotNull { line ->
        val f = line.split('\t', limit = 3)
        if (f.size < 3) null else f[1].toLongOrNull()?.let { t -> f[0] to (t to f[2]) }
    }.groupBy({ it.first }, { it.second })
}
