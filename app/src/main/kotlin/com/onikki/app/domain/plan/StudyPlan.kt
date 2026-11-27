package com.onikki.app.domain.plan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** What a block of the day is, for its colour, its explanation and what the app offers for it. */
enum class BlockKind(val label: String, val icon: String, val english: Boolean = false) {
    GRAMMAR("Grammatika", "📘", true),
    VOCAB("Lug'at", "📗", true),
    CHAIN("150 so'z", "🔗", true),
    LISTEN_READ("Listening + Reading", "🎧", true),
    WRITING("Writing", "✍️", true),
    ENGLISH("Ingliz tili", "🇬🇧", true),
    CLASS("Dars", "🏫"),
    STUDY("O'qish", "📚"),
    FOOD("Ovqat", "🍽"),
    REST("Dam olish", "☕"),
    PERSONAL("Shaxsiy", "🙂"),
    SLEEP("Uyqu", "🌙")
}

/** One block of the weekly routine ("Kunlik reja"); [end] is null for a plain time ("23:00 Uxlash"). */
data class RoutineBlock(val day: DayOfWeek, val start: LocalTime, val end: LocalTime?, val title: String, val category: String) {
    val kind: BlockKind get() = StudyPlanParser.kindOf(title, category)
}

/** One day of the English programme ("Ingliz kunlik dastur"). */
data class EnglishDay(
    val date: LocalDate,
    val week: Int,
    val grammar: String,
    val vocab: String,
    val listening: String,
    val reading: String,
    val speaking: String,
    val writing: String
)

/** The imported plan: the weekly routine, the dated English programme and the standing rules. */
data class StudyPlan(val blocks: List<RoutineBlock>, val english: List<EnglishDay>, val tips: List<String>) {
    fun blocksOn(date: LocalDate): List<RoutineBlock> = blocks.filter { it.day == date.dayOfWeek }.sortedBy { it.start }
    fun englishOn(date: LocalDate): EnglishDay? = english.firstOrNull { it.date == date }
    val isEmpty: Boolean get() = blocks.isEmpty() && english.isEmpty()
}

/** A block placed on a date, with a real end (a plain time lasts until the next block, at most an hour). */
data class DayBlock(val block: RoutineBlock, val start: LocalTime, val end: LocalTime) {
    val minutes: Long get() = ChronoUnit.MINUTES.between(start, end).coerceAtLeast(0)
    fun isNow(now: LocalTime): Boolean = !now.isBefore(start) && now.isBefore(end)
}

/** Reads the plan out of the Excel sheets and lays a day out. Pure. */
object StudyPlanParser {
    private val DAYS = listOf(
        "dushanba" to DayOfWeek.MONDAY, "seshanba" to DayOfWeek.TUESDAY, "chorshanba" to DayOfWeek.WEDNESDAY,
        "payshanba" to DayOfWeek.THURSDAY, "juma" to DayOfWeek.FRIDAY, "shanba" to DayOfWeek.SATURDAY, "yakshanba" to DayOfWeek.SUNDAY
    )
    private val TIME = Regex("""(\d{1,2})[:.](\d{2})""")

    fun parse(sheets: Map<String, List<List<String>>>, today: LocalDate): StudyPlan {
        val routine = sheet(sheets, "kunlik reja")?.let(::routine).orEmpty()
        val english = sheet(sheets, "kunlik dastur")?.let { english(it, today) }.orEmpty()
        val tips = sheet(sheets, "ingliz tili reja")?.let(::tips).orEmpty()
        return StudyPlan(routine, english, tips)
    }

    private fun sheet(sheets: Map<String, List<List<String>>>, name: String) =
        sheets.entries.firstOrNull { it.key.lowercase().contains(name) }?.value

    /** Day headers ("Dushanba", "Yakshanba (bo'sh kun)") and their rows "06:00–07:00 | ish | toifa". */
    fun routine(rows: List<List<String>>): List<RoutineBlock> {
        val out = ArrayList<RoutineBlock>()
        var day: DayOfWeek? = null
        rows.forEach { r ->
            val a = r.getOrNull(0).orEmpty().trim()
            val title = r.getOrNull(1).orEmpty().trim()
            val header = DAYS.firstOrNull { (n, _) -> a.lowercase().startsWith(n) && (a.length == n.length || !a[n.length].isLetter()) }
            if (header != null && title.isEmpty()) { day = header.second; return@forEach }
            val d = day ?: return@forEach
            val (start, end) = timeRange(a) ?: return@forEach
            if (title.isEmpty()) return@forEach
            out += RoutineBlock(d, start, end, title, r.getOrNull(2).orEmpty().trim())
        }
        return out
    }

