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
import com.onikki.app.domain.plan.DayAdjust
import com.onikki.app.domain.plan.DayPack
import com.onikki.app.domain.plan.EnglishField
import com.onikki.app.domain.plan.PackSection
import com.onikki.app.domain.plan.RoutineBlock
import com.onikki.app.domain.plan.DayBlock
import com.onikki.app.domain.plan.DayChanges
import com.onikki.app.domain.plan.Displaced
import com.onikki.app.domain.plan.ExtraTask
import com.onikki.app.domain.plan.ItemSource
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.plan.EnglishDay
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.domain.plan.StudyPlanParser
import com.onikki.app.domain.vocab.ImportedWord
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
    /** Habits with a time on this day, as day items. */
    val habitItems: List<PlanItem> = emptyList(),
    /** Done / half / not done per item (shared with 🌙 Kun yakuni). */
    val marks: Map<String, com.onikki.app.domain.plan.Mark> = emptyMap(),
    /** "Nima qilindi" per item: (time, text). */
    val workNotes: Map<String, List<Pair<Long, String>>> = emptyMap(),
    /** Why a block wasn't done ("✗ Qilinmadi"). */
    val reasons: Map<String, String> = emptyMap(),
    /** ▶ ⏸ ■ — the real time spent per item. */
    val logs: Map<String, com.onikki.app.domain.plan.WorkLog> = emptyMap(),
    /** The day as it really goes (extra tasks, moves, skips applied). */
    val items: List<PlanItem> = emptyList(),
    val changes: DayChanges = DayChanges(),
    val levels: Map<String, NotifyLevel> = emptyMap(),
    val blockNotify: Boolean = true,
    /** Blocks a new task pushed out, waiting for "ko'chirish / qoldirish / shunday qolsin". */
    val pending: List<Displaced> = emptyList(),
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
    val writingError: String? = null,
    // Prepared ahead (AI once, then kept and editable).
    val pack: Map<PackSection, String> = emptyMap(),
    /** (done, total) while preparing. */
    val preparing: Pair<Int, Int>? = null,
    val prepareError: String? = null,
    val weekDays: Int = 0,
    val weekReady: Int = 0
) {
    val isToday: Boolean get() = date == LocalDate.now()
    val current: PlanItem? get() = if (isToday) items.firstOrNull { it.isNow(now) && !it.free } ?: items.firstOrNull { it.isNow(now) } else null
    val next: PlanItem? get() = if (isToday) items.firstOrNull { it.start.isAfter(now) && !it.free } else null
    /** Plan blocks left out today, so they can be brought back. */
    val skippedBlocks: List<DayBlock> get() = blocks.filter { DayAdjust.key(it) in changes.skipped }
}

