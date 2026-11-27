package com.onikki.app.domain.grammar

import kotlin.random.Random

/** A topic's lesson goes through three steps, easy to hard; each opens after the one before is passed. */
enum class LessonStage(val label: String, val what: String, val kinds: Set<GrammarKind>) {
    RECOGNISE("1. Tanish", "To'g'ri variantni tanlang", setOf(GrammarKind.CHOICE)),
    PRACTISE("2. Mashq", "Bo'sh joyni to'g'ri shakl bilan to'ldiring", setOf(GrammarKind.GAP)),
    MASTER("3. Mustahkamlash", "Xatoni tuzating va gapni o'zgartiring", setOf(GrammarKind.FIX, GrammarKind.TRANSFORM))
}

/** The staged lesson and the link from the Excel programme's day text to the app's topics. Pure. */
object GrammarLessons {
    const val STAGE_SIZE = 6
    /** Accuracy a stage needs to count as passed. */
    const val PASS = 80

    /** A stage's exercises: its own kinds first; if the topic has too few, the nearest other kinds fill in. */
    fun exercises(pool: List<GrammarExercise>, stage: LessonStage, recentKeys: List<String>, random: Random): List<GrammarExercise> {
        val own = pool.filter { it.kind in stage.kinds }
        val others = pool.filter { it.kind !in stage.kinds }
            .sortedBy { kotlin.math.abs(it.kind.ordinal - stage.kinds.minOf { k -> k.ordinal }) }
        val picked = GrammarBank.session(own, recentKeys, random, STAGE_SIZE)
        return if (picked.size >= STAGE_SIZE) picked
        else picked + others.distinctBy { it.key }.filter { o -> picked.none { it.key == o.key } }.take(STAGE_SIZE - picked.size)
    }

    /** Stages passed (0–3) after a finished round of [stage] with [accuracy]. */
    fun passed(before: Int, stage: LessonStage, accuracy: Int): Int =
        if (accuracy >= PASS) maxOf(before, stage.ordinal + 1) else before

    /** Whether [stage] can be started when [passed] stages are done. */
    fun open(stage: LessonStage, passed: Int): Boolean = stage.ordinal <= passed

    /**
     * Words in the Excel day text ("some / any: tasdiq gapda some …") that point to a topic. Longer,
     * more specific phrases weigh more ("present perfect va past simple" beats "present perfect").
     */
    private val ALIASES: Map<String, List<String>> = mapOf(
        "a1-be" to listOf("to be", "am / is / are", "isn't / aren't"),
        "a1-present-simple" to listOf("present simple", "don't / doesn't", "doesn't"),
        "a1-present-continuous" to listOf("present continuous"),
        "a1-articles" to listOf("article", "a / an / the"),
        "a1-there-is" to listOf("there is", "there are"),
        "a1-can" to listOf("can / can't", "can't"),
        "a1-prep-time" to listOf("at / on / in"),
        "a1-questions" to listOf("question words", "so'roq so'zlari"),
        "a2-past-simple" to listOf("past simple"),
        "a2-past-continuous" to listOf("past continuous", "when / while"),
        "a2-will-going-to" to listOf("will va be going to", "going to", "will / be going to"),
        "a2-comparatives" to listOf("qiyosiy", "orttirma", "-er, more", "the -est", "as ... as", "comparative", "superlative", "good→better"),
        "a2-countable" to listOf("some / any", "much / many", "a lot of", "how much", "something / anything", "sanaladigan"),
        "a2-present-perfect" to listOf("present perfect", "ever / never", "already / yet", "since / for", "have / has + v3"),
        "a2-frequency" to listOf("tezlik ravish", "always, usually", "frequency"),
        "a2-must-have-to" to listOf("must / have to"),
        "a2-should" to listOf("should / shouldn't", "should"),
        "a2-ing-to" to listOf("+ -ing", "gerund", "to + fe'l", "enjoy doing", "-ing yoki to"),
        "b1-perfect-vs-past" to listOf("present perfect va past simple", "perfect va past simple farqi"),
        "b1-past-perfect" to listOf("past perfect", "had + v3"),
        "b1-first-conditional" to listOf("first conditional", "if + present, will", "unless", "zero conditional", "1-tur"),
        "b1-second-conditional" to listOf("second conditional", "if + past, would", "2-tur"),
        "b1-passive" to listOf("passive", "was / were + v3", "am / is / are + v3", "active → passive"),
        "b1-relative" to listOf("relative clause", "who / which", "whose / where"),
        "b1-reported" to listOf("reported speech", "say / tell"),
        "b1-might-may" to listOf("might / may", "might / may / could"),
        "b2-past-deduction" to listOf("must have", "can't have", "should have"),
        "b2-wish" to listOf("i wish", "wish +"),
        "b2-would-rather" to listOf("would rather", "had better", "high time"),
        "b2-future-perfect" to listOf("future continuous", "future perfect"),
        "b2-passive-advanced" to listOf("it is said", "is said to", "believed that"),
        "b2-linking" to listOf("linking words", "although", "however", "because va so"),
        "b2-reported-questions" to listOf("reported questions", "reported commands", "asked me", "told me to")
    )

    /** The app's topics for a day's grammar text, best first (empty when the app has no lesson for it). */
    fun match(text: String): List<GrammarTopic> {
        val t = text.lowercase()
        return ALIASES.mapNotNull { (id, words) ->
            val score = words.filter { t.contains(it) }.sumOf { it.length }
            if (score > 0) Grammar.byId(id)?.let { it to score } else null
        }.sortedByDescending { it.second }.map { it.first }.take(2)
    }
}
