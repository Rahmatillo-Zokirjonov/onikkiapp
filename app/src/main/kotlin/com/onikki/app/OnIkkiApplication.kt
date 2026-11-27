package com.onikki.app

import android.app.Application
import com.onikki.app.data.db.AppDatabase
import com.onikki.app.data.local.LocationStore
import com.onikki.app.data.local.NotificationSettingsStore
import com.onikki.app.data.repository.BlockOverrides
import com.onikki.app.data.repository.ScreenTimeRepository
import com.onikki.app.domain.notifications.ReminderNotifier
import com.onikki.app.domain.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.time.LocalDate

class OnIkkiApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Before anything (the accessibility service runs in this process) can ask "is this app unlocked?".
        BlockOverrides.init(this)
        ReminderNotifier.createChannels(this)
        // 📍 Harakat: recording runs by itself (it's off only if the user turned it off).
        com.onikki.app.service.MoveTrackingService.ensureStarted(this)
        keepRemindersInSync()
        appScope.launch(Dispatchers.IO) {
            runCatching { com.onikki.app.data.repository.VocabSeeder.ensure(this@OnIkkiApplication, database) }
            // Once: drop the transactions earlier versions made from refused payments ("OTKAZANO …").
            runCatching {
                val prefs = getSharedPreferences("migrations", MODE_PRIVATE)
                if (!prefs.getBoolean("sms_declined_v1", false)) {
                    com.onikki.app.domain.sms.BankSmsImporter(this@OnIkkiApplication).removeDeclined()
                    prefs.edit().putBoolean("sms_declined_v1", true).apply()
                }
            }
            runCatching { com.onikki.app.data.repository.SheetSyncRepository(this@OnIkkiApplication, database).sync() }
            // The word widget picks from the words just seeded / learned.
            runCatching { com.onikki.app.ui.widget.WordWidget.refresh(this@OnIkkiApplication) }
        }
        appScope.launch(Dispatchers.IO) {
            runCatching {
                ScreenTimeRepository(
                    this@OnIkkiApplication, database.appUsageDao(), database.appLimitDao(), database.dailyReviewDao(),
                    database.blockZoneDao(), appUsageHoursDao = database.usageHoursDao()
                ).run {
                    syncToday()
                    backfillHistory()
                }
            }
        }
    }

    /**
     * Any change that affects reminders — a task added/edited/done, a debt, a note reminder, the reminder settings or the
     * city (prayer times) — re-plans the alarms, so no screen has to remember to do it.
     */
    @OptIn(FlowPreview::class)
    private fun keepRemindersInSync() {
        val scheduler = ReminderScheduler(this)
        val today = LocalDate.now()
        appScope.launch {
            combine(
                // Room re-emits on any write to these tables, so the date range only needs to exist, not stay current.
                database.taskDao().observeBetween(today, today.plusDays(2)),
                database.debtDao().observeAll(),
                // Notes + planned expenses combined into one signal (combine() takes at most 5 flows).
                combine(
                    database.noteDao().observeWithReminder(),
                    database.plannedExpenseDao().observeRemindable(),
                    database.timetableDao().observeAll(),
                    database.homeworkDao().observePending()
                ) { _, _, _, _ -> },
                NotificationSettingsStore(this@OnIkkiApplication).settings,
                LocationStore(this@OnIkkiApplication).city
            ) { _, _, _, _, _ -> }
                .debounce(500)
                .collect { scheduler.resync() }
        }
    }
}
