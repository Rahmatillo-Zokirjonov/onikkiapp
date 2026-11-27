package com.onikki.app.domain.plan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** The parts of a day's prepared material (made once by AI, kept, editable). */
enum class PackSection(val marker: String, val label: String, val icon: String) {
    GRAMMAR("GRAMMAR", "Bugungi grammatika", "📘"),
    SPEAKING("SPEAKING", "Speaking: iboralar va namuna javob", "🗣"),
    WRITING("WRITING", "Writing: namuna matn", "✍️")
}

/** The fields of a day's English programme the user can edit. */
enum class EnglishField(val label: String) {
    GRAMMAR("Grammatika"), VOCAB("Lug'at mavzusi"), LISTENING("Listening"), READING("Reading"), SPEAKING("Speaking savoli"), WRITING("Writing topshirig'i")
}

/** Prepared material, rule and editing helpers for the plan. Pure. */
object DayPack {
    /** "### GRAMMAR" … "### SPEAKING" … — the AI writes the sections in this shape. */
    fun parse(text: String): Map<PackSection, String> {
        val out = LinkedHashMap<PackSection, String>()
        var current: PackSection? = null
        val buf = StringBuilder()
        fun flush() { current?.let { c -> buf.toString().trim().takeIf { it.isNotEmpty() }?.let { out[c] = it } }; buf.clear() }
        text.lines().forEach { line ->
            val head = Regex("""^\s*#{2,}\s*([A-Za-z]+)""").find(line)?.groupValues?.get(1)?.uppercase()
            val section = head?.let { h -> PackSection.entries.firstOrNull { it.marker == h } }
            if (section != null) { flush(); current = section } else buf.appendLine(line)
        }
        flush()
        return out
    }

    fun encode(pack: Map<PackSection, String>): String =
        pack.entries.joinToString("\n\n") { (s, t) -> "### ${s.marker}\n${t.trim()}" }

    /** Which prepared section belongs to a block. */
    fun sectionFor(kind: BlockKind?): PackSection? = when (kind) {
        BlockKind.GRAMMAR, BlockKind.ENGLISH -> PackSection.GRAMMAR
        BlockKind.LISTEN_READ -> PackSection.SPEAKING
        BlockKind.WRITING -> PackSection.WRITING
        else -> null
    }

    /** The plan's own words for a block that day (exactly as in Excel), field by field. */
    fun planText(kind: BlockKind?, title: String, e: EnglishDay?): List<Pair<EnglishField?, String>> {
        if (e == null) return listOf(null to title)
        fun f(field: EnglishField, v: String) = (field to v).takeIf { v.isNotBlank() }
        return when (kind) {
            BlockKind.GRAMMAR -> listOfNotNull(f(EnglishField.GRAMMAR, e.grammar))
            BlockKind.VOCAB -> listOfNotNull(f(EnglishField.VOCAB, e.vocab))
            BlockKind.LISTEN_READ -> listOfNotNull(f(EnglishField.LISTENING, e.listening), f(EnglishField.READING, e.reading), f(EnglishField.SPEAKING, e.speaking))
            BlockKind.WRITING -> listOfNotNull(f(EnglishField.WRITING, e.writing))
            BlockKind.ENGLISH -> listOfNotNull(f(EnglishField.GRAMMAR, e.grammar), f(EnglishField.VOCAB, e.vocab))
            else -> emptyList()
        }.ifEmpty { listOf(null to title) }
    }

    fun withField(e: EnglishDay, field: EnglishField, text: String): EnglishDay = when (field) {
        EnglishField.GRAMMAR -> e.copy(grammar = text)
        EnglishField.VOCAB -> e.copy(vocab = text)
        EnglishField.LISTENING -> e.copy(listening = text)
        EnglishField.READING -> e.copy(reading = text)
        EnglishField.SPEAKING -> e.copy(speaking = text)
        EnglishField.WRITING -> e.copy(writing = text)
    }

    /** The plan with one day's English programme changed (or added). */
    fun withEnglish(plan: StudyPlan, day: EnglishDay): StudyPlan =
        plan.copy(english = (plan.english.filter { it.date != day.date } + day).sortedBy { it.date })

    /** The weekly routine with [old] replaced by [new] (null = removed). */
    fun withBlock(plan: StudyPlan, old: RoutineBlock?, new: RoutineBlock?): StudyPlan {
        val rest = if (old == null) plan.blocks else plan.blocks.filterNot { it == old }
        return plan.copy(blocks = (rest + listOfNotNull(new)).sortedWith(compareBy({ it.day.value }, { it.start })))
    }

    /** Monday to Sunday of [date]'s week. */
    fun week(date: LocalDate): List<LocalDate> {
        val monday = date.minusDays((date.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())
        return (0L..6L).map { monday.plusDays(it) }
    }

    /** A block's own end, or an hour later, for editing. */
    fun endOf(b: RoutineBlock): LocalTime = b.end ?: b.start.plusMinutes(60)
}
