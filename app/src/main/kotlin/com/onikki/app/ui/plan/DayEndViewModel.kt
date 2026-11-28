package com.onikki.app.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.local.LearnPrefs
import com.onikki.app.data.local.PlanStore
import com.onikki.app.data.repository.AiOutcome
import com.onikki.app.data.repository.AiRepository
import com.onikki.app.domain.notifications.ReminderScheduler
import com.onikki.app.domain.plan.BlockKind
import com.onikki.app.domain.plan.DayResult
import com.onikki.app.domain.plan.DayScore
import com.onikki.app.domain.plan.DayTest
import com.onikki.app.domain.plan.Mark
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.plan.TestQuestion
import com.onikki.app.domain.plan.TestSection
import com.onikki.app.domain.vocab.AnswerCheck
import com.onikki.app.domain.vocab.WordChain
import com.onikki.app.ui.learn.ChainWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** A running test: the questions, where the user is, and what was answered. */
data class TestRun(
    val questions: List<TestQuestion>,
    val results: List<Pair<TestQuestion, Boolean>> = emptyList(),
    val input: String = "",
    /** The answer just given (shown with right / wrong before moving on). */
    val given: String? = null,
    val note: String? = null
) {
    val index: Int get() = results.size
    val current: TestQuestion? get() = questions.getOrNull(index)
    /** The question on screen: the one just answered (until "Keyingi"), else the next one. */
    val shown: TestQuestion? get() = if (given != null) results.lastOrNull()?.first else current
    val finished: Boolean get() = index >= questions.size && given == null
    val lastRight: Boolean? get() = if (given == null) null else results.lastOrNull()?.second
}

data class DayEndState(
    val date: LocalDate = LocalDate.now(),
    val items: List<PlanItem> = emptyList(),
    val marks: Map<String, Mark> = emptyMap(),
    /** Real times (▶ ⏸ ■) of the day's items. */
    val logs: Map<String, com.onikki.app.domain.plan.WorkLog> = emptyMap(),
    val reasons: Map<String, String> = emptyMap(),
    /** The week's most common reasons for "✗ Qilinmadi". */
    val topReasons: List<Pair<String, Int>> = emptyList(),
    val percent: Int? = null,
    val englishPercent: Int? = null,
    val test: TestRun? = null,
    val testLoading: Boolean = false,
    val testError: String? = null,
    /** The last finished test of this day: overall and per section. */
    val score: Pair<Int?, Map<TestSection, Int>>? = null,
    val history: List<DayResult> = emptyList(),
    val evening: Boolean = true
) {
    val unmarked: Int get() = items.count { it.key !in marks }
}

