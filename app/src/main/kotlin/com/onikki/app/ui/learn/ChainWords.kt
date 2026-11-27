package com.onikki.app.ui.learn

import android.content.Context
import com.onikki.app.data.local.LearnPrefs
import com.onikki.app.domain.vocab.ChainRule
import com.onikki.app.domain.vocab.ImportedWord
import com.onikki.app.domain.vocab.WordChain
import com.onikki.app.ui.vocabulary.DictionaryStore
import java.time.LocalDate

/** The chain's words as the app knows them: curated + dictionary, with the user's replacements. */
object ChainWords {
    /** Curated words, then the dictionary by frequency (curated only if the dictionary can't load). */
    suspend fun base(context: Context): List<ImportedWord> {
        val dict = runCatching { DictionaryStore.get(context) }.getOrNull()
        return WordChain.pool(dict?.popularMissing(emptySet(), 10_000)?.map { ImportedWord(it.english, it.uzbek, null, null) }.orEmpty())
    }

    /** New words a day from now on, unless the user picks another number. */
    const val DEFAULT_PER_DAY = 5

    /**
     * The chain's rule. The first time it runs it switches to [DEFAULT_PER_DAY] a day from today on,
     * keeping every word reached before today where it was.
     */
    fun rule(prefs: LearnPrefs, start: LocalDate, today: LocalDate): ChainRule {
        if (prefs.chainPerDay() == null) setPerDay(prefs, start, today, DEFAULT_PER_DAY)
        val switch = prefs.chainSwitchDate() ?: today
        return ChainRule(
            goal = prefs.chainGoal(),
            days = WordChain.totalDays(start),
            perDay = prefs.chainPerDay(),
            switchDay = WordChain.dayNumber(start, switch).coerceAtLeast(1),
            base = prefs.chainBase()
        )
    }

    /** From today on, [perDay] new words a day; what was reached before today stays. */
    fun setPerDay(prefs: LearnPrefs, start: LocalDate, today: LocalDate, perDay: Int) {
        val n = WordChain.dayNumber(start, today).coerceAtLeast(1)
        val before = if (prefs.chainPerDay() == null) ChainRule(prefs.chainGoal(), WordChain.totalDays(start)) else rule(prefs, start, today)
        prefs.setChainRule(perDay, start.plusDays((n - 1).toLong()), before.reached(n - 1))
    }

    /** The words reached by today (days 1..today), in chain order; empty before the chain is started. */
    suspend fun learned(context: Context): List<ImportedWord> {
        val prefs = LearnPrefs(context)
        val start = prefs.chainStart() ?: return emptyList()
        val n = WordChain.dayNumber(start, LocalDate.now())
        if (n <= 0) return emptyList()
        val reached = rule(prefs, start, LocalDate.now()).reached(n)
        return WordChain.arrange(base(context), prefs.chainOverrides(), prefs.chainRemoved()).take(reached)
    }
}
