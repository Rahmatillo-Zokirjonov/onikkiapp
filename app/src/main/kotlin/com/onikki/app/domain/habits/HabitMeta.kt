package com.onikki.app.domain.habits

import com.onikki.app.domain.plan.NotifyLevel
import java.time.LocalTime

/**
 * What a habit has beyond its schedule: how much it matters (1–3), the time of day it's done (it then
 * reminds and shows in the day plan) and how loudly it reminds.
 */
data class HabitMeta(val importance: Int = 2, val time: LocalTime? = null, val level: NotifyLevel = NotifyLevel.NORMAL) {
    val stars: String get() = "★".repeat(importance.coerceIn(1, 3)) + "☆".repeat(3 - importance.coerceIn(1, 3))

    companion object {
        val IMPORTANCE = listOf(1 to "Oddiy", 2 to "Muhim", 3 to "Juda muhim")

        fun encode(m: HabitMeta): String = listOf(m.importance, m.time ?: "", m.level.name).joinToString("|")

        fun decode(text: String?): HabitMeta {
            val f = text?.split('|') ?: return HabitMeta()
            return HabitMeta(
                importance = f.getOrNull(0)?.toIntOrNull()?.coerceIn(1, 3) ?: 2,
                time = f.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
                level = f.getOrNull(2)?.let { runCatching { NotifyLevel.valueOf(it) }.getOrNull() } ?: NotifyLevel.NORMAL
            )
        }
    }
}

/** The habits list in the order that helps most today. Pure. */
object HabitOrder {
    enum class Group(val label: String) { TODO("Bugun qilinadi"), DONE("Bugun bajarildi ✓"), REST("Bugun dam") }

    fun groupOf(s: HabitStats): Group = when {
        !s.isActiveToday -> Group.REST
        s.isDoneToday -> Group.DONE
        else -> Group.TODO
    }

    /** To do first (most important, then earliest time), then done, then resting today. */
    fun sorted(stats: List<HabitStats>, meta: (Long) -> HabitMeta): List<HabitStats> =
        stats.sortedWith(
            compareBy<HabitStats>({ groupOf(it).ordinal }, { -meta(it.habit.id).importance }, { meta(it.habit.id).time ?: LocalTime.MAX }, { it.habit.name })
        )
}
