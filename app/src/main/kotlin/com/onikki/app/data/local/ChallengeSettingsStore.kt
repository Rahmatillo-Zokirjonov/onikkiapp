package com.onikki.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ChallengeMode(val label: String) { WORDS("So'z yodlash"), PHRASE("Matn yozish") }

/** How each word is asked: type it into letter boxes, pick one of four, or hear it and type it. */
enum class QuestionType(val label: String) { TYPE("Yozish"), CHOICE("Variant tanlash"), LISTEN("Eshitib yozish"), MIXED("Aralash") }

enum class ChallengeDirection(val label: String) { EN_UZ("English → O'zbek"), UZ_EN("O'zbek → English"), MIXED("Aralash") }

/** How the "earn your way into an app" challenge behaves. All user-editable in Sozlamalar / So'z yodlash. */
data class ChallengeSettings(
    val enabled: Boolean = true,
    val mode: ChallengeMode = ChallengeMode.WORDS,
    val wordCount: Int = 3,
    val direction: ChallengeDirection = ChallengeDirection.EN_UZ,
    val questionType: QuestionType = QuestionType.MIXED,
    /** After passing, the app stays open this long before it asks again; 0 = until the user leaves the app. */
    val graceMinutes: Int = 0,
    /** Lets a (non-strict) blocked app be opened by passing the challenge. */
    val unlockBlockedApps: Boolean = true,
    val phrase: String = DEFAULT_PHRASE,
    /** Questions on the order of the "so'z zanjiri" (what comes after / before, which place). */
    val chainEnabled: Boolean = false,
    val chainCount: Int = 3,
    /** Only the chain questions (no word / phrase task). */
    val chainOnly: Boolean = false,
    /** Mental arithmetic to open an app: [mathCount] problems of [mathDigits]-digit numbers, [mathTerms] of them. */
    val mathEnabled: Boolean = false,
    val mathCount: Int = 3,
    val mathDigits: Int = 3,
    val mathTerms: Int = 3,
    val mathOps: com.onikki.app.domain.math.MathOps = com.onikki.app.domain.math.MathOps.PLUS_MINUS,
    val mathNegative: Boolean = true,
    /** Only the problems (no word / phrase task). */
    val mathOnly: Boolean = false
) {
    val mathConfig: com.onikki.app.domain.math.MathConfig
        get() = com.onikki.app.domain.math.MathConfig(mathDigits, mathTerms, mathOps, mathNegative)

    companion object {
        const val DEFAULT_PHRASE = "Men vaqtimni foydali ishlarga sarflayman"
        val WORD_COUNT_OPTIONS = listOf(1, 3, 5, 10)
        val GRACE_OPTIONS = listOf(0, 5, 15, 30, 60)
        val CHAIN_COUNT_OPTIONS = listOf(3, 4, 5, 10)
        val MATH_COUNT_OPTIONS = listOf(1, 3, 5, 10)
    }
}

private val Context.challengeDataStore by preferencesDataStore(name = "challenge_settings")

class ChallengeSettingsStore(private val context: Context) {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val mode = stringPreferencesKey("mode")
        val wordCount = intPreferencesKey("word_count")
        val direction = stringPreferencesKey("direction")
        val questionType = stringPreferencesKey("question_type")
        val grace = intPreferencesKey("grace_minutes")
        val unlockBlocked = booleanPreferencesKey("unlock_blocked")
        val phrase = stringPreferencesKey("phrase")
        val chainEnabled = booleanPreferencesKey("chain_enabled")
        val chainCount = intPreferencesKey("chain_count")
        val chainOnly = booleanPreferencesKey("chain_only")
        val mathEnabled = booleanPreferencesKey("math_enabled")
        val mathCount = intPreferencesKey("math_count")
        val mathDigits = intPreferencesKey("math_digits")
        val mathTerms = intPreferencesKey("math_terms")
        val mathOps = stringPreferencesKey("math_ops")
        val mathNegative = booleanPreferencesKey("math_negative")
        val mathOnly = booleanPreferencesKey("math_only")
    }

    val settings: Flow<ChallengeSettings> = context.challengeDataStore.data.map { it.toSettings() }

    suspend fun update(transform: (ChallengeSettings) -> ChallengeSettings) {
        context.challengeDataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[Keys.enabled] = next.enabled
            prefs[Keys.mode] = next.mode.name
            prefs[Keys.wordCount] = next.wordCount
            prefs[Keys.direction] = next.direction.name
            prefs[Keys.questionType] = next.questionType.name
            prefs[Keys.grace] = next.graceMinutes
            prefs[Keys.unlockBlocked] = next.unlockBlockedApps
            prefs[Keys.phrase] = next.phrase
            prefs[Keys.chainEnabled] = next.chainEnabled
            prefs[Keys.chainCount] = next.chainCount
            prefs[Keys.chainOnly] = next.chainOnly
            prefs[Keys.mathEnabled] = next.mathEnabled
            prefs[Keys.mathCount] = next.mathCount
            prefs[Keys.mathDigits] = next.mathDigits
            prefs[Keys.mathTerms] = next.mathTerms
            prefs[Keys.mathOps] = next.mathOps.name
            prefs[Keys.mathNegative] = next.mathNegative
            prefs[Keys.mathOnly] = next.mathOnly
        }
    }

    private fun Preferences.toSettings(): ChallengeSettings {
        val defaults = ChallengeSettings()
        return ChallengeSettings(
            enabled = this[Keys.enabled] ?: defaults.enabled,
            mode = this[Keys.mode]?.let { runCatching { ChallengeMode.valueOf(it) }.getOrNull() } ?: defaults.mode,
            wordCount = this[Keys.wordCount] ?: defaults.wordCount,
            direction = this[Keys.direction]?.let { runCatching { ChallengeDirection.valueOf(it) }.getOrNull() } ?: defaults.direction,
            questionType = this[Keys.questionType]?.let { runCatching { QuestionType.valueOf(it) }.getOrNull() } ?: defaults.questionType,
            graceMinutes = this[Keys.grace] ?: defaults.graceMinutes,
            unlockBlockedApps = this[Keys.unlockBlocked] ?: defaults.unlockBlockedApps,
            phrase = this[Keys.phrase]?.takeIf { it.isNotBlank() } ?: defaults.phrase,
            chainEnabled = this[Keys.chainEnabled] ?: defaults.chainEnabled,
            chainCount = this[Keys.chainCount] ?: defaults.chainCount,
            chainOnly = this[Keys.chainOnly] ?: defaults.chainOnly,
            mathEnabled = this[Keys.mathEnabled] ?: defaults.mathEnabled,
            mathCount = this[Keys.mathCount] ?: defaults.mathCount,
            mathDigits = this[Keys.mathDigits] ?: defaults.mathDigits,
            mathTerms = this[Keys.mathTerms] ?: defaults.mathTerms,
            mathOps = this[Keys.mathOps]?.let { runCatching { com.onikki.app.domain.math.MathOps.valueOf(it) }.getOrNull() } ?: defaults.mathOps,
            mathNegative = this[Keys.mathNegative] ?: defaults.mathNegative,
            mathOnly = this[Keys.mathOnly] ?: defaults.mathOnly
        )
    }
}
