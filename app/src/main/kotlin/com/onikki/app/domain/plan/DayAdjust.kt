package com.onikki.app.domain.plan

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** How loudly a block announces itself when it starts. URGENT covers the screen like an alarm. */
enum class NotifyLevel(val label: String, val icon: String) {
    OFF("O'chiq", "🔕"),
    NORMAL("Oddiy", "🔔"),
    IMPORTANT("Muhim", "📣"),
    URGENT("Juda muhim", "🚨");

    companion object {
        /** Out of the box: classes matter most, meals and rest stay quiet. */
        fun default(kind: BlockKind): NotifyLevel = when (kind) {
            BlockKind.CLASS -> IMPORTANT
            BlockKind.FOOD, BlockKind.REST, BlockKind.SLEEP -> OFF
            else -> NORMAL
        }
    }
}

/** A task the day brought that the plan didn't have ("kutilmagan ish"). */
data class ExtraTask(val id: String, val title: String, val start: LocalTime, val end: LocalTime, val level: NotifyLevel = NotifyLevel.IMPORTANT)

/** What the user changed on one date: extra tasks, blocks moved to another time, blocks left out. */
data class DayChanges(
    val extras: List<ExtraTask> = emptyList(),
    val moves: Map<String, Pair<LocalTime, LocalTime>> = emptyMap(),
    val skipped: Set<String> = emptySet(),
    /** A block renamed for this day only (plan key → new title). */
    val titles: Map<String, String> = emptyMap()
)

enum class ItemSource { PLAN, MOVED, EXTRA, HABIT }

/** One line of the adjusted day. [key] is stable for a plan block (its time and title in the plan). */
data class PlanItem(
    val key: String,
    val title: String,
    val kind: BlockKind?,
    val start: LocalTime,
    val end: LocalTime,
    val source: ItemSource,
    val block: DayBlock? = null,
    val extra: ExtraTask? = null,
    val conflict: Boolean = false,
    /** A habit with a time (shown in the day, ticked off — not moved or swapped). */
    val habitId: Long? = null,
    val icon: String? = null,
    val done: Boolean = false
) {
    val minutes: Long get() = ChronoUnit.MINUTES.between(start, end).coerceAtLeast(0)
    /** Free time ("Dam olish", "Bo'sh vaqt") that other things may take. */
    val free: Boolean get() = source == ItemSource.PLAN && kind == BlockKind.REST
    fun overlaps(s: LocalTime, e: LocalTime): Boolean = start.isBefore(e) && s.isBefore(end)
    fun isNow(now: LocalTime): Boolean = !now.isBefore(start) && now.isBefore(end)
}

/** A plan block that a new task pushes out, with where it could go instead. */
data class Displaced(val item: PlanItem, val suggestion: Pair<LocalTime, LocalTime>?)

/**
 * The day as it really goes: the plan, with extra tasks added, blocks moved or left out, and the free
 * time trimmed around whatever took it. Suggests where a pushed-out block can move. Pure.
 */
object DayAdjust {
    /** Free time shorter than this isn't shown or offered. */
    const val MIN_FREE = 10L

    fun key(b: DayBlock): String = "${StudyPlanParserTime.hhmm(b.start)}|${b.block.title}"

    /** The id a block's notification level is saved under: the same block every week. */
    fun levelKey(day: DayOfWeek, b: DayBlock): String = "${day.value}|${key(b)}"

    fun apply(blocks: List<DayBlock>, changes: DayChanges): List<PlanItem> {
        val plan = blocks.filter { key(it) !in changes.skipped }.map { b ->
            val k = key(b)
            val moved = changes.moves[k]
            val title = changes.titles[k] ?: b.block.title
            if (moved != null) PlanItem(k, title, b.block.kind, moved.first, moved.second, ItemSource.MOVED, block = b)
            else PlanItem(k, title, b.block.kind, b.start, b.end, ItemSource.PLAN, block = b)
        }
        val extras = changes.extras.map { PlanItem("x:${it.id}", it.title, null, it.start, it.end, ItemSource.EXTRA, extra = it) }
        val taken = (plan.filter { it.source == ItemSource.MOVED } + extras)
        // Free time gives way to what was put into it.
        val trimmed = plan.flatMap { item ->
            if (!item.free) listOf(item) else cut(item, taken)
        }
        val all = (trimmed + extras).sortedWith(compareBy({ it.start }, { it.end }))
        val busy = all.filter { !it.free }
        return all.map { item ->
            if (item.free) item
            else item.copy(conflict = busy.any { it !== item && it.overlaps(item.start, item.end) })
        }
    }

