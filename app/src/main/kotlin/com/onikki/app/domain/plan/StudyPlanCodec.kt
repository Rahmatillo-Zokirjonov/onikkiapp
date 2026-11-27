package com.onikki.app.domain.plan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** The imported plan as plain text lines (one record per line, tab-separated), for a file in the app. */
object StudyPlanCodec {
    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(plan: StudyPlan): String = buildString {
        plan.blocks.forEach { b ->
            appendLine(listOf("R", b.day.value, b.start, b.end ?: "", clean(b.title), clean(b.category)).joinToString("\t"))
        }
        plan.english.forEach { e ->
            appendLine(listOf("E", e.date, e.week, e.grammar, e.vocab, e.listening, e.reading, e.speaking, e.writing).joinToString("\t") { clean(it.toString()) })
        }
        plan.tips.forEach { appendLine("T\t${clean(it)}") }
    }

    fun decode(text: String): StudyPlan {
        val blocks = ArrayList<RoutineBlock>()
        val english = ArrayList<EnglishDay>()
        val tips = ArrayList<String>()
        text.lineSequence().forEach { line ->
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "R" -> blocks += RoutineBlock(DayOfWeek.of(f[1].toInt()), LocalTime.parse(f[2]), f[3].takeIf { it.isNotEmpty() }?.let(LocalTime::parse), f[4], f.getOrElse(5) { "" })
                    "E" -> english += EnglishDay(LocalDate.parse(f[1]), f[2].toInt(), f[3], f[4], f[5], f[6], f[7], f[8])
                    "T" -> tips += f[1]
                }
            }
        }
        return StudyPlan(blocks, english, tips)
    }
}
