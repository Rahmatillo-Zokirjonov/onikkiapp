package com.onikki.app.domain.notifications

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.onikki.app.MainActivity
import com.onikki.app.R
import com.onikki.app.domain.permissions.PermissionChecker
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.receiver.ReminderReceiver
import com.onikki.app.ui.plan.PlanAlertActivity

const val PLAN_SNOOZE_MINUTES = 10L

/**
 * A plan block starting, at the level the user set for it: NORMAL → shade only, IMPORTANT → banner over
 * the open app, URGENT → alarm-style full screen over other apps until "Boshladim" or snooze.
 */
object PlanNotifier {
    const val EXTRA_TITLE = "plan_title"
    const val EXTRA_TEXT = "plan_text"
    const val EXTRA_LEVEL = "plan_level"
    const val EXTRA_ID = "plan_id"

    fun id(key: String): Int = "plan:$key".hashCode()

    fun show(context: Context, key: String, title: String, text: String, level: NotifyLevel) {
        if (level == NotifyLevel.OFF) return
        val urgent = level == NotifyLevel.URGENT
        val nid = id(key)
        // Over whatever app is open, even with the app's notifications muted.
        if (urgent && PermissionChecker.canDrawOverlays(context)) {
            runCatching { context.startActivity(PlanAlertActivity.intent(context, nid, title, text)) }
        }
        if (!PermissionChecker.hasNotificationPermission(context)) return
        val channel = when (level) {
            NotifyLevel.URGENT -> ReminderChannel.PLAN_URGENT
            NotifyLevel.IMPORTANT -> ReminderChannel.PLAN_IMPORTANT
            else -> ReminderChannel.PLAN
        }
        val open = PendingIntent.getActivity(
            context, nid,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(if (level == NotifyLevel.NORMAL) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
        if (level != NotifyLevel.NORMAL) {
            builder.addAction(0, "$PLAN_SNOOZE_MINUTES daqiqadan keyin", action(context, ReminderReceiver.ACTION_PLAN_SNOOZE, nid, title, text, level))
        }
        if (urgent) {
            builder.addAction(0, "Boshladim", action(context, ReminderReceiver.ACTION_DISMISS, nid, title, text, level))
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(
                    PendingIntent.getActivity(context, nid, PlanAlertActivity.intent(context, nid, title, text), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                    true
                )
        }
        val n = builder.build()
        if (urgent) n.flags = n.flags or Notification.FLAG_INSISTENT
        @Suppress("MissingPermission") // checked above
        NotificationManagerCompat.from(context).notify(nid, n)
    }

    private fun action(context: Context, action: String, nid: Int, title: String, text: String, level: NotifyLevel): PendingIntent =
        PendingIntent.getBroadcast(
            context, "$action:$nid".hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(action)
                .putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, nid)
                .putExtra(EXTRA_ID, nid)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_LEVEL, level.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Shows the same alert again in [PLAN_SNOOZE_MINUTES] minutes. */
    fun snooze(context: Context, nid: Int, title: String, text: String, level: NotifyLevel) {
        NotificationManagerCompat.from(context).cancel(nid)
        val pi = PendingIntent.getBroadcast(
            context, "show:$nid".hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_PLAN_SHOW)
                .putExtra(EXTRA_ID, nid).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text).putExtra(EXTRA_LEVEL, level.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = System.currentTimeMillis() + PLAN_SNOOZE_MINUTES * 60_000
        val am = context.getSystemService(AlarmManager::class.java)
        runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }.onFailure { am.set(AlarmManager.RTC_WAKEUP, at, pi) }
    }
}
