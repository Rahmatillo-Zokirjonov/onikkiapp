package com.onikki.app.domain.plan

import java.time.LocalDate

/** What the app can open for a block. */
enum class GuideAction(val label: String) {
    GRAMMAR("📘 Ilovada grammatika mashqi"),
    VOCAB_AI("✨ AI bilan bugungi 20 so'zni tuzish"),
    FLASHCARDS("🃏 So'zlarni flashcard bilan takrorlash"),
    CHAIN("🔗 So'z zanjirini ochish"),
    SPEAKING("🗣 Speaking mashqi (ovoz yozib)"),
    PODCAST("🎧 Ilovadagi podkastlar"),
    WRITING_AI("✍️ Yozib, AI'ga tekshirtirish"),
    TIMETABLE("🗓 Dars jadvalini ochish")
}

/** A block explained: the headline (today's topic), the steps to do, useful links and app actions. */
data class Guide(
    val headline: String,
    val steps: List<String>,
    val links: List<Pair<String, String>> = emptyList(),
    val actions: List<GuideAction> = emptyList()
)

/** Turns a plan block (plus that day's English programme) into plain "what to do now" instructions. Pure. */
object BlockGuide {
    const val BRITISH_LISTENING = "https://learnenglish.britishcouncil.org/skills/listening"
    const val BRITISH_READING = "https://learnenglish.britishcouncil.org/skills/reading"
    const val ELLLO = "https://elllo.org"
    const val BBC_6MIN = "https://www.bbc.co.uk/learningenglish/english/features/6-minute-english"

    fun explain(block: DayBlock, english: EnglishDay?, tips: List<String>): Guide {
        val b = block.block
        val m = block.minutes
        return when (b.kind) {
            BlockKind.GRAMMAR -> Guide(
                headline = english?.grammar?.ifBlank { null } ?: "Hafta grammatika mavzusi",
                steps = listOf(
                    "Qoidani o'qing va tushuning — misollariga e'tibor bering (${m / 4} daq)",
                    "O'zingiz 15–20 ta misol gap yozing: tasdiq, inkor va so'roq",
                    "Ilovadagi grammatika mashqlarini bajaring va xatolarni qayta ko'ring",
                    "Tushunmagan joyingiz bo'lsa, keyingi mavzuga o'tmang — yana bir bor takrorlang"
                ) + tips.take(2).map { "Eslatma: $it" },
                actions = listOf(GuideAction.GRAMMAR)
            )
            BlockKind.VOCAB -> if (b.title.lowercase().contains("takrorlash")) Guide(
                headline = english?.vocab?.ifBlank { null } ?: "Haftaning so'zlarini takrorlash",
                steps = listOf(
                    "Hafta davomida yig'ilgan so'zlarni flashcard bilan aylantirib chiqing",
                    "Bilmaganlaringizni \"Qiyinlarini qayta\" bilan yana bir bor o'ting",
                    "Har so'z bilan bittadan gap ayting"
                ),
                actions = listOf(GuideAction.FLASHCARDS)
            ) else Guide(
                headline = english?.vocab?.ifBlank { null } ?: "20 ta yangi so'z",
                steps = listOf(
                    "AI shu mavzuda 20 ta so'zni tarjima va misol gap bilan tuzib beradi — lug'atga qo'shiladi",
                    "So'zlarni flashcard bilan yodlang: \"Bildim\" bo'lmaguncha aylantiring",
                    "Har so'zni ovoz chiqarib ayting va bittadan gap tuzing",
                    "Oxirida kechagi so'zlarni ham bir marta takrorlang"
                ) + (english?.vocab?.substringAfter("V3:", "")?.trim()?.takeIf { it.isNotEmpty() }?.let { listOf("Irregular verbs (V3): $it") } ?: emptyList()),
                actions = listOf(GuideAction.VOCAB_AI, GuideAction.FLASHCARDS)
            )
            BlockKind.CHAIN -> Guide(
                headline = "Study Skills: so'z zanjiri",
                steps = listOf(
                    "Tinch joyda o'tiring, telefonni ovozsiz qiling",
                    "Bugungi yangi so'zlarni \"O'rganish yo'li\" (5 qadam) bilan o'ting",
                    "Butun zanjirni tartib bilan oldinga va orqaga aytib chiqing",
                    "Oxirida yozib tekshiring — to'g'ri bo'lsa, kun bajariladi"
                ),
                actions = listOf(GuideAction.CHAIN)
            )
            BlockKind.LISTEN_READ -> Guide(
                headline = english?.speaking?.ifBlank { null }?.let { "Speaking savoli: $it" } ?: "Listening + Reading",
                steps = listOfNotNull(
                    english?.listening?.ifBlank { null }?.let { "🎧 Listening (30 daq): $it" } ?: "🎧 Listening (30 daq): bitta audio, 2 marta tinglab, savollarga javob bering",
                    english?.reading?.ifBlank { null }?.let { "📖 Reading (20 daq): $it" } ?: "📖 Reading (20 daq): bitta matn, 5 ta notanish so'zni yozib oling",
                    english?.speaking?.ifBlank { null }?.let { "🗣 Speaking (10 daq): \"$it\" — 1–2 daqiqa javob bering, yozib oling va qayta tinglang" },
                    "Notanish so'zlarni lug'atga qo'shib qo'ying"
                ),
                links = links(english),
                actions = listOf(GuideAction.SPEAKING, GuideAction.PODCAST)
            )
            BlockKind.WRITING -> Guide(
                headline = english?.writing?.ifBlank { null } ?: b.title.substringAfter(":").trim(),
                steps = listOf(
                    "Bugungi mavzu va so'zlardan foydalanib 8–10 gap yozing",
                    "Linking words ishlating: and, but, because, so, however",
                    "Har gapni katta harf bilan boshlab, nuqta bilan tugating; \"is\"ni tushirib qoldirmang",
                    "Ilovada AI xatolaringizni ko'rsatadi — tuzatilgan variantni qayta yozing"
                ),
                actions = listOf(GuideAction.WRITING_AI)
            )
            BlockKind.ENGLISH -> Guide(
                headline = english?.grammar?.takeIf { b.title.lowercase().contains("grammatika") } ?: b.title.substringAfter(":").trim(),
                steps = listOf(
                    "Hafta mavzularini qisqacha qayta o'qing",
                    "Ilovada mashq va testlarni bajaring, xatolarni yozib oling",
                    "Eng qiyin mavzuni yana bir bor takrorlang"
                ),
                actions = listOf(GuideAction.GRAMMAR, GuideAction.FLASHCARDS)
            )
            BlockKind.CLASS -> Guide(
                headline = b.title.removePrefix("DARS:").trim(),
                steps = listOfNotNull(
                    Regex("""\(([^)]+)\)""").find(b.title)?.groupValues?.get(1)?.let { "Xona: $it" },
                    "Darsga 5 daqiqa oldin kiring, daftar va zaryadni tekshiring",
                    "Uy vazifasi berilsa, darhol ilovaga yozib qo'ying"
                ),
                actions = listOf(GuideAction.TIMETABLE)
            )
            BlockKind.STUDY -> Guide(headline = b.title, steps = listOf("Bugungi darslarni ko'rib chiqing", "Uy vazifalarini bajaring va belgilab qo'ying"))
            else -> Guide(headline = b.title, steps = emptyList())
        }
    }