    /** "06:00–07:00" → 06:00 to 07:00; "23:00" → 23:00 with no end. */
    fun timeRange(text: String): Pair<LocalTime, LocalTime?>? {
        val times = TIME.findAll(text).mapNotNull { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
        }.toList()
        return times.firstOrNull()?.let { it to times.getOrNull(1) }
    }

    /** The dated programme: the header row names the columns (Hafta, Sana, Grammatika, Lug'at …). */
    fun english(rows: List<List<String>>, today: LocalDate): List<EnglishDay> {
        val headerAt = rows.indexOfFirst { r -> r.any { it.trim().equals("Sana", true) } && r.any { it.lowercase().startsWith("grammatika") } }
        if (headerAt < 0) return emptyList()
        val header = rows[headerAt].map { it.trim().lowercase() }
        fun col(name: String) = header.indexOfFirst { it.startsWith(name) }
        val cWeek = col("hafta"); val cDate = col("sana"); val cGram = col("grammatika"); val cVocab = col("lug'at")
        val cListen = col("listening"); val cRead = col("reading"); val cSpeak = col("speaking"); val cWrite = col("writing")
        return rows.drop(headerAt + 1).mapNotNull { r ->
            // A line break inside a cell ("20 so'z" ⏎ "+ V3: …") becomes " / ", as the parts are separate.
            fun at(c: Int) = if (c < 0) "" else r.getOrNull(c).orEmpty().trim().replace(Regex("""\s*\n\s*"""), " / ")
            val date = date(at(cDate), today) ?: return@mapNotNull null
            EnglishDay(date, at(cWeek).toDoubleOrNull()?.toInt() ?: 0, at(cGram), at(cVocab), at(cListen), at(cRead), at(cSpeak), at(cWrite))
        }
    }

    /** "30.11" → the 30 November nearest to [today] (the plan runs across New Year). */
    fun date(text: String, today: LocalDate): LocalDate? {
        val m = Regex("""^(\d{1,2})\.(\d{1,2})(?:\.(\d{2,4}))?$""").find(text.trim()) ?: return null
        val d = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { y -> return runCatching { LocalDate.of(if (y < 100) 2000 + y else y, mo, d) }.getOrNull() }
        return (today.year - 1..today.year + 1).mapNotNull { y -> runCatching { LocalDate.of(y, mo, d) }.getOrNull() }
            .minByOrNull { kotlin.math.abs(ChronoUnit.DAYS.between(today, it)) }
    }

    /** The standing rules ("• Har gapni katta harf bilan …"). */
    fun tips(rows: List<List<String>>): List<String> = rows.mapNotNull { r ->
        if (r.getOrNull(0)?.trim() == "•") r.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } else null
    }

    fun kindOf(title: String, category: String): BlockKind {
        val t = title.lowercase()
        val c = category.lowercase()
        return when {
            t.startsWith("dars:") || c == "dars" -> BlockKind.CLASS
            t.contains("150 so'z") -> BlockKind.CHAIN
            t.startsWith("ingliz") -> when {
                t.contains("grammatika") && !t.contains("takrorlash") && !t.contains("test") -> BlockKind.GRAMMAR
                t.contains("lug'at") || t.contains("so'zini takrorlash") -> BlockKind.VOCAB
                t.contains("listening") || t.contains("reading") -> BlockKind.LISTEN_READ
                t.contains("writing") -> BlockKind.WRITING
                else -> BlockKind.ENGLISH
            }
            t.startsWith("uxlash") -> BlockKind.SLEEP
            c == "ovqat" -> BlockKind.FOOD
            c == "dam" -> BlockKind.REST
            c == "o'qish" -> BlockKind.STUDY
            else -> BlockKind.PERSONAL
        }
    }

    /** The day's blocks with real ends: a block without an end lasts until the next one (at most 60 min). */
    fun layout(blocks: List<RoutineBlock>): List<DayBlock> {
        val sorted = blocks.sortedBy { it.start }
        return sorted.mapIndexed { i, b ->
            val next = sorted.getOrNull(i + 1)?.start
            // An hour later, or the day's end if that runs past midnight.
            val cap = b.start.plusMinutes(60).let { if (it.isAfter(b.start)) it else LocalTime.MAX }
            val end = b.end ?: if (next != null && next.isAfter(b.start) && next.isBefore(cap)) next else cap
            DayBlock(b, b.start, end)
        }
    }

    /** The block on now, and the next one to start. */
    fun nowAndNext(day: List<DayBlock>, now: LocalTime): Pair<DayBlock?, DayBlock?> =
        day.firstOrNull { it.isNow(now) } to day.firstOrNull { it.start.isAfter(now) }
}