    /** [item] minus the parts [taken] covers; pieces shorter than [MIN_FREE] minutes are dropped. */
    private fun cut(item: PlanItem, taken: List<PlanItem>): List<PlanItem> {
        var pieces = listOf(item.start to item.end)
        taken.filter { it.overlaps(item.start, item.end) }.forEach { t ->
            pieces = pieces.flatMap { (s, e) ->
                if (!(t.start.isBefore(e) && s.isBefore(t.end))) listOf(s to e)
                else listOfNotNull((s to t.start).takeIf { t.start.isAfter(s) }, (t.end to e).takeIf { t.end.isBefore(e) })
            }
        }
        return pieces.filter { ChronoUnit.MINUTES.between(it.first, it.second) >= MIN_FREE }
            .mapIndexed { i, (s, e) -> item.copy(key = if (i == 0) item.key else "${item.key}#$i", start = s, end = e) }
    }

    /** The plan blocks a task from [start] to [end] would push out (free time doesn't count). */
    fun displaced(day: List<PlanItem>, start: LocalTime, end: LocalTime, after: LocalTime): List<Displaced> {
        val hit = day.filter { it.source != ItemSource.EXTRA && it.source != ItemSource.HABIT && !it.free && it.kind != BlockKind.SLEEP && it.overlaps(start, end) }
        // Each suggestion takes its slot, so two pushed-out blocks don't get the same free time.
        val taken = ArrayList<Pair<LocalTime, LocalTime>>()
        taken += start to end
        return hit.map { item ->
            val slot = suggest(day, item.minutes, maxOf(after, end), taken)
            slot?.let { taken += it }
            Displaced(item, slot)
        }
    }


    /** Exchanges the times of [a] and [b]: each starts where the other did, keeping its own length. */
    fun swap(changes: DayChanges, a: PlanItem, b: PlanItem): DayChanges = place(place(changes, a, b.start), b, a.start)

    private fun place(c: DayChanges, item: PlanItem, start: LocalTime): DayChanges {
        val end = start.plusMinutes(item.minutes).let { if (!it.isAfter(start)) LocalTime.MAX else it }
        val extra = item.extra
        return if (extra != null) c.copy(extras = c.extras.map { if (it.id == extra.id) it.copy(start = start, end = end) else it })
        else c.copy(moves = c.moves + (item.key to (start to end)))
    }


    /** [item] really ended at [now] (earlier than planned): its time is cut, the rest becomes free time. */
    fun finishAt(c: DayChanges, item: PlanItem, now: LocalTime): DayChanges {
        if (!now.isAfter(item.start) || !now.isBefore(item.end)) return c
        val extra = item.extra
        return if (extra != null) c.copy(extras = c.extras.map { if (it.id == extra.id) it.copy(end = now) else it })
        else c.copy(moves = c.moves + (item.key to (item.start to now)))
    }

    /**
     * [item] runs [minutes] longer. With [shiftRest] the busy items after it that the longer one would
     * run into move on by as much as needed, one after another, until a gap absorbs the delay.
     */
    fun extend(day: List<PlanItem>, c: DayChanges, item: PlanItem, minutes: Long, shiftRest: Boolean): DayChanges {
        val newEnd = item.end.plusMinutes(minutes).let { if (!it.isAfter(item.end)) LocalTime.MAX else it }
        var out = setTime(c, item, item.start, newEnd)
        if (!shiftRest) return out
        var cursor = newEnd
        day.filter { it.key != item.key && !it.free && it.habitId == null && !it.start.isBefore(item.start) }
            .sortedBy { it.start }
            .forEach { next ->
                if (!next.start.isBefore(cursor)) return out
                val end = cursor.plusMinutes(next.minutes).let { if (!it.isAfter(cursor)) LocalTime.MAX else it }
                out = setTime(out, next, cursor, end)
                cursor = end
            }
        return out
    }

