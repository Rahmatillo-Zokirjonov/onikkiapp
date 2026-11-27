package com.onikki.app.receiver

import com.onikki.app.data.repository.payPlanned
import com.onikki.app.data.db.entity.DEFAULT_CASH_ACCOUNT_ID
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.db.entity.DebtDirection
import com.onikki.app.data.db.entity.DebtStatus
import com.onikki.app.data.db.entity.TaskCategory
import com.onikki.app.domain.notifications.NoteReminderNotifier
import com.onikki.app.domain.notifications.ReminderChannel
import com.onikki.app.domain.notifications.snoozeNoteReminder
import com.onikki.app.domain.notifications.ReminderNotifier
import com.onikki.app.domain.notifications.ReminderScheduler
import com.onikki.app.domain.notifications.ReminderType
import com.onikki.app.ui.util.formatSom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Fires every planned reminder. Text is built from the database at fire time (not when scheduled), so an
 * edited/completed/deleted task or an already-reviewed day never produces a stale notification.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_REMIND -> handleReminder(context, intent)
                    ACTION_TASK_DONE -> handleTaskDone(context, intent)
                    ACTION_PLANNED_PAID -> handlePlannedPaid(context, intent)
                    ACTION_SMS_NOTE -> handleSmsNote(context, intent)
                    ACTION_NOTE_SNOOZE -> snoozeNote(context, intent.getLongExtra(EXTRA_REF_ID, 0))
                    ACTION_NOTE_DISMISS -> NoteReminderNotifier.cancel(context, intent.getLongExtra(EXTRA_REF_ID, 0))
                    ACTION_HOMEWORK_ADD -> handleHomeworkAdd(context, intent)
                    ACTION_HOMEWORK_DONE -> handleHomeworkDone(context, intent)
                    ACTION_DISMISS -> androidx.core.app.NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
                    ACTION_PLAN_SNOOZE, ACTION_PLAN_SHOW -> {
                        val nid = intent.getIntExtra(com.onikki.app.domain.notifications.PlanNotifier.EXTRA_ID, 0)
                        val title = intent.getStringExtra(com.onikki.app.domain.notifications.PlanNotifier.EXTRA_TITLE).orEmpty()
                        val text = intent.getStringExtra(com.onikki.app.domain.notifications.PlanNotifier.EXTRA_TEXT).orEmpty()
                        val level = runCatching { com.onikki.app.domain.plan.NotifyLevel.valueOf(intent.getStringExtra(com.onikki.app.domain.notifications.PlanNotifier.EXTRA_LEVEL).orEmpty()) }
                            .getOrDefault(com.onikki.app.domain.plan.NotifyLevel.IMPORTANT)
                        if (intent.action == ACTION_PLAN_SNOOZE) com.onikki.app.domain.notifications.PlanNotifier.snooze(context, nid, title, text, level)
                        else com.onikki.app.domain.notifications.PlanNotifier.show(context, "snoozed:$nid", title, text, level)
                    }
                }
                ReminderScheduler(context).resync()
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handleReminder(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { runCatching { ReminderType.valueOf(it) }.getOrNull() } ?: return
        val refId = intent.getLongExtra(EXTRA_REF_ID, 0)
        val db = (context.applicationContext as OnIkkiApplication).database
        val today = LocalDate.now()

        when (type) {
            ReminderType.REFRESH -> runCatching { com.onikki.app.data.repository.SheetSyncRepository(context, db).sync() }

            ReminderType.PLAN_ITEM -> {
                // key = "plan@<date>@<item key>"; the item is looked up again, so a moved or dropped block stays quiet.
                val parts = key.split('@', limit = 3)
                val date = parts.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
                val itemKey = parts.getOrNull(2) ?: return
                val planStore = com.onikki.app.data.local.PlanStore(context)
                if (!planStore.blockNotify()) return
                val plan = planStore.load() ?: return
                val item = planStore.itemsOn(plan, date).firstOrNull { it.key == itemKey } ?: return
                val level = planStore.level(date, item)
                val span = "${hhmm(item.start)}–${hhmm(item.end)}"
                val (title, text) = if (item.block != null) {
                    val guide = com.onikki.app.domain.plan.BlockGuide.explain(item.block, plan.englishOn(date), plan.tips)
                    "${item.kind?.icon.orEmpty()} ${item.title}".trim() to listOfNotNull(
                        "$span · ${com.onikki.app.domain.plan.BlockGuide.durationText(item.minutes)}",
                        guide.headline.takeIf { it != item.title },
                        guide.steps.firstOrNull()
                    ).joinToString("\n")
                } else "⚡ ${item.title}" to "$span · kutilmagan ish"
                com.onikki.app.domain.notifications.PlanNotifier.show(context, key, title, text, level)
            }

            ReminderType.HABIT_ITEM -> {
                val habit = db.habitDao().findById(refId) ?: return
                // Already done today → nothing to remind.
                if (db.habitLogDao().findForDate(habit.id, today)?.isDone == true) return
                val meta = com.onikki.app.data.local.HabitMetaStore(context).get(habit.id)
                val time = meta.time ?: return
                com.onikki.app.domain.notifications.PlanNotifier.show(
                    context, key,
                    title = "${habit.icon} ${habit.name}",
                    text = "Odat vaqti · ${hhmm(time)} · ${meta.stars}" + if (habit.dailyTarget > 1) " · bugun ${habit.dailyTarget} marta" else "",
                    level = meta.level
                )
            }

            ReminderType.DAY_END -> {
                val planStore = com.onikki.app.data.local.PlanStore(context)
                if (!planStore.eveningNotify() || planStore.load() == null) return
                val r = planStore.result(today)
                ReminderNotifier.show(
                    context, key, ReminderChannel.DAY_PLAN,
                    title = "🌙 Kun yakuni",
                    text = listOfNotNull(
                        r.done?.let { "Reja: $it% bajarildi" } ?: "Bugungi bloklarni belgilang (✓ / ½ / ✗)",
                        r.test?.let { "Ingliz testi: $it%" } ?: "Ingliz testini ishlang — bugun necha foiz o'zlashtirdingiz?"
                    ).joinToString(" · ")
                )
            }

            ReminderType.DAY_PLAN -> {
                val planStore = com.onikki.app.data.local.PlanStore(context)
                if (!planStore.morningNotify()) return
                val plan = planStore.load() ?: return
                val (title, text) = com.onikki.app.domain.plan.BlockGuide.morningSummary(plan, today) ?: return
                ReminderNotifier.show(context, key, ReminderChannel.DAY_PLAN, title = title, text = text)
            }

            ReminderType.CHAIN_WORD -> {
                val prefs = com.onikki.app.data.local.LearnPrefs(context)
                if (!prefs.chainNotify()) return
                val words = com.onikki.app.ui.learn.ChainWords.learned(context)
                val hour = LocalDateTime.now().hour
                val slot = com.onikki.app.domain.vocab.ChainMemory.REMINDER_HOURS.minByOrNull { kotlin.math.abs(it - hour) } ?: hour
                val i = com.onikki.app.domain.vocab.ChainMemory.reminderWord(words, prefs.flashBoxes(), today, slot) ?: return
                val w = words[i]
                val next = if (i + 1 < words.size) "\nKeyingi so'z nima edi? Eslang, keyin ilovada tekshiring." else ""
                ReminderNotifier.show(
                    context, key, ReminderChannel.LEARNING,
                    title = "🔗 ${i + 1}-so'z: ${w.english}",
                    text = w.uzbek + (w.example?.let { "\n$it" } ?: "") + next
                )
            }

            ReminderType.TASK -> {
                val task = db.taskDao().findById(refId) ?: return
                val time = task.time ?: return
                if (task.isCompleted) return
                val minutesLeft = minutesUntil(Duration.between(LocalDateTime.now(), task.date.atTime(time)))
                val whenText = if (minutesLeft <= 1) "Hozir" else "$minutesLeft daqiqadan keyin"
                val category = if (task.category == TaskCategory.ISH) " · Ish" else ""
                ReminderNotifier.show(
                    context, key, ReminderChannel.TASKS,
                    title = task.title,
                    text = "$whenText, ${hhmm(time)}$category",
                    taskIdForDoneAction = task.id
                )
            }

            ReminderType.HOMEWORK_ASK -> {
                val entry = db.timetableDao().findById(refId) ?: return
                // Skip if homework for this subject was already added in the last hours.
                val recent = db.homeworkDao().pending().any { it.subject.equals(entry.title, true) && System.currentTimeMillis() - it.createdAt < 3 * 3_600_000L }
                if (recent) return
                val next = com.onikki.app.domain.timetable.HomeworkRules.nextLesson(db.timetableDao().observeAll().first(), entry.title, LocalDateTime.now())
                com.onikki.app.domain.notifications.HomeworkNotifier.askAfterLesson(context, entry, next?.let { whenShort(it) })
            }

            ReminderType.HOMEWORK -> {
                val hw = db.homeworkDao().findById(refId) ?: return
                if (hw.status != com.onikki.app.data.db.entity.HomeworkStatus.PENDING) return
                val left = com.onikki.app.domain.timetable.HomeworkRules.formatLeft(java.time.Duration.between(LocalDateTime.now(), hw.dueAt))
                val danger = intent.getStringExtra(EXTRA_LABEL) == "danger"
                com.onikki.app.domain.notifications.HomeworkNotifier.reminder(
                    context, key, hw,
                    title = if (danger) "⚠ ${hw.subject}: ${hw.title}" else "📝 ${hw.subject}: ${hw.title}",
                    text = if (danger) "Muddatga $left qoldi — bajarilmaguncha ilovalar bloklandi"
                    else "Muddatga $left qoldi" + (com.onikki.app.domain.timetable.HomeworkRules.dangerStart(hw)?.let { " · ${hhmm(it.toLocalTime())} dan bloklanadi" } ?: "")
                )
            }

            ReminderType.TIMETABLE -> {
                val entry = db.timetableDao().findById(refId) ?: return
                if (entry.remindMinutes == null) return
                val minutesLeft = minutesUntil(Duration.between(LocalDateTime.now(), LocalDateTime.now().toLocalDate().atTime(entry.start)))
                val whenText = if (minutesLeft <= 1) "Hozir boshlanadi" else "$minutesLeft daqiqadan keyin"
                ReminderNotifier.show(
                    context, key, ReminderChannel.TIMETABLE,
                    title = entry.title,
                    text = listOfNotNull("$whenText, ${hhmm(entry.start)}–${hhmm(entry.end)}", com.onikki.app.domain.timetable.Timetable.roomLabel(entry.place)).joinToString(" · ")
                )
            }

            ReminderType.PRAYER -> {
                val name = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                val time = intent.getStringExtra(EXTRA_EVENT_TIME)?.let(LocalTime::parse) ?: return
                val minutesLeft = minutesUntil(Duration.between(LocalTime.now(), time))
                ReminderNotifier.show(
                    context, key, ReminderChannel.PRAYER,
                    title = if (minutesLeft <= 1) "$name namozi vaqti" else "$name namoziga $minutesLeft daqiqa qoldi",
                    text = "$name · ${hhmm(time)}"
                )
            }

            ReminderType.HABITS -> {
                val habits = db.habitDao().observeAll().first()
                val doneIds = db.habitLogDao().observeByDate(today).first().filter { it.isDone }.map { it.habitId }.toSet()
                val pendingHabits = habits.filter { it.isActiveOn(today) && it.id !in doneIds }
                if (pendingHabits.isEmpty()) return
                ReminderNotifier.show(
                    context, key, ReminderChannel.HABITS,
                    title = "Bugun ${pendingHabits.size} ta odat belgilanmagan",
                    text = pendingHabits.joinToString(", ") { it.name }
                )
            }

            ReminderType.DAY_REVIEW -> {
                if (db.dailyReviewDao().findByDate(today) != null) return
                val tasks = db.taskDao().observeByDate(today).first()
                val progress = if (tasks.isEmpty()) "" else " — ${tasks.count { it.isCompleted }}/${tasks.size} vazifa bajarildi"
                ReminderNotifier.show(
                    context, key, ReminderChannel.DAY_REVIEW,
                    title = "Kun yakuni",
                    text = "Bugungi kunni yakunlang$progress"
                )
            }

            ReminderType.NOTE -> {
                val note = db.noteDao().findById(refId) ?: return
                // The key carries the time it was planned for; an edited/cleared reminder must not fire.
                if (note.remindAt == null || key != "note:${note.id}:${note.remindAt}") return
                NoteReminderNotifier.show(context, note)
                if (note.remindGate) com.onikki.app.domain.notifications.ReminderGate.add(context, note.id)
                // A repeating reminder moves to its next time right away (the sync re-plans the alarm).
                note.remindRepeat?.next(note.remindAt, LocalDateTime.now())?.let { next ->
                    db.noteDao().setRemindAt(note.id, next)
                    com.onikki.app.domain.notifications.ReminderScheduler(context).resync()
                }
            }

            ReminderType.PLANNED_EXPENSE -> {
                val expense = db.plannedExpenseDao().findById(refId) ?: return
                if (expense.paidDate != null || !expense.remindEnabled) return
                // Key = planned:<id>:<dueDate>:<early|due>; a paid/moved expense no longer matches.
                if (!key.startsWith("planned:${expense.id}:${expense.dueDate}:")) return
                val days = java.time.temporal.ChronoUnit.DAYS.between(today, expense.dueDate)
                val whenText = when {
                    days <= 0L -> "bugun"
                    days == 1L -> "ertaga"
                    else -> "$days kundan keyin"
                }
                val wallet = expense.accountId?.let { db.accountDao().findById(it)?.name }?.let { " · $it" } ?: ""
                ReminderNotifier.show(
                    context, key, ReminderChannel.FINANCE,
                    title = if (expense.isIncome) "${expense.title} — $whenText olinishi kerak" else "${expense.title} — to'lov $whenText",
                    text = "${formatSom(expense.amount)} so'm$wallet",
                    plannedIdForPaidAction = expense.id,
                    plannedDoneLabel = expense.doneLabel
                )
            }

            ReminderType.DEBT -> {
                val debt = db.debtDao().findById(refId) ?: return
                if (debt.status != DebtStatus.OCHIQ) return
                val direction = if (debt.direction == DebtDirection.MENGA_QARZDOR) "sizga qaytarishi kerak" else "siz qaytarishingiz kerak"
                ReminderNotifier.show(
                    context, key, ReminderChannel.FINANCE,
                    title = "Qarz muddati bugun",
                    text = "${debt.personName} — ${formatSom(debt.amount)} so'm ($direction)"
                )
            }
        }
    }

    /** "Vazifa yozish" reply after a lesson: saved as homework due at the subject's next lesson. */
    private suspend fun handleHomeworkAdd(context: Context, intent: Intent) {
        val entryId = intent.getLongExtra(EXTRA_REF_ID, 0)
        val text = androidx.core.app.RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(com.onikki.app.domain.notifications.HomeworkNotifier.KEY_TEXT)?.toString()?.trim()
        if (entryId == 0L || text.isNullOrBlank()) return
        val db = (context.applicationContext as OnIkkiApplication).database
        val entry = db.timetableDao().findById(entryId) ?: return
        val hw = com.onikki.app.domain.timetable.HomeworkQuick.make(entry.title, text, db.timetableDao().observeAll().first(), LocalDateTime.now())
        db.homeworkDao().insert(hw)
        com.onikki.app.domain.notifications.HomeworkNotifier.saved(context, entryId, hw, whenShort(hw.dueAt))
    }

    /** "✓ Bajardim" on a homework reminder. */
    private suspend fun handleHomeworkDone(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_REF_ID, 0)
        if (id == 0L) return
        (context.applicationContext as OnIkkiApplication).database.homeworkDao()
            .setStatus(id, com.onikki.app.data.db.entity.HomeworkStatus.DONE, System.currentTimeMillis())
        com.onikki.app.domain.notifications.HomeworkNotifier.cancel(context, id)
    }

    private fun whenShort(at: LocalDateTime): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), at.toLocalDate())
        val day = when (days) {
            0L -> "bugun"
            1L -> "ertaga"
            else -> listOf("Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba", "Yakshanba")[at.dayOfWeek.value - 1]
        }
        return "$day ${hhmm(at.toLocalTime())}"
    }

    /** Inline reply on a bank-SMS notification: the typed text becomes the transaction's note. */
    private suspend fun handleSmsNote(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_REF_ID, 0)
        val note = androidx.core.app.RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(com.onikki.app.domain.sms.SmsNotifier.KEY_NOTE)?.toString()?.trim()
        if (id == 0L || note.isNullOrBlank()) return
        (context.applicationContext as OnIkkiApplication).database.smsImportDao().setNote(id, note)
        com.onikki.app.domain.sms.SmsNotifier.showNoteSaved(context, id, note)
    }

    /** "To'landi" straight from the notification: pays the planned amount from its wallet (or cash). */
    private suspend fun handlePlannedPaid(context: Context, intent: Intent) {
        val db = (context.applicationContext as OnIkkiApplication).database
        val expense = db.plannedExpenseDao().findById(intent.getLongExtra(EXTRA_REF_ID, 0)) ?: return
        if (expense.paidDate == null) {
            val account = expense.accountId?.let { db.accountDao().findById(it) }
                ?: db.accountDao().findById(DEFAULT_CASH_ACCOUNT_ID)
                ?: return
            payPlanned(db.transactionDao(), db.plannedExpenseDao(), expense, account, expense.amount, LocalDate.now())
        }
        intent.getStringExtra(EXTRA_KEY)?.let { ReminderNotifier.cancel(context, it) }
    }

    private suspend fun handleTaskDone(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_REF_ID, 0)
        val db = (context.applicationContext as OnIkkiApplication).database
        db.taskDao().setCompleted(taskId, true)
        intent.getStringExtra(EXTRA_KEY)?.let { ReminderNotifier.cancel(context, it) }
    }

    private suspend fun snoozeNote(context: Context, noteId: Long) {
        NoteReminderNotifier.cancel(context, noteId)
        snoozeNoteReminder(context, noteId)
    }

    private fun hhmm(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)

    /** Rounds up: an alarm set "10 min before" fires a few seconds late, and should still read "10", not "9". */
    private fun minutesUntil(remaining: Duration): Long = ((remaining.seconds + 59) / 60).coerceAtLeast(0)

    companion object {
        const val ACTION_REMIND = "com.onikki.app.action.REMIND"
        const val ACTION_TASK_DONE = "com.onikki.app.action.TASK_DONE"
        const val ACTION_SMS_NOTE = "com.onikki.app.action.SMS_NOTE"
        const val ACTION_PLANNED_PAID = "com.onikki.app.action.PLANNED_PAID"
        const val ACTION_NOTE_SNOOZE = "com.onikki.app.action.NOTE_SNOOZE"
        const val ACTION_NOTE_DISMISS = "com.onikki.app.action.NOTE_DISMISS"
        const val ACTION_HOMEWORK_ADD = "com.onikki.app.action.HOMEWORK_ADD"
        const val ACTION_HOMEWORK_DONE = "com.onikki.app.action.HOMEWORK_DONE"
        const val ACTION_DISMISS = "com.onikki.app.action.DISMISS"
        const val ACTION_PLAN_SNOOZE = "com.onikki.app.action.PLAN_SNOOZE"
        const val ACTION_PLAN_SHOW = "com.onikki.app.action.PLAN_SHOW"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_KEY = "key"
        const val EXTRA_TYPE = "type"
        const val EXTRA_REF_ID = "ref_id"
        const val EXTRA_LABEL = "label"
        const val EXTRA_EVENT_TIME = "event_time"
    }
}
