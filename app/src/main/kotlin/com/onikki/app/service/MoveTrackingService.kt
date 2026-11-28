package com.onikki.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.onikki.app.MainActivity
import com.onikki.app.R
import com.onikki.app.data.local.MoveStore
import com.onikki.app.domain.move.MovementAnalysis
import com.onikki.app.domain.move.StepSample
import com.onikki.app.domain.move.TrackPoint
import com.onikki.app.domain.permissions.PermissionChecker
import java.time.LocalTime

/**
 * Records where the user goes and how much they walk, all day, as cheaply as possible:
 * - still: one coarse fix (Wi-Fi / cell) every few minutes plus whatever other apps already got (passive);
 * - walking (the step counter moves) or driving (speed, distance, the significant-motion sensor):
 *   precise fixes every ~5 s / 10 m, so the drawn route follows the streets;
 * - steps come batched from the hardware counter (the CPU sleeps in between).
 * A quiet notification is required by Android for location in the background.
 */
class MoveTrackingService : Service(), SensorEventListener {
    private lateinit var store: MoveStore
    private var locationManager: LocationManager? = null
    private var precise = false
    private var lastPoint: TrackPoint? = null
    private var stepsToday = 0
    private val handler = Handler(Looper.getMainLooper())

    private val coarse = LocationListener { onFix(it) }
    private val fine = LocationListener { onFix(it) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = MoveStore(this)
        createChannel(this)
        val notification = notification("Harakat yozilmoqda")
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(NOTIFICATION_ID, notification)
        }.onFailure { stopSelf(); return }
        locationManager = getSystemService(LocationManager::class.java)
        if (store.lastActive() == 0L) store.setLastActive(System.currentTimeMillis())
        startCoarse()
        startSteps()
        armMotion()
        handler.postDelayed(tick, TICK_MS)
        runCatching { store.beat(System.currentTimeMillis()) }
        store.prune()
        running = true
        MoveWatchdog.schedule(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        runCatching { locationManager?.removeUpdates(coarse) }
        runCatching { locationManager?.removeUpdates(fine) }
        runCatching { getSystemService(SensorManager::class.java)?.unregisterListener(this) }
        runCatching { motionSensor?.let { getSystemService(SensorManager::class.java)?.cancelTriggerSensor(motion, it) } }
        super.onDestroy()
    }

    // ------------------------------------------------------------ location