    private fun setTime(c: DayChanges, item: PlanItem, start: LocalTime, end: LocalTime): DayChanges {
        val extra = item.extra
        return if (extra != null) c.copy(extras = c.extras.map { if (it.id == extra.id) it.copy(start = start, end = end) else it })
        else c.copy(moves = c.moves + (item.key to (start to end)))
    }

    /** Takes [item] off its day: a plan block is left out, an extra task removed. */
    fun takeOut(c: DayChanges, item: PlanItem): DayChanges {
        val extra = item.extra
        return if (extra != null) c.copy(extras = c.extras.filter { it.id != extra.id })
        else c.copy(skipped = c.skipped + item.key, moves = c.moves - item.key)
    }

    /** Puts [item] on another day at [slot], as a task of that day. */
    fun putIn(c: DayChanges, item: PlanItem, slot: Pair<LocalTime, LocalTime>, id: String, level: NotifyLevel): DayChanges =
        c.copy(extras = c.extras + ExtraTask(id, item.title, slot.first, slot.second, level))

    /** Every free time of a day where [minutes] fit (from [after] on), earliest first. */
    fun freeSlots(day: List<PlanItem>, minutes: Long, after: LocalTime? = null): List<Pair<LocalTime, LocalTime>> =
        day.filter { it.free }.mapNotNull { f ->
            val s = if (after != null && after.isAfter(f.start)) after else f.start
            val e = s.plusMinutes(minutes)
            if (e.isAfter(s) && !e.isAfter(f.end)) s to e else null
        }

    /** The earliest free time from [after] that fits [minutes], avoiding [taken]. */
    fun suggest(day: List<PlanItem>, minutes: Long, after: LocalTime, taken: List<Pair<LocalTime, LocalTime>> = emptyList()): Pair<LocalTime, LocalTime>? {
        day.filter { it.free }.forEach { f ->
            var s = maxOf(f.start, after)
            // Skip past anything already taken inside this free time.
            taken.sortedBy { it.first }.forEach { (ts, te) -> if (ts.isBefore(s.plusMinutes(minutes)) && s.isBefore(te)) s = maxOf(s, te) }
            val e = s.plusMinutes(minutes)
            if (!e.isAfter(f.end) && e.isAfter(s)) return s to e
        }
        return null
    }
}

/** Shared time formatting for the plan code. */
object StudyPlanParserTime {
    fun hhmm(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)
}

/** A day's changes as text lines, for a small file per date. */
object DayChangesCodec {
    fun encode(c: DayChanges): String = buildString {
        c.extras.forEach { x -> appendLine(listOf("X", x.id, x.title.replace('\t', ' ').replace('\n', ' '), x.start, x.end, x.level.name).joinToString("\t")) }
        c.moves.forEach { (k, v) -> appendLine(listOf("M", k, v.first, v.second).joinToString("\t")) }
        c.skipped.forEach { appendLine("S\t$it") }
        c.titles.forEach { (k, v) -> appendLine("T\t$k\t${v.replace('\t', ' ').replace('\n', ' ')}") }
    }

    fun decode(text: String): DayChanges {
        val extras = ArrayList<ExtraTask>()
        val moves = LinkedHashMap<String, Pair<LocalTime, LocalTime>>()
        val skipped = LinkedHashSet<String>()
        val titles = LinkedHashMap<String, String>()
        text.lineSequence().forEach { line ->
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "X" -> extras += ExtraTask(f[1], f[2], LocalTime.parse(f[3]), LocalTime.parse(f[4]), NotifyLevel.valueOf(f[5]))
                    "M" -> moves[f[1]] = LocalTime.parse(f[2]) to LocalTime.parse(f[3])
                    "S" -> skipped += f[1]
                    "T" -> titles[f[1]] = f[2]
                }
            }
        }
        return DayChanges(extras, moves, skipped, titles)
    }
}
