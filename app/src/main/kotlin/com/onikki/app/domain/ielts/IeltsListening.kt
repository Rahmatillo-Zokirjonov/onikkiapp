package com.onikki.app.domain.ielts

import org.json.JSONArray
import org.json.JSONObject

/** The accents an IELTS recording uses; [locale] picks the phone's voice. */
enum class Accent(val locale: String, val label: String) {
    GB("en-GB", "Britaniya"),
    US("en-US", "Amerika"),
    AU("en-AU", "Avstraliya"),
    IN("en-IN", "Hindiston");

    companion object {
        fun of(code: String?): Accent = entries.firstOrNull { it.name.equals(code, true) || it.locale.equals(code, true) } ?: GB
    }
}

data class Voice(val name: String, val accent: Accent)

/** One spoken line: who says it. */
data class ScriptLine(val speaker: Int, val text: String)

enum class QuestionType { GAP, CHOICE, MEANING }

/**
 * A question. GAP: "Name of hotel: ___" with a word limit. CHOICE: A/B/C. MEANING: a sentence from the
 * talk with a gap, filled with the word that fits its meaning. [answers] are all accepted forms;
 * [line] is where in the script the answer is (to replay it).
 */
data class ListeningQuestion(
    val type: QuestionType,
    val prompt: String,
    val answers: List<String>,
    val options: List<String> = emptyList(),
    val wordLimit: Int = 2,
    val line: Int = -1
)

data class ListeningTest(
    val part: Int,
    val title: String,
    val level: String,
    val voices: List<Voice>,
    val lines: List<ScriptLine>,
    val questions: List<ListeningQuestion>
)

/** IELTS-style listening: checking answers, the band, the level. Pure. */
object IeltsListening {
    val LEVELS = listOf("A2", "B1", "B2", "C1")

    val PART_INFO = mapOf(
        1 to "Part 1 · kundalik suhbat (shakl to'ldirish)",
        2 to "Part 2 · bir kishining monologi",
        3 to "Part 3 · o'qish haqida suhbat",
        4 to "Part 4 · ma'ruza"
    )

    private val NUMBER_WORDS = mapOf(
        "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7",
        "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11", "twelve" to "12", "thirteen" to "13", "fourteen" to "14",
        "fifteen" to "15", "sixteen" to "16", "seventeen" to "17", "eighteen" to "18", "nineteen" to "19", "twenty" to "20",
        "thirty" to "30", "forty" to "40", "fifty" to "50", "sixty" to "60", "hundred" to "100"
    )

    fun normalize(s: String): String = s.lowercase()
        .replace(Regex("[£$€,]"), "")
        .replace(Regex("[^a-z0-9.:' -]"), " ")
        .split(Regex("\\s+")).filter { it.isNotBlank() && it !in setOf("a", "an", "the") }
        .joinToString(" ") { NUMBER_WORDS[it] ?: it }
        .removeSuffix(".")

    fun wordCount(s: String): Int = s.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    /** Right if it matches an accepted form (case, articles, number words aside) and keeps the word limit. */
    fun isRight(q: ListeningQuestion, given: String): Boolean {
        if (given.isBlank()) return false
        if (q.type == QuestionType.CHOICE) return q.answers.any { it.trim().equals(given.trim(), true) }
        if (q.type == QuestionType.GAP && wordCount(given) > q.wordLimit) return false
        val g = normalize(given)
        return q.answers.any { normalize(it) == g }
    }

    /** IELTS Academic listening: correct out of 40 → band (scaled for shorter tests). */
    fun band(right: Int, total: Int): Double {
        if (total == 0) return 0.0
        val raw = Math.round(right * 40.0 / total).toInt()
        return when {
            raw >= 39 -> 9.0; raw >= 37 -> 8.5; raw >= 35 -> 8.0; raw >= 32 -> 7.5; raw >= 30 -> 7.0
            raw >= 26 -> 6.5; raw >= 23 -> 6.0; raw >= 18 -> 5.5; raw >= 16 -> 5.0; raw >= 13 -> 4.5
            raw >= 10 -> 4.0; raw >= 6 -> 3.5; raw >= 4 -> 3.0; else -> 2.5
        }
    }

    /** The next level after a result: up at band 7+, down below 5. */
    fun nextLevel(level: String, band: Double): String {
        val i = LEVELS.indexOf(level).coerceAtLeast(0)
        return when {
            band >= 7.0 -> LEVELS[(i + 1).coerceAtMost(LEVELS.lastIndex)]
            band < 5.0 -> LEVELS[(i - 1).coerceAtLeast(0)]
            else -> LEVELS[i]
        }
    }

    // ------------------------------------------------------------ AI / storage format

