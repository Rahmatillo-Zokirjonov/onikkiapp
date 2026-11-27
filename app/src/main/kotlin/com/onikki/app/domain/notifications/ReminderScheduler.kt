package com.onikki.app.domain.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.local.LocationStore
import com.onikki.app.data.local.NotificationSettingsStore
import com.onikki.app.domain.prayer.PrayerTimeCalculator
import com.onikki.app.receiver.ReminderReceiver
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.ZoneId

private const val PREFS = "onikki_alarms"
private const val KEY_SCHEDULED = "scheduled_keys"
private const val FALLBACK_WINDOW_MS = 10 * 60 * 1000L

/** Turns a [ReminderPlanner] plan into real AlarmManager alarms, cancelling ones that dropped out of the plan. */
class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Exact alarms need a user grant on Android 12+; without it reminders still fire, just possibly late. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /** Reads the current data/settings and re-plans every alarm. Safe to call as often as needed. */
    suspend fun resync(now: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as OnIkkiApplication
        val db = app.database
        val settings = NotificationSettingsStore(context).settings.first()
        val city = LocationStore(context).city.first()
        val today = now.toLocalDate()
        val tasks = db.taskDao().observeBetween(today, today.plusDays(2)).first()
        val debts = db.debtDao().observeAll().first()
        val notes = db.noteDao().observeWithReminder().first()
        val planned = db.plannedExpenseDao().observeRemindable().first()
        val timetable = db.timetableDao().observeAll().first()
        val homework = db.homeworkDao().pending()
        val plan = ReminderPlanner.plan(now, settings, tasks, debts, notes, planned, timetable, homework) { day ->
            PrayerTimeCalculator.calculate(day, city.latitude, city.longitude, city.utcOffsetHours)
        }
        // Chain words through the day (O'rganish → So'z zanjiri), when turned on.
        val chain = if (com.onikki.app.data.local.LearnPrefs(context).chainNotify()) {
            com.onikki.app.domain.vocab.ChainMemory.reminderTimes(now, ReminderPlanner.HORIZON_HOURS)
                .map { PlannedReminder("chain:${it.toLocalDate()}:${it.hour}", ReminderType.CHAIN_WORD, it) }
        } else emptyList()
        // The study plan's morning summary at 06:00 (📋 Bugun), when a plan is imported.
        val planStore = com.onikki.app.data.local.PlanStore(context)
        val morning = if (planStore.morningNotify() && planStore.load() != null) {
            (0..1).map { today.plusDays(it.toLong()).atTime(6, 0) }.filter { it.isAfter(now) }
                .map { PlannedReminder("dayplan:${it.toLocalDate()}", ReminderType.DAY_PLAN, it) }
        } else emptyList()
        // Each plan block (and extra task) at its start, at the level the user set, while block alerts are on.
        val studyPlan = if (planStore.blockNotify()) planStore.load() else null
        val blocks = studyPlan?.let { sp ->
            (0..1).flatMap { d ->
                val date = today.plusDays(d.toLong())
                planStore.itemsOn(sp, date)
                    .filter { !it.free && planStore.level(date, it) != com.onikki.app.domain.plan.NotifyLevel.OFF }
                    .map { date.atTime(it.start) to it }
                    .filter { (at, _) -> at.isAfter(now) && !at.isAfter(now.plusHours(ReminderPlanner.HORIZON_HOURS)) }
                    .map { (at, item) -> PlannedReminder("plan@$date@${item.key}", ReminderType.PLAN_ITEM, at) }
            }
        }.orEmpty()
        // 22:15: "kun yakuni" — mark the day and take the English test.
        val evening = if (planStore.eveningNotify() && planStore.load() != null) {
            (0..1).map { today.plusDays(it.toLong()).atTime(22, 15) }.filter { it.isAfter(now) }
                .map { PlannedReminder("dayend:${it.toLocalDate()}", ReminderType.DAY_END, it) }
        } else emptyList()
        // Habits with a time: at that time on their days, at their own level.
        val metaStore = com.onikki.app.data.local.HabitMetaStore(context)
        val habitAlarms = db.habitDao().observeAll().first().flatMap { h ->
            val m = metaStore.get(h.id)
            val time = m.time
            if (time == null || m.level == com.onikki.app.domain.plan.NotifyLevel.OFF) emptyList()
            else (0..1).map { today.plusDays(it.toLong()) }.filter { h.isActiveOn(it) }.map { it.atTime(time) }
                .filter { it.isAfter(now) && !it.isAfter(now.plusHours(ReminderPlanner.HORIZON_HOURS)) }
                .map { PlannedReminder("habit@${it.toLocalDate()}@${h.id}", ReminderType.HABIT_ITEM, it, refId = h.id) }
        }
        apply(plan + chain + morning + blocks + evening + habitAlarms)
    }

    private fun apply(plan: List<PlannedReminder>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty()
        val current = plan.map { it.key }.toSet()
        (previous - current).forEach { key -> alarmManager.cancel(pendingIntent(key, null)) }
        plan.forEach(::schedule)
        prefs.edit().putStringSet(KEY_SCHEDULED, current).apply()
    }

    private fun schedule(reminder: PlannedReminder) {
        val triggerAt = reminder.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = pendingIntent(reminder.key, reminder)
        when {
            reminder.type == ReminderType.REFRESH || reminder.type == ReminderType.CHAIN_WORD -> alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            canScheduleExact() -> alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            // Fallback when exact alarms were revoked: a bounded 10-minute window (the platform minimum)
            // instead of setAndAllowWhileIdle, which the system may defer by up to an hour.
            else -> alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, FALLBACK_WINDOW_MS, pi)
        }
    }

    /** The data URI makes each key a distinct PendingIntent, so hash collisions can't overwrite each other. */
    private fun pendingIntent(key: String, reminder: PlannedReminder?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_REMIND)
            .setData(Uri.parse("onikki://reminder/${Uri.encode(key)}"))
        if (reminder != null) {
            intent.putExtra(ReminderReceiver.EXTRA_KEY, reminder.key)
                .putExtra(ReminderReceiver.EXTRA_TYPE, reminder.type.name)
                .putExtra(ReminderReceiver.EXTRA_REF_ID, reminder.refId)
                .putExtra(ReminderReceiver.EXTRA_LABEL, reminder.label)
                .putExtra(ReminderReceiver.EXTRA_EVENT_TIME, reminder.eventTime?.toString())
        }
        return PendingIntent.getBroadcast(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
