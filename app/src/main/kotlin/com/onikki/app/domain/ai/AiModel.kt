package com.onikki.app.domain.ai

/**
 * The Claude models the user can pick in Sozlamalar → AI. Prices are per 1M tokens (input / output).
 * [effort]: the model takes `output_config.effort`; Haiku 4.5 rejects it, so it's sent without.
 */
enum class AiModel(val id: String, val label: String, val price: String, val note: String, val effort: Boolean) {
    OPUS_55("claude-opus-5-5", "Claude Opus 5.5", "\$4 / \$20", "Eng aqlli: writing tekshiruvi va grammatika uchun eng yaxshisi · oyiga ~\$3–10", true),
    SONNET_5("claude-sonnet-5", "Claude Sonnet 5", "\$2 / \$10", "Yaxshi va 2 marta arzon · oyiga ~\$2–5", true),
    HAIKU_45("claude-haiku-4-5", "Claude Haiku 4.5", "\$1 / \$5", "Eng tez va arzon, o'zbekchada xatosi ko'proq · oyiga ~\$1–3", false);

    companion object {
        val DEFAULT = OPUS_55
        fun of(id: String?): AiModel = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * How hard the model thinks (`output_config.effort`) — the main token lever. One setting for every
 * AI feature; LOW is the default (short tasks: word lists, checks, quizzes don't need more).
 */
enum class AiEffort(val id: String, val label: String, val note: String) {
    LOW("low", "Tejamkor", "Eng kam token — kundalik vazifalar uchun yetarli (tavsiya)"),
    MEDIUM("medium", "O'rtacha", "Biroz chuqurroq o'ylaydi · ~1.5–2 barobar ko'proq token"),
    HIGH("high", "Chuqur", "Eng puxta javob · ~3–4 barobar ko'proq token");

    companion object {
        val DEFAULT = LOW
        fun of(id: String?): AiEffort = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Where the requests go: the user's Anthropic key, or an OpenRouter key (any model there). */
enum class AiProvider(val id: String, val label: String) {
    ANTHROPIC("anthropic", "Claude (Anthropic)"),
    OPENROUTER("openrouter", "OpenRouter");

    companion object {
        fun of(id: String?): AiProvider = entries.firstOrNull { it.id == id } ?: ANTHROPIC
    }
}

/** Ready picks on OpenRouter (any other model id can be typed). Free ones have a daily request limit. */
data class RouterModel(val id: String, val label: String, val note: String)

object RouterModels {
    val PRESETS = listOf(
        RouterModel("baidu/ernie-5.5-flash-preview:free", "ERNIE 5.5 Flash", "Bepul · eng tezi (~3 s) · o'zbekchasi yaxshi · kuniga ~50 so'rov"),
        RouterModel("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra", "Bepul · sekinroq (~7 s+) · katta ma'lumotda ancha sekin"),
        RouterModel("google/gemma-4-31b-it:free", "Gemma 4 31B", "Bepul · ba'zan band bo'ladi"),
        RouterModel("anthropic/claude-haiku-5.5", "Claude Haiku 5.5", "Pullik · tez (~3 s) va arzon · ma'lumotni eng yaxshi tushunadi"),
        RouterModel("anthropic/claude-sonnet-5.5", "Claude Sonnet 5.5", "Pullik · yaxshi muvozanat"),
        RouterModel("anthropic/claude-opus-5.5", "Claude Opus 5.5", "Pullik · eng aqlli")
    )
    val DEFAULT = PRESETS.first().id
    fun labelOf(id: String): String = PRESETS.firstOrNull { it.id == id }?.label ?: id
}