    /** The JSON schema the AI fills. */
    val SCHEMA: JSONObject = JSONObject(
        """
        {"type":"object","additionalProperties":false,"required":["title","voices","lines","questions"],
         "properties":{
           "title":{"type":"string"},
           "voices":{"type":"array","items":{"type":"object","additionalProperties":false,"required":["name","accent"],
              "properties":{"name":{"type":"string"},"accent":{"type":"string","enum":["GB","US","AU","IN"]}}}},
           "lines":{"type":"array","items":{"type":"object","additionalProperties":false,"required":["speaker","text"],
              "properties":{"speaker":{"type":"integer"},"text":{"type":"string"}}}},
           "questions":{"type":"array","items":{"type":"object","additionalProperties":false,
              "required":["type","prompt","answers","options","wordLimit","line"],
              "properties":{"type":{"type":"string","enum":["GAP","CHOICE","MEANING"]},"prompt":{"type":"string"},
                "answers":{"type":"array","items":{"type":"string"}},"options":{"type":"array","items":{"type":"string"}},
                "wordLimit":{"type":"integer"},"line":{"type":"integer"}}}}
         }}
        """.trimIndent()
    )

    fun prompt(part: Int, level: String, topic: String?): String = """
        Create an IELTS Listening ${PART_INFO[part]} practice test for a learner at CEFR $level${topic?.let { " (connect it to: $it)" }.orEmpty()}.
        - ${when (part) {
            1 -> "A phone or desk conversation between 2 people (e.g. booking, registration); the questions are form completion (names, dates, numbers, prices, addresses)."
            2 -> "One speaker (a guide, an announcement, a radio talk) about a place or event."
            3 -> "2–3 students and a tutor discussing a study project."
            else -> "A short university lecture by one speaker."
        }}
        - Use different accents for different speakers (GB, US, AU, IN). Give each voice a first name.
        - 12–20 natural spoken lines (lines are spoken in order). Vocabulary and speed of ideas fit $level.
        - 8 questions in the order they are heard: mostly GAP (with "___" in prompt, wordLimit 1–3, answers = every accepted spelling, numbers as digits), 2 CHOICE (3 options "A ...", "B ...", "C ...", answers = the full right option text), 2 MEANING (a sentence that paraphrases the talk with "___" where one word fits only by meaning; answers = accepted words).
        - Include IELTS-style distractors (a speaker corrects themselves, a wrong number is mentioned first).
        - "line" = the index (0-based) of the line where the answer is heard.
    """.trimIndent()

    fun fromJson(json: String, part: Int, level: String): ListeningTest? = runCatching {
        val o = JSONObject(json)
        val voices = o.getJSONArray("voices").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { v -> Voice(v.getString("name"), Accent.of(v.getString("accent"))) } } }
        val lines = o.getJSONArray("lines").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { l -> ScriptLine(l.getInt("speaker").coerceIn(0, (voices.size - 1).coerceAtLeast(0)), l.getString("text")) } } }
        val questions = o.getJSONArray("questions").let { a ->
            (0 until a.length()).map { i ->
                val q = a.getJSONObject(i)
                ListeningQuestion(
                    type = runCatching { QuestionType.valueOf(q.getString("type")) }.getOrDefault(QuestionType.GAP),
                    prompt = q.getString("prompt"),
                    answers = q.getJSONArray("answers").let { x -> (0 until x.length()).map { x.getString(it) } },
                    options = q.optJSONArray("options")?.let { x -> (0 until x.length()).map { x.getString(it) } }.orEmpty(),
                    wordLimit = q.optInt("wordLimit", 2).coerceIn(1, 4),
                    line = q.optInt("line", -1)
                )
            }
        }
        if (voices.isEmpty() || lines.isEmpty() || questions.isEmpty()) null
        else ListeningTest(part, o.optString("title", "IELTS Listening"), level, voices, lines, questions)
    }.getOrNull()

    fun toJson(t: ListeningTest): String = JSONObject()
        .put("part", t.part).put("level", t.level).put("title", t.title)
        .put("voices", JSONArray().apply { t.voices.forEach { put(JSONObject().put("name", it.name).put("accent", it.accent.name)) } })
        .put("lines", JSONArray().apply { t.lines.forEach { put(JSONObject().put("speaker", it.speaker).put("text", it.text)) } })
        .put("questions", JSONArray().apply {
            t.questions.forEach { q ->
                put(JSONObject().put("type", q.type.name).put("prompt", q.prompt).put("answers", JSONArray(q.answers))
                    .put("options", JSONArray(q.options)).put("wordLimit", q.wordLimit).put("line", q.line))
            }
        }).toString()

    fun fromStored(json: String): ListeningTest? = runCatching {
        val o = JSONObject(json)
        fromJson(json, o.getInt("part"), o.getString("level"))
    }.getOrNull()
}
