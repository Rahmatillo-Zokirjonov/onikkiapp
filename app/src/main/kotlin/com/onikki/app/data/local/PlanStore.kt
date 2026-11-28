package com.onikki.app.data.local

import android.content.Context
import android.net.Uri
import com.onikki.app.domain.plan.DayAdjust
import com.onikki.app.domain.plan.DayBlock
import com.onikki.app.domain.plan.DayChanges
import com.onikki.app.domain.plan.DayChangesCodec
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.domain.plan.StudyPlanCodec
import com.onikki.app.domain.plan.StudyPlanParser
import com.onikki.app.domain.plan.XlsxReader
import com.onikki.app.domain.vocab.ImportedWord
import com.onikki.app.domain.vocab.VocabImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * The study plan imported from Excel, kept as a small text file in the app; plus what each day
 * produced (the AI's 20 words, the writing) so it isn't asked again.
 */
class PlanStore(context: Context) {
    private val app = context.applicationContext
    private val dir = app.filesDir
    private val file = File(dir, "study_plan.tsv")
    private val prefs = app.getSharedPreferences("plan", Context.MODE_PRIVATE)

    suspend fun load(): StudyPlan? = withContext(Dispatchers.IO) {
        // An own plan may still be empty (just started) — it's a plan all the same.
        if (file.exists()) StudyPlanCodec.decode(file.readText()) else null
    }

    /** Reads the chosen .xlsx and keeps the plan; throws with a message the user can read. */
    suspend fun import(uri: Uri): StudyPlan = withContext(Dispatchers.IO) {
        val sheets = app.contentResolver.openInputStream(uri)?.use(XlsxReader::read) ?: error("Faylni ochib bo'lmadi")
        val plan = StudyPlanParser.parse(sheets, LocalDate.now())
        if (plan.isEmpty) error("Faylda \"Kunlik reja\" yoki \"Ingliz kunlik dastur\" varag'i topilmadi")
        file.writeText(StudyPlanCodec.encode(plan))
        prefs.edit().putLong("imported_at", System.currentTimeMillis()).apply()
        plan
    }

    fun importedAt(): Long = prefs.getLong("imported_at", 0)

    /** Keeps an edited plan (the user's changes stay until the next Excel import replaces them). */
    suspend fun savePlan(plan: StudyPlan) = withContext(Dispatchers.IO) {
        file.writeText(StudyPlanCodec.encode(plan))
    }

    /** The day's prepared material (AI-made once, then edited by the user). */
    suspend fun pack(date: LocalDate): Map<com.onikki.app.domain.plan.PackSection, String> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_pack_$date.txt")
        if (f.exists()) com.onikki.app.domain.plan.DayPack.parse(f.readText()) else emptyMap()
    }

    suspend fun savePack(date: LocalDate, pack: Map<com.onikki.app.domain.plan.PackSection, String>) = withContext(Dispatchers.IO) {
        File(dir, "plan_pack_$date.txt").writeText(com.onikki.app.domain.plan.DayPack.encode(pack))
    }

    suspend fun dayWords(date: LocalDate): List<ImportedWord> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_vocab_$date.txt")
        if (f.exists()) VocabImport.parse(f.readText()) else emptyList()
    }

    suspend fun saveDayWords(date: LocalDate, words: List<ImportedWord>) = withContext(Dispatchers.IO) {
        File(dir, "plan_vocab_$date.txt").writeText(words.joinToString("\n") { listOfNotNull(it.english, it.uzbek, it.example).joinToString(" | ") })
    }

    fun writing(date: LocalDate): String = prefs.getString("writing_$date", "").orEmpty()
    fun writingFeedback(date: LocalDate): String? = prefs.getString("writing_fb_$date", null)

    fun saveWriting(date: LocalDate, text: String, feedback: String?) {
        val edit = prefs.edit().putString("writing_$date", text)
        if (feedback != null) edit.putString("writing_fb_$date", feedback)
        edit.apply()
    }

    // ------------------------------------------------------------ the day as it really goes

    suspend fun dayChanges(date: LocalDate): DayChanges = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_day_$date.tsv")
        if (f.exists()) DayChangesCodec.decode(f.readText()) else DayChanges()
    }

    suspend fun saveDayChanges(date: LocalDate, changes: DayChanges) = withContext(Dispatchers.IO) {
        File(dir, "plan_day_$date.tsv").writeText(DayChangesCodec.encode(changes))
    }

    /** The day's items: the plan with that date's extra tasks, moves and skips. */
    suspend fun itemsOn(plan: StudyPlan, date: LocalDate): List<PlanItem> =
        DayAdjust.apply(StudyPlanParser.layout(plan.blocksOn(date)), dayChanges(date))

    /** A plan block's level (the same block every week), or the default for its kind. */
    fun level(date: LocalDate, item: PlanItem): NotifyLevel {
        item.extra?.let { return it.level }
        val b = item.block ?: return NotifyLevel.OFF
        return prefs.getString("level_${DayAdjust.levelKey(date.dayOfWeek, b)}", null)
            ?.let { runCatching { NotifyLevel.valueOf(it) }.getOrNull() } ?: NotifyLevel.default(b.block.kind)
    }

    fun setLevel(date: LocalDate, block: DayBlock, level: NotifyLevel) {
        prefs.edit().putString("level_${DayAdjust.levelKey(date.dayOfWeek, block)}", level.name).apply()
    }

    /** All block notifications at once. */
    fun blockNotify(): Boolean = prefs.getBoolean("block_notify", true)

    fun setBlockNotify(on: Boolean) {
        prefs.edit().putBoolean("block_notify", on).apply()
    }

    // ------------------------------------------------------------ the end of the day

    suspend fun marks(date: LocalDate): Map<String, com.onikki.app.domain.plan.Mark> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_marks_$date.tsv")
        if (f.exists()) com.onikki.app.domain.plan.DayScore.decodeMarks(f.readText()) else emptyMap()
    }

    suspend fun saveMarks(date: LocalDate, marks: Map<String, com.onikki.app.domain.plan.Mark>) = withContext(Dispatchers.IO) {
        File(dir, "plan_marks_$date.tsv").writeText(com.onikki.app.domain.plan.DayScore.encodeMarks(marks))
    }

    /** "Nima qilindi" — notes written while doing an item. */
    suspend fun workNotes(date: LocalDate): Map<String, List<Pair<Long, String>>> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_notes_$date.tsv")
        if (f.exists()) com.onikki.app.domain.plan.WorkNotes.decode(f.readText()) else emptyMap()
    }

    suspend fun saveWorkNotes(date: LocalDate, notes: Map<String, List<Pair<Long, String>>>) = withContext(Dispatchers.IO) {
        File(dir, "plan_notes_$date.tsv").writeText(com.onikki.app.domain.plan.WorkNotes.encode(notes))
    }

    /** "✗ Qilinmadi" — why, per item. */
    suspend fun reasons(date: LocalDate): Map<String, String> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_reasons_$date.tsv")
        if (f.exists()) com.onikki.app.domain.plan.MissReasons.decode(f.readText()) else emptyMap()
    }

    suspend fun saveReasons(date: LocalDate, reasons: Map<String, String>) = withContext(Dispatchers.IO) {
        File(dir, "plan_reasons_$date.tsv").writeText(com.onikki.app.domain.plan.MissReasons.encode(reasons))
    }

    /** ▶ ⏸ ■ — the real time spent on the day's items. */
    suspend fun workLogs(date: LocalDate): Map<String, com.onikki.app.domain.plan.WorkLog> = withContext(Dispatchers.IO) {
        val f = File(dir, "plan_work_$date.tsv")
        if (f.exists()) com.onikki.app.domain.plan.WorkTimer.decode(f.readText()) else emptyMap()
    }

    suspend fun saveWorkLogs(date: LocalDate, logs: Map<String, com.onikki.app.domain.plan.WorkLog>) = withContext(Dispatchers.IO) {
        File(dir, "plan_work_$date.tsv").writeText(com.onikki.app.domain.plan.WorkTimer.encode(logs))
    }

    /** The day's two numbers: plan done % and English test %. */
    fun result(date: LocalDate): com.onikki.app.domain.plan.DayResult {
        val done = prefs.getInt("done_$date", -1).takeIf { it >= 0 }
        val test = prefs.getInt("test_$date", -1).takeIf { it >= 0 }
        return com.onikki.app.domain.plan.DayResult(date, done, test)
    }

    fun saveDone(date: LocalDate, percent: Int?) {
        prefs.edit().apply { if (percent == null) remove("done_$date") else putInt("done_$date", percent) }.apply()
    }

    fun saveTest(date: LocalDate, percent: Int) {
        prefs.edit().putInt("test_$date", percent).apply()
    }

    /** The daily lesson's finished steps for [date]. */
    fun lessonDone(date: LocalDate): Set<com.onikki.app.domain.plan.LessonStep> =
        com.onikki.app.domain.plan.DailyLesson.decode(prefs.getString("lesson_$date", null))

    fun setLessonDone(date: LocalDate, done: Set<com.onikki.app.domain.plan.LessonStep>) {
        prefs.edit().putString("lesson_$date", com.onikki.app.domain.plan.DailyLesson.encode(done)).apply()
    }

    /** A YouTube channel the user likes, added to the lesson searches. */
    fun youtubeChannel(): String = prefs.getString("yt_channel", "").orEmpty()

    fun setYoutubeChannel(name: String) {
        prefs.edit().putString("yt_channel", name.trim()).apply()
    }

    /** The evening "kun yakuni" reminder. */
    fun eveningNotify(): Boolean = prefs.getBoolean("evening", true)

    fun setEveningNotify(on: Boolean) {
        prefs.edit().putBoolean("evening", on).apply()
    }

    /** The 06:00 "bugungi reja" notification. */
    fun morningNotify(): Boolean = prefs.getBoolean("morning", true)

    fun setMorningNotify(on: Boolean) {
        prefs.edit().putBoolean("morning", on).apply()
    }
}