    @SuppressLint("MissingPermission")
    private fun startCoarse() {
        val lm = locationManager ?: return
        if (!hasLocation(this)) return
        runCatching { lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 30_000L, 20f, coarse, Looper.getMainLooper()) }
        val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
        runCatching { lm.requestLocationUpdates(provider, COARSE_MS, 40f, coarse, Looper.getMainLooper()) }
    }

    /** Precise fixes while moving; back to coarse after [STILL_MS] without steps or speed. */
    @SuppressLint("MissingPermission")
    private fun setPrecise(on: Boolean) {
        if (on == precise || !hasLocation(this)) return
        val lm = locationManager ?: return
        precise = on
        if (on) {
            val provider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER else LocationManager.GPS_PROVIDER
            runCatching { lm.requestLocationUpdates(provider, FINE_MS, 10f, fine, Looper.getMainLooper()) }
        } else runCatching { lm.removeUpdates(fine) }
    }

    private fun onFix(l: Location) {
        val p = TrackPoint(l.time.takeIf { it > 0 } ?: System.currentTimeMillis(), l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 999f, if (l.hasSpeed()) l.speed else null)
        if (p.acc > MovementAnalysis.MAX_ACC) return
        val last = lastPoint
        // The same place again within a minute adds nothing.
        if (last != null && p.t - last.t < 60_000 && MovementAnalysis.meters(last.lat, last.lon, p.lat, p.lon) < 15) return
        lastPoint = p
        runCatching { store.append(p) }
        val now = System.currentTimeMillis()
        // Moving: by the reported speed, or (no speed in a bus / from Wi-Fi fixes) by the distance from the last fix.
        val moved = last != null && MovementAnalysis.meters(last.lat, last.lon, p.lat, p.lon) > maxOf(30.0, (p.acc + last.acc).toDouble())
        if ((p.speed ?: 0f) > 1.5f || moved) {
            lastMovement = now
            setPrecise(true)
        }
    }

    // ------------------------------------------------------------ the start of a trip

    private var motionSensor: Sensor? = null

    /** The significant-motion sensor wakes us the moment a walk or a ride starts (almost no battery; one-shot, re-armed). */
    private val motion = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            lastMovement = System.currentTimeMillis()
            setPrecise(true)
            armMotion()
        }
    }

    private fun armMotion() {
        val sm = getSystemService(SensorManager::class.java) ?: return
        val sensor = motionSensor ?: sm.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION) ?: return
        motionSensor = sensor
        runCatching { sm.requestTriggerSensor(motion, sensor) }
    }

    // ------------------------------------------------------------ steps

    private var lastMovement = 0L

    private fun startSteps() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return
        val sm = getSystemService(SensorManager::class.java) ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        // Batched: the sensor hub keeps counting while the phone sleeps and reports every ~20 s.
        sm.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL, 20_000_000)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val total = event.values.firstOrNull() ?: return
        val before = store.lastCounter()
        store.setLastCounter(total)
        // The counter starts again from 0 after a reboot.
        val delta = if (before < 0 || total < before) 0 else (total - before).toInt()
        if (delta <= 0) return
        // The real moment of the step (a batch arrives later than it was walked).
        val now = System.currentTimeMillis() - ((android.os.SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000).coerceIn(0, 10 * 60_000L)
        runCatching { store.append(StepSample(now, delta)) }
        stepsToday += delta
        if (delta >= 8) {
            lastMovement = now
            store.setLastActive(now)
            setPrecise(true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    // ------------------------------------------------------------ the periodic check

    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (precise && now - lastMovement > STILL_MS) setPrecise(false)
            checkSitting(now)
            // Alive and in place: the stay goes on (and gaps show when the phone stopped us).
            runCatching { store.beat(now) }
            runCatching { NotificationManagerCompat.from(this@MoveTrackingService).notify(NOTIFICATION_ID, notification(status())) }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun status(): String = if (precise) "Harakat yozilmoqda · yuryapsiz" else "Harakat yozilmoqda"

    /** "🪑 N daqiqa harakatsiz" once per sitting stretch, in waking hours, when the user set it. */
    private fun checkSitting(now: Long) {
        val limit = store.sitReminder()
        if (limit <= 0 || !PermissionChecker.hasNotificationPermission(this)) return
        val hour = LocalTime.now().hour
        if (hour < 7 || hour >= 23) return
        val since = store.lastActive().takeIf { it > 0 } ?: return
        val minutes = (now - since) / 60_000
        if (minutes < limit || store.remindedFor() == since) return
        store.setRemindedFor(since)
        val n = NotificationCompat.Builder(this, HEALTH_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("🪑 $minutes daqiqa harakatsiz")
            .setContentText("Turing, 5 daqiqa yuring — qon aylanishi va diqqat uchun foydali")
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        @Suppress("MissingPermission")
        runCatching { NotificationManagerCompat.from(this).notify(SIT_ID, n) }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE
    )

    private fun notification(text: String): Notification = NotificationCompat.Builder(this, TRACK_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("📍 Kunlik harakat")
        .setContentText(text)
        .setContentIntent(openApp())
        .setOngoing(true)
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .build()

    companion object {
        private const val TRACK_CHANNEL = "move_tracking"
        private const val HEALTH_CHANNEL = "move_health"
        private const val NOTIFICATION_ID = 4401
        private const val SIT_ID = 4402
        private const val COARSE_MS = 5 * 60_000L
        private const val FINE_MS = 5_000L
        private const val STILL_MS = 5 * 60_000L
        private const val TICK_MS = 5 * 60_000L

        /** Set while the service lives in this process (false again after the phone kills it). */
        @Volatile var running = false

        fun hasLocation(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(TRACK_CHANNEL, "Harakatni yozish", NotificationManager.IMPORTANCE_MIN).apply { description = "Kun bo'yi jim turadigan belgi" })
            nm.createNotificationChannel(NotificationChannel(HEALTH_CHANNEL, "Harakatsizlik eslatmasi", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Uzoq o'tirganda turib yurishni eslatadi" })
        }

        /** Starts recording if it's on and location is allowed (safe to call any time; failures are quiet). */
        fun ensureStarted(context: Context) {
            if (!MoveStore(context).enabled() || !hasLocation(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, MoveTrackingService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MoveTrackingService::class.java))
        }
    }
}
