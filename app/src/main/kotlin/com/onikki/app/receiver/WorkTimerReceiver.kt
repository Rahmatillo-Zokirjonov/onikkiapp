package com.onikki.app.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.onikki.app.MainActivity
import com.onikki.app.R
import com.onikki.app.data.local.PlanStore
import com.onikki.app.domain.permissions.PermissionChecker
import com.onikki.app.domain.plan.WorkLog
import com.onikki.app.domain.plan.WorkTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/** ⏸ / ▶ / ■ pressed on the timer notification: the day's work log is changed without opening the app. */
class WorkTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val app = context.applicationContext
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = PlanStore(app)
                val date = LocalDate.now()
                val now = System.currentTimeMillis()
                val logs = store.workLogs(date)
                val l = logs[key] ?: return@launch
                val next = when (intent.action) {
                    ACTION_PAUSE -> logs + (key to WorkTimer.pause(l, now))
                    ACTION_RESUME -> WorkTimer.start(logs, key, l.title, l.plannedMin, now)
                    ACTION_FINISH -> logs + (key to WorkTimer.finish(l, now))
                    else -> logs
                }
                store.saveWorkLogs(date, next)
                if (intent.action == ACTION_FINISH) {
                    val f = next.getValue(key)
                    store.saveMarks(date, store.marks(date) + (key to WorkTimer.markFor(f, now)))
                }
                WorkTimerNotifier.show(app, next.getValue(key), now)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.onikki.app.work.PAUSE"
        const val ACTION_RESUME = "com.onikki.app.work.RESUME"
        const val ACTION_FINISH = "com.onikki.app.work.FINISH"
        const val EXTRA_KEY = "key"
    }
}

/** The ongoing "⏱ Grammatika · 23:15" notification with ⏸ ▶ ■. */
object WorkTimerNotifier {
    private const val CHANNEL = "work_timer"
    private const val ID = 4501

    fun show(context: Context, l: WorkLog, now: Long) {
        if (l.finished) { cancel(context); done(context, l, now); return }
        if (!PermissionChecker.hasNotificationPermission(context)) return
        channel(context)
        val planned = if (l.plannedMin > 0) " / ${l.plannedMin} daq" else ""
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle((if (l.running) "⏱ " else "⏸ ") + l.title)
            .setContentText(if (l.running) "Ketmoqda$planned" else "Pauzada · ${l.minutes(now)} daq qilindi$planned")
            .setContentIntent(open(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (l.running) b.setUsesChronometer(true).setWhen(now - l.elapsedMs(now)).setShowWhen(true)
        if (l.running) b.addAction(0, "⏸ Pauza", action(context, WorkTimerReceiver.ACTION_PAUSE, l.key, 1))
        else b.addAction(0, "▶ Davom", action(context, WorkTimerReceiver.ACTION_RESUME, l.key, 2))
        b.addAction(0, "■ Tugatish", action(context, WorkTimerReceiver.ACTION_FINISH, l.key, 3))
        @Suppress("MissingPermission")
        runCatching { NotificationManagerCompat.from(context).notify(ID, b.build()) }
    }

    /** A short summary when an item is finished: "40 daq qilindi · rejada 60 (67%)". */
    private fun done(context: Context, l: WorkLog, now: Long) {
        if (!PermissionChecker.hasNotificationPermission(context)) return
        channel(context)
        val share = WorkTimer.share(l, now)?.let { " · rejada ${l.plannedMin} daq ($it%)" } ?: ""
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("✓ ${l.title}")
            .setContentText("${l.minutes(now)} daq qilindi$share")
            .setContentIntent(open(context))
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(10 * 60_000L)
            .build()
        @Suppress("MissingPermission")
        runCatching { NotificationManagerCompat.from(context).notify(ID + 1, n) }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    private fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Ish taymeri", NotificationManager.IMPORTANCE_LOW).apply { description = "Boshlangan ish vaqti (⏸ / ■)" })
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(context: Context, act: String, key: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 4500 + code,
        Intent(context, WorkTimerReceiver::class.java).setAction(act).putExtra(WorkTimerReceiver.EXTRA_KEY, key),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
