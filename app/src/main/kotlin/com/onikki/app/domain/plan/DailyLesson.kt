package com.onikki.app.domain.plan

import java.net.URLEncoder

/** "🇬🇧 Bugungi dars": the day's English, one step after another, all from the Excel programme. */
enum class LessonStep(val icon: String, val label: String) {
    GRAMMAR("📘", "Grammatika"),
    VOCAB("📗", "Lug'at"),
    LISTENING("🎧", "Listening"),
    READING("📖", "Reading"),
    SPEAKING("🗣", "Speaking"),
    WRITING("✍️", "Writing"),
    TEST("🌙", "Kun testi")
}

/** Pure helpers for the daily lesson. */
object DailyLesson {
    /**
     * The level for a programme week: the plan starts at A1+ and aims at A2+ by week 3 and B1 by week 12,
     * so the material grows with it.
     */
    fun levelFor(week: Int): String = when {
        week <= 0 -> "A2"
        week <= 3 -> "A1"
        week <= 7 -> "A2"
        else -> "B1"
    }

    /** What the step asks today, in the plan's own words (empty when the day has nothing for it). */
    fun task(step: LessonStep, e: EnglishDay?): String = when (step) {
        LessonStep.GRAMMAR -> e?.grammar
        LessonStep.VOCAB -> e?.vocab
        LessonStep.LISTENING -> e?.listening
        LessonStep.READING -> e?.reading
        LessonStep.SPEAKING -> e?.speaking
        LessonStep.WRITING -> e?.writing
        LessonStep.TEST -> "Bugungi so'zlar, zanjir va grammatika bo'yicha test"
    }.orEmpty()

    /** The grammar topic as a short search phrase: "some / any: tasdiq gapda …" → "some / any". */
    fun topicPhrase(text: String): String = text.substringBefore(":").substringBefore(";").substringBefore("(").trim().ifBlank { text.take(40) }

    /** A YouTube search for Uzbek lessons on the topic (videos change, so it's a search, not fixed links). */
    fun youtubeUrl(topic: String, channel: String? = null): String {
        val q = listOfNotNull(topicPhrase(topic), "ingliz tili", "o'zbek tilida", channel?.takeIf { it.isNotBlank() }).joinToString(" ")
        return "https://www.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8")
    }

    /** A picture search for a word. */
    fun imageUrl(word: String): String = "https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode(word, "UTF-8")

    /** The programme's days grouped by their week number (the Excel "Hafta" column), in order. */
    fun weeks(days: List<EnglishDay>): List<Pair<Int, List<EnglishDay>>> =
        days.sortedBy { it.date }.groupBy { it.week }.toSortedMap().map { (w, d) -> w to d }

    fun encode(done: Set<LessonStep>): String = done.joinToString(",") { it.name }

    fun decode(text: String?): Set<LessonStep> =
        text?.split(',')?.mapNotNull { n -> LessonStep.entries.firstOrNull { it.name == n } }?.toSet().orEmpty()
}
