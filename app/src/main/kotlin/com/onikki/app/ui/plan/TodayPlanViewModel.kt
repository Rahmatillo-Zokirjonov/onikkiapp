package com.onikki.app.ui.plan

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.local.PlanStore
import com.onikki.app.data.repository.AiOutcome
import com.onikki.app.data.repository.AiRepository
import com.onikki.app.data.repository.LearnRepository
import com.onikki.app.domain.notifications.ReminderScheduler
import com.onikki.app.domain.plan.DayBlock
import com.onikki.app.domain.plan.EnglishDay
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.domain.plan.StudyPlanParser
import com.onikki.app.domain.vocab.ImportedWord
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class TodayPlanState(
    val loaded: Boolean = false,
    val plan: StudyPlan? = null,
    val date: LocalDate = LocalDate.now(),
    val now: LocalTime = LocalTime.now(),
    val blocks: List<DayBlock> = emptyList(),
    val english: EnglishDay? = null,
    val importing: Boolean = false,
    val message: String? = null,
    val morning: Boolean = true,
    // The day's vocabulary (made by AI once, then kept).
    val words: List<ImportedWord> = emptyList(),
    val wordsLoading: Boolean = false,
    val wordsError: String? = null,
    // The day's writing.
    val writing: String = "",
    val feedback: String? = null,
    val checking: Boolean = false,
    val writingError: String? = null
) {
    val isToday: Boolean get() = date == LocalDate.now()
    val current: DayBlock? get() = if (isToday) StudyPlanParser.nowAndNext(blocks, now).first else null
    val next: DayBlock? get() = if (isToday) StudyPlanParser.nowAndNext(blocks, now).second else null
}

/** "📋 Bugun": the imported plan laid out for a day, with each block's instructions and helpers. */
class TodayPlanViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PlanStore(application)
    private val db = (application as OnIkkiApplication).database
    private val ai = AiRepository(application, db)
    private val learn = LearnRepository(db)

    private val _state = MutableStateFlow(TodayPlanState(morning = store.morningNotify()))
    val state: StateFlow<TodayPlanState> = _state

    init {
        viewModelScope.launch {
            val plan = store.load()
            _state.update { it.copy(loaded = true, plan = plan) }
            show(LocalDate.now())
        }
        // The "now" marker moves on by itself.
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                _state.update { it.copy(now = LocalTime.now()) }
            }
        }
    }

    private fun show(date: LocalDate) {
        val plan = _state.value.plan
        _state.update {
            it.copy(
                date = date,
                now = LocalTime.now(),
                blocks = plan?.let { p -> StudyPlanParser.layout(p.blocksOn(date)) }.orEmpty(),
                english = plan?.englishOn(date),
                words = emptyList(),
                wordsError = null,
                writing = store.writing(date),
                feedback = store.writingFeedback(date),
                writingError = null
            )
        }
        viewModelScope.launch { _state.update { it.copy(words = store.dayWords(date)) } }
    }

    fun shiftDay(days: Long) = show(_state.value.date.plusDays(days))

    fun today() = show(LocalDate.now())

    fun import(uri: Uri) {
        _state.update { it.copy(importing = true, message = null) }
        viewModelScope.launch {
            val r = runCatching { store.import(uri) }
            r.onSuccess { plan ->
                _state.update {
                    it.copy(importing = false, plan = plan, message = "✓ Reja yuklandi: ${plan.blocks.size} ta blok, ${plan.english.size} kunlik ingliz dasturi")
                }
                show(_state.value.date)
                runCatching { ReminderScheduler(getApplication()).resync() }
            }.onFailure { e ->
                _state.update { it.copy(importing = false, message = "Yuklab bo'lmadi: ${e.message ?: "fayl o'qilmadi"}") }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun setMorning(on: Boolean) {
        store.setMorningNotify(on)
        _state.update { it.copy(morning = on) }
        viewModelScope.launch { runCatching { ReminderScheduler(getApplication()).resync() } }
    }

    /** AI makes the day's 20 words on its vocabulary topic; they go into the "Kunlik lug'at" deck. */
    fun makeWords() {
        val s = _state.value
        if (s.wordsLoading) return
        val topic = s.english?.vocab?.substringBefore(" / ")?.replace(Regex("""—?\s*\d+\s*so'z"""), "")?.trim()?.ifBlank { null } ?: "everyday life"
        _state.update { it.copy(wordsLoading = true, wordsError = null) }
        viewModelScope.launch {
            val avoid = db.vocabWordDao().getAll().map { it.english }
            when (val r = ai.writeTopicWords(topic, 20, avoid)) {
                is AiOutcome.Ok -> {
                    val words = r.value.take(20)
                    store.saveDayWords(s.date, words)
                    runCatching { learn.importWords(learn.createDeck(DAILY_DECK), words) }
                    _state.update { it.copy(wordsLoading = false, words = words) }
                }
                is AiOutcome.Failed -> _state.update { it.copy(wordsLoading = false, wordsError = r.message) }
                AiOutcome.NoKey -> _state.update { it.copy(wordsLoading = false, wordsError = NO_KEY) }
                AiOutcome.Offline -> _state.update { it.copy(wordsLoading = false, wordsError = "Internet kerak (so'zlarni AI tuzadi)") }
            }
        }
    }

    /** The words of the last 7 days (the shown day included), for a flashcard review. */
    fun weekWords(onReady: (List<ImportedWord>) -> Unit) {
        val date = _state.value.date
        viewModelScope.launch {
            val words = (0L..6L).flatMap { store.dayWords(date.minusDays(it)) }.distinctBy { it.english.lowercase() }
            if (words.isEmpty()) _state.update { it.copy(message = "Hali so'z yo'q — avval Lug'at blokida AI bilan bugungi so'zlarni tuzing") }
            else onReady(words)
        }
    }

    fun typeWriting(text: String) {
        _state.update { it.copy(writing = text.take(3000)) }
        store.saveWriting(_state.value.date, _state.value.writing, null)
    }

    fun checkWriting() {
        val s = _state.value
        if (s.writing.isBlank() || s.checking) return
        _state.update { it.copy(checking = true, writingError = null) }
        viewModelScope.launch {
            when (val r = ai.checkWriting(s.english?.writing.orEmpty(), s.writing)) {
                is AiOutcome.Ok -> {
                    store.saveWriting(s.date, s.writing, r.value)
                    _state.update { it.copy(checking = false, feedback = r.value) }
                }
                is AiOutcome.Failed -> _state.update { it.copy(checking = false, writingError = r.message) }
                AiOutcome.NoKey -> _state.update { it.copy(checking = false, writingError = NO_KEY) }
                AiOutcome.Offline -> _state.update { it.copy(checking = false, writingError = "Internet kerak (matnni AI tekshiradi)") }
            }
        }
    }

    companion object {
        const val DAILY_DECK = "Kunlik lug'at"
        private const val NO_KEY = "AI kaliti kiritilmagan — AI yordamchi bo'limida kalitni saqlang"
    }
}
