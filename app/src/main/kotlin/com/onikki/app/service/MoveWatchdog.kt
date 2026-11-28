package com.onikki.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.onikki.app.data.local.MoveStore

/**
 * Some phones (Xiaomi, Samsung…) stop the movement recording to save battery. Every 15 minutes
 * this checks it and starts it again if it's on but not running.
 */
object MoveWatchdog {
    private const val EVERY = 15 * 60_000L

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 4601, Intent(context, MoveWatchdogReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching { am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + EVERY, EVERY, pi) }
    }
}

class MoveWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!MoveTrackingService.running && MoveStore(context).enabled()) MoveTrackingService.ensureStarted(context)
    }
}