/** "🌙 Kun yakuni": mark each block, take the day's English test, see the week. */
class DayEndViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PlanStore(application)
    private val learnPrefs = LearnPrefs(application)
    private val ai = AiRepository(application, (application as OnIkkiApplication).database)

    private val _state = MutableStateFlow(DayEndState(evening = store.eveningNotify()))
    val state: StateFlow<DayEndState> = _state

    fun load(date: LocalDate) {
        viewModelScope.launch {
            val plan = store.load()
            val items = plan?.let { DayScore.markable(store.itemsOn(it, date)) }.orEmpty()
            var marks = store.marks(date)
            // The chain marks itself: a day written right in "So'z zanjiri" is done.
            val start = learnPrefs.chainStart()
            if (start != null && WordChain.dayNumber(start, date) in learnPrefs.chainDone()) {
                items.filter { it.kind == BlockKind.CHAIN && it.key !in marks }.forEach { marks = marks + (it.key to Mark.DONE) }
            }
            _state.update { it.copy(date = date, items = items, marks = marks, logs = store.workLogs(date), reasons = store.reasons(date), topReasons = com.onikki.app.domain.plan.MissReasons.top((0..6).map { i -> store.reasons(date.minusDays(i.toLong())) }), test = null, score = store.result(date).test?.let { t -> t to emptyMap() }) }
            recount()
        }
    }

    fun mark(item: PlanItem, mark: Mark) {
        val s = _state.value
        val marks = if (s.marks[item.key] == mark) s.marks - item.key else s.marks + (item.key to mark)
        val reasons = if (marks[item.key] != Mark.MISSED) s.reasons - item.key else s.reasons
        _state.update { it.copy(marks = marks, reasons = reasons) }
        if (reasons != s.reasons) viewModelScope.launch { store.saveReasons(s.date, reasons) }
        recount()
    }

    /** ✗ with why. */
    fun markMissed(item: PlanItem, reason: String) {
        val s = _state.value
        val reasons = s.reasons + (item.key to reason)
        _state.update { it.copy(marks = s.marks + (item.key to Mark.MISSED), reasons = reasons) }
        viewModelScope.launch { store.saveReasons(s.date, reasons) }
        recount()
    }

    /** Everything not marked yet counts as done. */
    fun markRestDone() {
        val s = _state.value
        _state.update { it.copy(marks = s.marks + s.items.filter { i -> i.key !in s.marks }.associate { i -> i.key to Mark.DONE }) }
        recount()
    }

    private fun recount() {
        val s = _state.value
        val worked = DayScore.workedShares(s.logs, System.currentTimeMillis())
        val percent = DayScore.percent(s.items, s.marks, worked)
        _state.update { it.copy(percent = percent, englishPercent = DayScore.englishPercent(s.items, s.marks, worked)) }
        store.saveDone(s.date, percent)
        viewModelScope.launch { store.saveMarks(s.date, s.marks) }
        loadHistory()
    }

    private fun loadHistory() {
        val d = _state.value.date
        _state.update { it.copy(history = (6 downTo 0).map { i -> store.result(d.minusDays(i.toLong())) }) }
    }

    fun setEvening(on: Boolean) {
        store.setEveningNotify(on)
        _state.update { it.copy(evening = on) }
        viewModelScope.launch { runCatching { ReminderScheduler(getApplication()).resync() } }
    }

    // ------------------------------------------------------------ the test

    fun startTest() {
        val s = _state.value
        if (s.testLoading) return
        _state.update { it.copy(testLoading = true, testError = null) }
        viewModelScope.launch {
            val date = s.date
            val dayWords = store.dayWords(date)
            // The chain's words of the day (or a few reached ones on a review day).
            val chain = runCatching {
                val learned = ChainWords.learned(getApplication())
                val start = learnPrefs.chainStart() ?: date
                val n = ChainWords.rule(learnPrefs, start, date).newCount(WordChain.dayNumber(start, date))
                if (n > 0) learned.takeLast(n) else learned.shuffled().take(DayTest.CHAIN_QUESTIONS)
            }.getOrDefault(emptyList())
            val topic = store.load()?.englishOn(date)?.grammar?.takeIf { it.isNotBlank() }
            var note: String? = null
            val grammar = if (topic == null) emptyList() else when (val r = ai.grammarQuiz(topic, 5)) {
                is AiOutcome.Ok -> r.value
                AiOutcome.Offline -> { note = "Grammatika savollari uchun internet kerak — bugun ular yo'q"; emptyList() }
                AiOutcome.NoKey -> { note = "Grammatika savollarini AI tuzadi — AI kaliti kiritilmagan"; emptyList() }
                is AiOutcome.Failed -> { note = "Grammatika savollari tuzilmadi: ${r.message}"; emptyList() }
            }
            val questions = DayTest.build(dayWords, chain, grammar)
            if (questions.isEmpty()) {
                _state.update { it.copy(testLoading = false, testError = "Test uchun so'z yo'q — avval Lug'at blokida AI bilan bugungi so'zlarni tuzing") }
            } else {
                _state.update { it.copy(testLoading = false, test = TestRun(questions, note = note)) }
            }
        }
    }

    fun type(text: String) = _state.update { s -> s.copy(test = s.test?.takeIf { it.given == null }?.copy(input = text.take(60)) ?: s.test) }

    /** Answers the current question (typed text or the picked option). */
    fun answer(input: String) {
        val t = _state.value.test ?: return
        val q = t.current ?: return
        if (t.given != null || input.isBlank()) return
        val right = DayTest.isRight(q, input)
        _state.update { it.copy(test = t.copy(results = t.results + (q to right), given = input, input = "")) }
        // A missed word goes back to the first flashcard box, so it comes up soon.
        if (!right && q.section != TestSection.GRAMMAR) {
            val key = AnswerCheck.normalize(if (q.typed) q.answer else q.prompt)
            learnPrefs.setFlashBoxes(learnPrefs.flashBoxes() + (key to 1))
        }
    }

    fun nextQuestion() {
        val t = _state.value.test ?: return
        val next = t.copy(given = null)
        _state.update { it.copy(test = next) }
        if (next.finished) {
            val score = DayTest.score(next.results)
            score.first?.let { store.saveTest(_state.value.date, it) }
            _state.update { it.copy(score = score) }
            loadHistory()
        }
    }

    fun closeTest() = _state.update { it.copy(test = null) }
}
