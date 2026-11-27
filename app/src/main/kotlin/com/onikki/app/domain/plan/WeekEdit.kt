package com.onikki.app.domain.plan

import java.time.DayOfWeek

/** The categories a block can have (they decide its colour; "INGLIZ: …" titles become English blocks). */
val BLOCK_CATEGORIES = listOf("O'qish", "Dars", "Shaxsiy", "Ovqat", "Dam")

/** Building the weekly routine by hand, without Excel. Pure. */
object WeekEdit {
    val EMPTY = StudyPlan(emptyList(), emptyList(), emptyList())

    fun blocksOf(plan: StudyPlan, day: DayOfWeek): List<RoutineBlock> = plan.blocks.filter { it.day == day }.sortedBy { it.start }

    /**
     * [from]'s blocks copied to the [to] days. [replace]: those days lose their own blocks first;
     * otherwise the copies are added (a block with the same time and title isn't doubled).
     */
    fun copyDay(plan: StudyPlan, from: DayOfWeek, to: Set<DayOfWeek>, replace: Boolean): StudyPlan {
        val source = blocksOf(plan, from)
        val targets = to - from
        val kept = plan.blocks.filter { !(replace && it.day in targets) }
        val copies = targets.flatMap { d -> source.map { it.copy(day = d) } }
            .filter { c -> kept.none { it.day == c.day && it.start == c.start && it.title == c.title } }
        return plan.copy(blocks = (kept + copies).sortedWith(compareBy({ it.day.value }, { it.start })))
    }

    fun clearDay(plan: StudyPlan, day: DayOfWeek): StudyPlan = plan.copy(blocks = plan.blocks.filter { it.day != day })

    /**
     * Last week's changes of a day added to this week's same day: its extra tasks (with new ids),
     * moves, skips and renames — what this week already has wins.
     */
    fun repeat(current: DayChanges, last: DayChanges, newId: (Int) -> String): DayChanges {
        val have = current.extras.map { it.title to it.start }.toSet()
        val extras = last.extras.filter { (it.title to it.start) !in have }.mapIndexed { i, x -> x.copy(id = newId(i)) }
        return DayChanges(
            extras = current.extras + extras,
            moves = last.moves + current.moves,
            skipped = current.skipped + last.skipped,
            titles = last.titles + current.titles
        )
    }

    fun isEmpty(c: DayChanges): Boolean = c.extras.isEmpty() && c.moves.isEmpty() && c.skipped.isEmpty() && c.titles.isEmpty()
}
