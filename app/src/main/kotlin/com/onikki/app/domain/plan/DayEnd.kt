package com.onikki.app.domain.plan

import com.onikki.app.domain.vocab.AnswerCheck
import com.onikki.app.domain.vocab.ImportedWord
import com.onikki.app.domain.vocab.Verdict
import java.time.LocalDate
import kotlin.random.Random

/** How a block went: done, half done, or not done. */
enum class Mark(val label: String, val icon: String, val weight: Double) {
    DONE("Bajarildi", "✓", 1.0),
    PARTIAL("Qisman", "½", 0.5),
    MISSED("Qilinmadi", "✗", 0.0)
}

/** One day's result: how much of the plan was done and how much English was learned (null = not yet). */
data class DayResult(val date: LocalDate, val done: Int?, val test: Int?)

/** Scoring the day: each block counts by its length, so 1.5 h of grammar weighs more than a phone call. Pure. */
object DayScore {
    /** The blocks that are marked at the end of the day (not free time or sleep). */
    fun markable(items: List<PlanItem>): List<PlanItem> = items.filter { !it.free && it.kind != BlockKind.SLEEP && it.minutes > 0 }

    /** Percent of the planned time done (marked blocks only); null while nothing is marked. */
    fun percent(items: List<PlanItem>, marks: Map<String, Mark>, worked: Map<String, Double> = emptyMap()): Int? {
        val marked = markable(items).filter { it.key in marks || it.key in worked }
        val total = marked.sumOf { it.minutes }
        if (total == 0L) return null
        val got = marked.sumOf { it.minutes * (worked[it.key]?.coerceIn(0.0, 1.0) ?: marks.getValue(it.key).weight) }
        return Math.round(got * 100 / total).toInt()
    }

    /** The English share: the same, for English blocks only. */
    fun englishPercent(items: List<PlanItem>, marks: Map<String, Mark>, worked: Map<String, Double> = emptyMap()): Int? =
        percent(items.filter { it.kind?.english == true }, marks, worked)

    /** Finished items with a real time: their share of the plan (for [percent]). */
    fun workedShares(logs: Map<String, WorkLog>, now: Long): Map<String, Double> =
        logs.values.filter { it.finished && it.plannedMin > 0 }.associate { it.key to it.minutes(now).toDouble() / it.plannedMin }

    fun encodeMarks(marks: Map<String, Mark>): String = marks.entries.joinToString("\n") { "${it.key}\t${it.value.name}" }

    fun decodeMarks(text: String): Map<String, Mark> = text.lineSequence().mapNotNull { line ->
        val i = line.lastIndexOf('\t')
        if (i <= 0) null else runCatching { line.substring(0, i) to Mark.valueOf(line.substring(i + 1)) }.getOrNull()
    }.toMap()
}

enum class TestSection(val label: String, val icon: String) {
    VOCAB("Bugungi so'zlar", "📗"),
    CHAIN("150 so'z", "🔗"),
    GRAMMAR("Grammatika", "📘")
}

/** A grammar question from the AI: four options, [answer] is the right one's index. */
data class GrammarQ(val question: String, val options: List<String>, val answer: Int)

/** One question of the day's test: with [options] it's a choice, without them the answer is typed. */
data class TestQuestion(val section: TestSection, val prompt: String, val answer: String, val options: List<String> = emptyList(), val hint: String? = null) {
    val typed: Boolean get() = options.isEmpty()
}

/** The day's English test: today's words, the chain's new words and the grammar topic. Pure. */
object DayTest {
    const val VOCAB_QUESTIONS = 10
    const val CHAIN_QUESTIONS = 5

    fun build(dayWords: List<ImportedWord>, chainWords: List<ImportedWord>, grammar: List<GrammarQ>, random: Random = Random.Default): List<TestQuestion> {
        val vocab = dayWords.shuffled(random).take(VOCAB_QUESTIONS).mapIndexed { i, w ->
            // Half recognised (choose the meaning), half recalled (write the English).
            if (i % 2 == 0 && dayWords.size >= 4) {
                val wrong = dayWords.filter { it.english != w.english }.map { primary(it.uzbek) }.distinct().filter { it != primary(w.uzbek) }.shuffled(random).take(3)
                TestQuestion(TestSection.VOCAB, w.english, primary(w.uzbek), (wrong + primary(w.uzbek)).shuffled(random))
            } else TestQuestion(TestSection.VOCAB, primary(w.uzbek), w.english, hint = "inglizcha yozing")
        }
        val chain = chainWords.shuffled(random).take(CHAIN_QUESTIONS).map { w ->
            TestQuestion(TestSection.CHAIN, primary(w.uzbek), w.english, hint = "zanjir so'zi — inglizcha yozing")
        }
        val gram = grammar.mapNotNull { g ->
            g.options.getOrNull(g.answer)?.let { TestQuestion(TestSection.GRAMMAR, g.question, it, g.options) }
        }
        return vocab + chain + gram
    }

    private fun primary(uzbek: String) = uzbek.split(',', ';', '/').first().trim()

    fun isRight(q: TestQuestion, input: String): Boolean =
        if (q.typed) AnswerCheck.judge(input, listOf(q.answer)) != Verdict.WRONG
        else AnswerCheck.normalize(input) == AnswerCheck.normalize(q.answer)

    /** Percent right per section and overall (by question count). */
    fun score(results: List<Pair<TestQuestion, Boolean>>): Pair<Int?, Map<TestSection, Int>> {
        if (results.isEmpty()) return null to emptyMap()
        val per = results.groupBy { it.first.section }.mapValues { (_, r) -> r.count { it.second } * 100 / r.size }
        return results.count { it.second } * 100 / results.size to per
    }

    /** "question | a | b | c | d | 2" lines (the number is the right option, 1-based). */
    fun parseGrammar(text: String): List<GrammarQ> = text.lines().mapNotNull { line ->
        val p = line.split('|').map { it.trim() }
        if (p.size < 6) return@mapNotNull null
        val n = p[5].filter(Char::isDigit).toIntOrNull() ?: return@mapNotNull null
        val options = p.subList(1, 5)
        if (n !in 1..4 || p[0].isEmpty() || options.any { it.isEmpty() }) null else GrammarQ(p[0], options, n - 1)
    }
}

/** Why a block wasn't done — kept with the mark, to see what gets in the way most. Pure. */
object MissReasons {
    val COMMON = listOf(
        "⏰ Vaqt yetmadi",
        "😴 Charchadim",
        "🤒 Kasal bo'ldim",
        "⚡ Kutilmagan ish chiqdi",
        "🧠 Unutdim",
        "🛋 Dangasalik qildim",
        "🔄 Rejani o'zgartirdim",
        "📵 Telefon / chalg'idim"
    )

    fun encode(reasons: Map<String, String>): String =
        reasons.entries.joinToString("\n") { "${it.key}\t${it.value.replace('\t', ' ').replace('\n', ' ')}" }

    fun decode(text: String): Map<String, String> = text.lineSequence().mapNotNull { line ->
        val i = line.lastIndexOf('\t')
        if (i <= 0 || i == line.length - 1) null else line.substring(0, i) to line.substring(i + 1)
    }.toMap()

    /** The most frequent reasons over some days: (reason, times), most first. */
    fun top(days: List<Map<String, String>>, n: Int = 3): List<Pair<String, Int>> =
        days.flatMap { it.values }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
}