/** "📋 Bugun": the imported plan laid out for a day, with each block's instructions and helpers. */
class TodayPlanViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PlanStore(application)
    private val db = (application as OnIkkiApplication).database
    private val ai = AiRepository(application, db)
    private val learn = LearnRepository(db)
    private val habitMeta = com.onikki.app.data.local.HabitMetaStore(application)
    private val habits = com.onikki.app.data.repository.HabitRepository(db.habitDao(), db.habitLogDao())

    private val _state = MutableStateFlow(TodayPlanState(morning = store.morningNotify(), blockNotify = store.blockNotify()))
    val state: StateFlow<TodayPlanState> = _state

    init {
        viewModelScope.launch {
            val plan = store.load()
            _state.update { it.copy(loaded = true, plan = plan) }
            show(LocalDate.now())
            countReady()
        }
        // The "now" marker moves on by itself.
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                // The notification's ⏸ / ■ change the log outside the screen.
                val logs = if (_state.value.isToday) store.workLogs(_state.value.date) else _state.value.logs
                _state.update { it.copy(now = LocalTime.now(), logs = logs) }
            }
        }
    }

    private fun show(date: LocalDate) {
        val plan = _state.value.plan
        val blocks = plan?.let { p -> StudyPlanParser.layout(p.blocksOn(date)) }.orEmpty()
        _state.update {
            it.copy(
                date = date,
                now = LocalTime.now(),
                blocks = blocks,
                items = DayAdjust.apply(blocks, DayChanges()),
                changes = DayChanges(),
                pending = emptyList(),
                english = plan?.englishOn(date),
                words = emptyList(),
                wordsError = null,
                writing = store.writing(date),
                feedback = store.writingFeedback(date),
                writingError = null
            )
        }
        viewModelScope.launch {
            val changes = store.dayChanges(date)
            _state.update { it.copy(words = store.dayWords(date), pack = store.pack(date), habitItems = habitItemsOn(date), marks = store.marks(date), logs = store.workLogs(date), reasons = store.reasons(date), workNotes = store.workNotes(date)) }
            applyChanges(changes, save = false)
        }
    }

    // ------------------------------------------------------------ changing the day

    /** Lays the day out with [changes] (and saves them, re-planning the alerts). */
    private fun applyChanges(changes: DayChanges, save: Boolean = true) {
        val s = _state.value
        val items = (DayAdjust.apply(s.blocks, changes) + s.habitItems).sortedWith(compareBy({ it.start }, { it.end }))
        val metas = habitMeta.all()
        _state.update {
            it.copy(changes = changes, items = items, levels = items.associate { i ->
                i.key to (i.habitId?.let { id -> metas[id]?.level ?: NotifyLevel.NORMAL } ?: store.level(s.date, i))
            })
        }
        if (save) viewModelScope.launch {
            store.saveDayChanges(s.date, changes)
            runCatching { ReminderScheduler(getApplication()).resync() }
        }
    }

    fun setLevel(item: PlanItem, level: NotifyLevel) {
        val s = _state.value
        val extra = item.extra
        if (extra != null) {
            applyChanges(s.changes.copy(extras = s.changes.extras.map { if (it.id == extra.id) it.copy(level = level) else it }))
            return
        }
        val b = item.block ?: return
        store.setLevel(s.date, b, level)
        applyChanges(s.changes)
    }

    fun setBlockNotify(on: Boolean) {
        store.setBlockNotify(on)
        _state.update { it.copy(blockNotify = on) }
        viewModelScope.launch { runCatching { ReminderScheduler(getApplication()).resync() } }
    }

    /**
     * Adds an unplanned task. Returns an error to show, or null; the plan blocks it pushes out wait in
     * [TodayPlanState.pending] with a suggested free time each.
     */
    fun addExtra(title: String, startText: String, endText: String, level: NotifyLevel): String? {
        val start = StudyPlanParser.timeRange(startText)?.first ?: return "Boshlanish vaqtini 14:30 kabi yozing"
        val end = StudyPlanParser.timeRange(endText)?.first ?: return "Tugash vaqtini 15:30 kabi yozing"
        if (title.isBlank()) return "Ish nomini yozing"
        if (!end.isAfter(start)) return "Tugash vaqti boshlanishdan keyin bo'lsin"
        val s = _state.value
        val task = ExtraTask(System.currentTimeMillis().toString(36), title.trim(), start, end, level)
        val changes = s.changes.copy(extras = s.changes.extras + task)
        val after = if (s.isToday) maxOf(LocalTime.now(), end) else end
        val pushed = DayAdjust.displaced(s.items, start, end, after)
        applyChanges(changes)
        _state.update { it.copy(pending = pushed) }
        return null
    }

    fun removeExtra(id: String) {
        val c = _state.value.changes
        applyChanges(c.copy(extras = c.extras.filter { it.id != id }))
    }

    /** A pushed-out block: move it to [slot], leave it out today, or keep it as it is. */
    fun resolve(d: Displaced, move: Boolean, skip: Boolean) {
        val s = _state.value
        val k = d.item.key
        val slot = d.suggestion
        val c = when {
            move && slot != null -> s.changes.copy(moves = s.changes.moves + (k to slot))
            skip -> s.changes.copy(skipped = s.changes.skipped + k, moves = s.changes.moves - k)
            else -> s.changes
        }
        _state.update { it.copy(pending = it.pending.filter { p -> p.item.key != k }) }
        if (c !== s.changes) applyChanges(c)
    }

    /** Moves a block to the next free time that fits it (from now on today). */
    fun moveToFree(item: PlanItem): Boolean {
        val s = _state.value
        val after = if (s.isToday) maxOf(LocalTime.now(), item.start) else item.end
        val slot = DayAdjust.suggest(s.items.filter { it.key != item.key }, item.minutes, after) ?: return false
        applyChanges(s.changes.copy(moves = s.changes.moves + (item.key to slot)))
        return true
    }

    fun skip(item: PlanItem) {
        val c = _state.value.changes
        if (item.source == ItemSource.EXTRA) item.extra?.let { removeExtra(it.id) }
        else applyChanges(c.copy(skipped = c.skipped + item.key, moves = c.moves - item.key))
    }

    /** Back to the plan's own time (undoes a move or a skip). */
    fun restore(key: String) {
        val c = _state.value.changes
        applyChanges(c.copy(skipped = c.skipped - key, moves = c.moves - key))
    }

    fun shiftDay(days: Long) {
        show(_state.value.date.plusDays(days))
        countReady()
    }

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

    // ------------------------------------------------------------ how the day really goes

    /** Marks an item done / half / not done (the same marks as 🌙 Kun yakuni). */
    /** "Nima qilindi": a line written while doing [item]. */
    fun addWorkNote(item: PlanItem, text: String) {
        if (text.isBlank()) return
        val s = _state.value
        val notes = s.workNotes + (item.key to (s.workNotes[item.key].orEmpty() + (System.currentTimeMillis() to text.trim())))
        _state.update { it.copy(workNotes = notes) }
        viewModelScope.launch { store.saveWorkNotes(s.date, notes) }
    }

    fun removeWorkNote(item: PlanItem, at: Long) {
        val s = _state.value
        val notes = s.workNotes + (item.key to s.workNotes[item.key].orEmpty().filter { it.first != at })
        _state.update { it.copy(workNotes = notes) }
        viewModelScope.launch { store.saveWorkNotes(s.date, notes) }
    }

    /** "✗ Qilinmadi" with why. */
    fun markMissed(item: PlanItem, reason: String) {
        val s = _state.value
        val reasons = s.reasons + (item.key to reason.trim().ifEmpty { "Sababsiz" })
        _state.update { it.copy(reasons = reasons) }
        viewModelScope.launch { store.saveReasons(s.date, reasons) }
        mark(item, com.onikki.app.domain.plan.Mark.MISSED)
    }

    fun mark(item: PlanItem, mark: com.onikki.app.domain.plan.Mark?) {
        val s = _state.value
        val marks = if (mark == null) s.marks - item.key else s.marks + (item.key to mark)
        // Done after all: the reason goes.
        val reasons = if (mark != com.onikki.app.domain.plan.Mark.MISSED && item.key in s.reasons) s.reasons - item.key else null
        _state.update { it.copy(marks = marks, reasons = reasons ?: it.reasons) }
        viewModelScope.launch {
            reasons?.let { store.saveReasons(s.date, it) }
            store.saveMarks(s.date, marks)
            store.saveDone(s.date, com.onikki.app.domain.plan.DayScore.percent(s.items.filter { it.habitId == null }, marks, com.onikki.app.domain.plan.DayScore.workedShares(s.logs, System.currentTimeMillis())))
        }
    }

    // ------------------------------------------------------------ ▶ ⏸ ■ the real time

    private fun saveLogs(logs: Map<String, com.onikki.app.domain.plan.WorkLog>, shown: String?) {
        val date = _state.value.date
        _state.update { it.copy(logs = logs) }
        viewModelScope.launch {
            store.saveWorkLogs(date, logs)
            val now = System.currentTimeMillis()
            val l = shown?.let { logs[it] }
            if (l != null) com.onikki.app.receiver.WorkTimerNotifier.show(getApplication(), l, now)
            else if (com.onikki.app.domain.plan.WorkTimer.running(logs) == null) com.onikki.app.receiver.WorkTimerNotifier.cancel(getApplication())
        }
    }

    /** ▶ Boshlash / Davom: counts this item's time (another running one is paused). */
    fun startWork(item: PlanItem) {
        val logs = com.onikki.app.domain.plan.WorkTimer.start(_state.value.logs, item.key, item.title, item.minutes, System.currentTimeMillis())
        saveLogs(logs, item.key)
    }

    fun pauseWork(item: PlanItem) {
        val l = _state.value.logs[item.key] ?: return
        saveLogs(_state.value.logs + (item.key to com.onikki.app.domain.plan.WorkTimer.pause(l, System.currentTimeMillis())), item.key)
    }

    /** ■ Tugatish: the real time is kept and the item is marked by it (≥ 90% = done, less = half). */
    fun finishWork(item: PlanItem) {
        val now = System.currentTimeMillis()
        val l = _state.value.logs[item.key] ?: return
        val f = com.onikki.app.domain.plan.WorkTimer.finish(l, now)
        saveLogs(_state.value.logs + (item.key to f), item.key)
        // Finished early: the rest of its time becomes free, as with "✓ Hozir tugatdim".
        val t = LocalTime.now().withSecond(0).withNano(0)
        if (_state.value.isToday && item.isNow(t)) applyChanges(DayAdjust.finishAt(_state.value.changes, item, t))
        mark(item, com.onikki.app.domain.plan.WorkTimer.markFor(f, now))
    }

    /** "✏️ Qancha qildim": the real minutes typed by hand. */
    fun setWorkMinutes(item: PlanItem, minutes: Long) {
        val now = System.currentTimeMillis()
        val l = _state.value.logs[item.key] ?: com.onikki.app.domain.plan.WorkLog(item.key, item.title, plannedMin = item.minutes)
        val f = com.onikki.app.domain.plan.WorkTimer.setMinutes(l.copy(plannedMin = item.minutes), minutes)
        saveLogs(_state.value.logs + (item.key to f), null)
        mark(item, com.onikki.app.domain.plan.WorkTimer.markFor(f, now))
    }

    /** Forget the real time of an item. */
    fun resetWork(item: PlanItem) {
        saveLogs(_state.value.logs - item.key, null)
    }

    /** "✓ Hozir tugatdim": the item ends now (its unused time becomes free) and counts as done. */
    fun finishNow(item: PlanItem) {
        if (item.habitId != null) { markHabitDone(item); return }
        val now = LocalTime.now().withSecond(0).withNano(0)
        if (_state.value.isToday && item.isNow(now)) applyChanges(DayAdjust.finishAt(_state.value.changes, item, now))
        mark(item, com.onikki.app.domain.plan.Mark.DONE)
    }

    /** "⏱ Uzaytirish": the item runs [minutes] longer; [shiftRest] pushes what comes after it. */
    fun extend(item: PlanItem, minutes: Long, shiftRest: Boolean) {
        val s = _state.value
        applyChanges(DayAdjust.extend(s.items, s.changes, item, minutes, shiftRest))
    }

    // ------------------------------------------------------------ habits in the day

    /** Habits scheduled on [date] that have a time: a 15-minute item each (ticked off, not moved). */
    private suspend fun habitItemsOn(date: LocalDate): List<PlanItem> {
        val metas = habitMeta.all()
        val logs = db.habitLogDao().observeByDate(date).first().associateBy { it.habitId }
        return db.habitDao().observeAll().first().filter { it.isActiveOn(date) }.mapNotNull { h ->
            val time = metas[h.id]?.time ?: return@mapNotNull null
            val end = time.plusMinutes(15).let { if (it.isAfter(time)) it else LocalTime.MAX }
            PlanItem("h:${h.id}", h.name, null, time, end, ItemSource.HABIT, habitId = h.id, icon = h.icon, done = logs[h.id]?.isDone == true)
        }
    }

    fun markHabitDone(item: PlanItem) {
        val id = item.habitId ?: return
        val date = _state.value.date
        viewModelScope.launch {
            val habit = db.habitDao().findById(id) ?: return@launch
            habits.setCount(habit, date, habit.dailyTarget.coerceAtLeast(1))
            _state.update { it.copy(habitItems = habitItemsOn(date)) }
            applyChanges(_state.value.changes, save = false)
        }
    }

    // ------------------------------------------------------------ Bosh sahifa: cards

    /** Reads the plan again (it may have been edited on another screen) and shows today. */
    fun reload(date: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            val plan = store.load()
            _state.update { it.copy(plan = plan) }
            show(date)
        }
    }

    /** Two cards exchange their times (drag one onto the other, or "⇄ Almashtirish"). */
    fun swap(a: PlanItem, b: PlanItem) {
        if (a.key == b.key) return
        applyChanges(DayAdjust.swap(_state.value.changes, a, b))
    }

    /** The free times of [date] that fit [minutes] (from now on if it's today). */
    fun freeSlots(date: LocalDate, minutes: Long, onReady: (List<Pair<LocalTime, LocalTime>>) -> Unit) {
        val plan = _state.value.plan ?: return onReady(emptyList())
        viewModelScope.launch {
            val items = store.itemsOn(plan, date)
            onReady(DayAdjust.freeSlots(items, minutes, if (date == LocalDate.now()) LocalTime.now() else null))
        }
    }

    /** Moves [item] from the shown day to [date] at [slot]. */
    fun moveToDay(item: PlanItem, date: LocalDate, slot: Pair<LocalTime, LocalTime>) {
        val s = _state.value
        if (date == s.date) {
            // Same day: only the time changes.
            val extra = item.extra
            applyChanges(
                if (extra != null) s.changes.copy(extras = s.changes.extras.map { if (it.id == extra.id) it.copy(start = slot.first, end = slot.second) else it })
                else s.changes.copy(moves = s.changes.moves + (item.key to slot))
            )
            return
        }
        val level = store.level(s.date, item).takeIf { it != NotifyLevel.OFF } ?: NotifyLevel.NORMAL
        viewModelScope.launch {
            val target = store.dayChanges(date)
            store.saveDayChanges(date, DayAdjust.putIn(target, item, slot, System.currentTimeMillis().toString(36), level))
            applyChanges(DayAdjust.takeOut(s.changes, item))
        }
    }

    /** Edits an extra (unplanned) task: name and time. */
    fun editExtra(item: PlanItem, title: String, startText: String, endText: String): String? {
        val extra = item.extra ?: return null
        val start = StudyPlanParser.timeRange(startText)?.first ?: return "Boshlanish vaqtini 14:30 kabi yozing"
        val end = StudyPlanParser.timeRange(endText)?.first ?: return "Tugash vaqtini 15:30 kabi yozing"
        if (title.isBlank()) return "Nomini yozing"
        if (!end.isAfter(start)) return "Tugash vaqti boshlanishdan keyin bo'lsin"
        val c = _state.value.changes
        applyChanges(c.copy(extras = c.extras.map { if (it.id == extra.id) it.copy(title = title.trim(), start = start, end = end) else it }))
        return null
    }

    // ------------------------------------------------------------ building the week by hand

    /** Starts an own plan without Excel (an empty week to fill in). */
    fun startOwnPlan() {
        val plan = _state.value.plan ?: com.onikki.app.domain.plan.WeekEdit.EMPTY
        _state.update { it.copy(plan = plan, message = null) }
        viewModelScope.launch {
            store.savePlan(plan)
            show(_state.value.date)
        }
    }

    private fun savePlanAndRefresh(next: StudyPlan) {
        _state.update { it.copy(plan = next) }
        viewModelScope.launch {
            store.savePlan(next)
            show(_state.value.date)
            countReady()
            runCatching { ReminderScheduler(getApplication()).resync() }
        }
    }

    /** Adds ([old] = null) or changes a block of the weekly routine on [day]. */
    fun saveRoutineBlock(old: RoutineBlock?, day: java.time.DayOfWeek, title: String, startText: String, endText: String, category: String): String? {
        val start = StudyPlanParser.timeRange(startText)?.first ?: return "Boshlanish vaqtini 14:30 kabi yozing"
        val end = StudyPlanParser.timeRange(endText)?.first ?: return "Tugash vaqtini 15:30 kabi yozing"
        if (title.isBlank()) return "Nomini yozing"
        if (!end.isAfter(start)) return "Tugash vaqti boshlanishdan keyin bo'lsin"
        val plan = _state.value.plan ?: com.onikki.app.domain.plan.WeekEdit.EMPTY
        savePlanAndRefresh(DayPack.withBlock(plan, old, RoutineBlock(day, start, end, title.trim(), category)))
        return null
    }

    /** Timetable: a block dragged to another day / time or stretched. */
    fun changeRoutineBlock(old: RoutineBlock, new: RoutineBlock) {
        val plan = _state.value.plan ?: return
        savePlanAndRefresh(com.onikki.app.domain.plan.WeekGridMath.replace(plan, old, new))
        _state.update { it.copy(message = "✓ ${new.title.take(30)} → ${com.onikki.app.ui.util.weekdayNameUz(new.day)} ${hhmmOf(new.start)}–${hhmmOf(com.onikki.app.domain.plan.DayPack.endOf(new))}") }
    }

    private fun hhmmOf(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

    fun deleteRoutineBlock(b: RoutineBlock) {
        val plan = _state.value.plan ?: return
        savePlanAndRefresh(DayPack.withBlock(plan, b, null))
    }

    fun copyDay(from: java.time.DayOfWeek, to: Set<java.time.DayOfWeek>, replace: Boolean) {
        val plan = _state.value.plan ?: return
        savePlanAndRefresh(com.onikki.app.domain.plan.WeekEdit.copyDay(plan, from, to, replace))
    }

    fun clearDay(day: java.time.DayOfWeek) {
        val plan = _state.value.plan ?: return
        savePlanAndRefresh(com.onikki.app.domain.plan.WeekEdit.clearDay(plan, day))
    }

    /**
     * "↻ O'tgan haftani takrorlash": every day of the shown week gets last week's changes of the same
     * day (extra tasks, moves, skips, renames). Returns through [message] how many days changed.
     */
    fun repeatLastWeek() {
        val s = _state.value
        viewModelScope.launch {
            var days = 0
            DayPack.week(s.date).forEach { d ->
                val last = store.dayChanges(d.minusDays(7))
                if (com.onikki.app.domain.plan.WeekEdit.isEmpty(last)) return@forEach
                val stamp = System.currentTimeMillis().toString(36)
                store.saveDayChanges(d, com.onikki.app.domain.plan.WeekEdit.repeat(store.dayChanges(d), last) { i -> "$stamp$i${d.dayOfMonth}" })
                days++
            }
            _state.update { it.copy(message = if (days == 0) "O'tgan haftada qo'shimcha ish yoki o'zgarish yo'q edi — haftalik reja o'zi takrorlanadi" else "✓ O'tgan haftadan $days kunning o'zgarishlari qo'shildi") }
            show(s.date)
            runCatching { ReminderScheduler(getApplication()).resync() }
        }
    }

    // ------------------------------------------------------------ preparing ahead

    /** How many days of the shown week already have their material (words + pack). */
    private fun countReady() {
        val s = _state.value
        val plan = s.plan ?: return
        viewModelScope.launch {
            val days = DayPack.week(s.date).filter { plan.englishOn(it) != null }
            val ready = days.count { d -> store.pack(d).isNotEmpty() && store.dayWords(d).isNotEmpty() }
            _state.update { it.copy(weekDays = days.size, weekReady = ready) }
        }
    }

    /**
     * Prepares every day of the shown week that isn't ready yet: the 20 words and the day's pack, one
     * request each, kept on the phone — after that the week opens offline and costs nothing more.
     */
    fun prepareWeek() {
        val s = _state.value
        val plan = s.plan ?: return
        if (s.preparing != null) return
        viewModelScope.launch {
            val days = DayPack.week(s.date).filter { plan.englishOn(it) != null }
            var error: String? = null
            days.forEachIndexed { i, d ->
                if (error != null) return@forEachIndexed
                _state.update { it.copy(preparing = i to days.size, prepareError = null) }
                error = prepareDay(d, plan.englishOn(d)!!)
            }
            _state.update { it.copy(preparing = null, prepareError = error) }
            show(_state.value.date)
            countReady()
        }
    }

    /** Prepares the shown day only. */
    fun prepareShownDay() {
        val s = _state.value
        val e = s.english ?: return
        if (s.preparing != null) return
        viewModelScope.launch {
            _state.update { it.copy(preparing = 0 to 1, prepareError = null) }
            val error = prepareDay(s.date, e)
            _state.update { it.copy(preparing = null, prepareError = error) }
            show(s.date)
            countReady()
        }
    }

    /** Words and pack for [date] if missing; returns an error to show, or null. */
    private suspend fun prepareDay(date: LocalDate, e: EnglishDay): String? {
        if (store.dayWords(date).isEmpty() && e.vocab.isNotBlank() && !e.vocab.lowercase().contains("yangi so'z yo'q")) {
            val topic = e.vocab.substringBefore(" / ").replace(Regex("""—?\s*\d+\s*so'z"""), "").trim().ifBlank { "everyday life" }
            when (val r = ai.writeTopicWords(topic, 20, db.vocabWordDao().getAll().map { it.english })) {
                is AiOutcome.Ok -> {
                    val words = r.value.take(20)
                    store.saveDayWords(date, words)
                    runCatching { learn.importWords(learn.createDeck(DAILY_DECK), words) }
                }
                else -> return failure(r)
            }
        }
        if (store.pack(date).isEmpty()) {
            when (val r = ai.preparePack(e)) {
                is AiOutcome.Ok -> DayPack.parse(r.value).takeIf { it.isNotEmpty() }?.let { store.savePack(date, it) }
                    ?: return "AI material tuza olmadi, qayta urinib ko'ring"
                else -> return failure(r)
            }
        }
        return null
    }

    private fun failure(r: AiOutcome<*>): String = when (r) {
        is AiOutcome.Failed -> r.message
        AiOutcome.NoKey -> NO_KEY
        AiOutcome.Offline -> "Internet kerak (materialni AI tayyorlaydi)"
        is AiOutcome.Ok -> ""
    }

    // ------------------------------------------------------------ editing

    fun savePackSection(section: PackSection, text: String) {
        val s = _state.value
        val pack = if (text.isBlank()) s.pack - section else s.pack + (section to text.trim())
        _state.update { it.copy(pack = pack) }
        viewModelScope.launch { store.savePack(s.date, pack) }
    }

    /** Changes one field of the shown day's English programme (kept until the next Excel import). */
    fun editEnglish(field: EnglishField, text: String) {
        val s = _state.value
        val plan = s.plan ?: return
        val day = s.english ?: EnglishDay(s.date, 0, "", "", "", "", "", "")
        val next = DayPack.withEnglish(plan, DayPack.withField(day, field, text.trim()))
        _state.update { it.copy(plan = next, english = next.englishOn(s.date)) }
        viewModelScope.launch { store.savePlan(next) }
    }

    /**
     * Edits a plan block: [weekly] changes the routine for every week; otherwise only this date (a new
     * title and/or a move).
     */
    fun editBlock(item: PlanItem, title: String, startText: String, endText: String, weekly: Boolean): String? {
        val b = item.block ?: return null
        val start = StudyPlanParser.timeRange(startText)?.first ?: return "Boshlanish vaqtini 14:30 kabi yozing"
        val end = StudyPlanParser.timeRange(endText)?.first ?: return "Tugash vaqtini 15:30 kabi yozing"
        if (title.isBlank()) return "Nomini yozing"
        if (!end.isAfter(start)) return "Tugash vaqti boshlanishdan keyin bo'lsin"
        val s = _state.value
        if (weekly) {
            val plan = s.plan ?: return null
            val next = DayPack.withBlock(plan, b.block, b.block.copy(title = title.trim(), start = start, end = end))
            _state.update { it.copy(plan = next) }
            viewModelScope.launch {
                store.savePlan(next)
                show(s.date)
                runCatching { ReminderScheduler(getApplication()).resync() }
            }
        } else {
            val c = s.changes
            val moves = if (start == b.start && end == b.end) c.moves - item.key else c.moves + (item.key to (start to end))
            val titles = if (title.trim() == b.block.title) c.titles - item.key else c.titles + (item.key to title.trim())
            applyChanges(c.copy(moves = moves, titles = titles))
        }
        return null
    }

    /** Takes a block out of the weekly routine. */
    fun deleteBlockWeekly(item: PlanItem) {
        val b = item.block ?: return
        val plan = _state.value.plan ?: return
        val next = DayPack.withBlock(plan, b.block, null)
        _state.update { it.copy(plan = next) }
        viewModelScope.launch {
            store.savePlan(next)
            show(_state.value.date)
            runCatching { ReminderScheduler(getApplication()).resync() }
        }
    }

    /** A new block every week on the shown weekday. */
    fun addWeeklyBlock(title: String, startText: String, endText: String, category: String): String? {
        val start = StudyPlanParser.timeRange(startText)?.first ?: return "Boshlanish vaqtini 14:30 kabi yozing"
        val end = StudyPlanParser.timeRange(endText)?.first ?: return "Tugash vaqtini 15:30 kabi yozing"
        if (title.isBlank()) return "Nomini yozing"
        if (!end.isAfter(start)) return "Tugash vaqti boshlanishdan keyin bo'lsin"
        val s = _state.value
        val plan = s.plan ?: return null
        val next = DayPack.withBlock(plan, null, RoutineBlock(s.date.dayOfWeek, start, end, title.trim(), category))
        _state.update { it.copy(plan = next) }
        viewModelScope.launch {
            store.savePlan(next)
            show(s.date)
            runCatching { ReminderScheduler(getApplication()).resync() }
        }
        return null
    }

    /** The day's words after editing (kept, and added to "Kunlik lug'at"). */
    fun saveWords(words: List<ImportedWord>) {
        val s = _state.value
        val clean = words.filter { it.english.isNotBlank() && it.uzbek.isNotBlank() }.distinctBy { it.english.trim().lowercase() }
        _state.update { it.copy(words = clean) }
        viewModelScope.launch {
            store.saveDayWords(s.date, clean)
            runCatching { learn.importWords(learn.createDeck(DAILY_DECK), clean) }
        }
    }

    companion object {
        const val DAILY_DECK = "Kunlik lug'at"
        private const val NO_KEY = "AI kaliti kiritilmagan — AI yordamchi bo'limida kalitni saqlang"
    }
}