    /** Links for the sites the day's text names. */
    fun links(english: EnglishDay?): List<Pair<String, String>> {
        val text = listOfNotNull(english?.listening, english?.reading).joinToString(" ").lowercase()
        return buildList {
            if (text.contains("learnenglish")) {
                add("British Council — Listening" to BRITISH_LISTENING)
                add("British Council — Reading" to BRITISH_READING)
            }
            if (text.contains("elllo")) add("elllo.org" to ELLLO)
            if (text.contains("bbc") || text.contains("6 minute")) add("BBC 6 Minute English" to BBC_6MIN)
            if (isEmpty()) {
                add("British Council — Listening" to BRITISH_LISTENING)
                add("elllo.org" to ELLLO)
            }
        }
    }

    fun durationText(minutes: Long): String = when {
        minutes < 60 -> "$minutes daq"
        minutes % 60 == 0L -> "${minutes / 60} soat"
        else -> "${minutes / 60} soat ${minutes % 60} daq"
    }

    /** The morning notification: what today holds, in two or three lines. */
    fun morningSummary(plan: StudyPlan, date: LocalDate): Pair<String, String>? {
        val blocks = plan.blocksOn(date)
        if (blocks.isEmpty()) return null
        val e = plan.englishOn(date)
        val englishMin = StudyPlanParser.layout(blocks).filter { it.block.kind.english }.sumOf { it.minutes }
        val classes = blocks.count { it.kind == BlockKind.CLASS }
        val title = "📋 Bugungi reja: ${blocks.size} ta ish" + (if (classes > 0) " · $classes ta dars" else "") + " · ingliz ${englishMin / 60} soat ${englishMin % 60} daq"
        val text = listOfNotNull(
            e?.grammar?.ifBlank { null }?.let { "📘 $it" },
            e?.vocab?.ifBlank { null }?.let { "📗 ${it.substringBefore(" / ")}" },
            e?.speaking?.ifBlank { null }?.let { "🗣 $it" }
        ).ifEmpty { listOf(blocks.first().title) }.joinToString("\n")
        return title to text
    }
}
