package com.onikki.app.data.local

import android.content.Context
import com.onikki.app.domain.move.Place
import com.onikki.app.domain.move.Places
import com.onikki.app.domain.move.StepSample
import com.onikki.app.domain.move.TrackCodec
import com.onikki.app.domain.move.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The movement track, one small text file per day, kept only on the phone; plus its settings. */
class MoveStore(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "move").apply { mkdirs() }
    private val prefs = context.applicationContext.getSharedPreferences("move", Context.MODE_PRIVATE)

    private fun fileFor(date: LocalDate) = File(dir, "track_$date.tsv")

    private fun dateOf(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()

    @Synchronized
    fun append(p: TrackPoint) = fileFor(dateOf(p.t)).appendText(TrackCodec.point(p) + "\n")

    @Synchronized
    fun append(s: StepSample) = fileFor(dateOf(s.t)).appendText(TrackCodec.steps(s) + "\n")

    /** "Still running" every few minutes (so a long stay without new fixes is still known). */
    @Synchronized
    fun beat(t: Long) = fileFor(dateOf(t)).appendText(TrackCodec.beat(t) + "\n")

    suspend fun day(date: LocalDate): Triple<List<TrackPoint>, List<StepSample>, List<Long>> = withContext(Dispatchers.IO) {
        val f = fileFor(date)
        if (f.exists()) TrackCodec.decode(f.readText()) else Triple(emptyList(), emptyList(), emptyList())
    }

    /** Places the user named (Uy, Universitet…). */
    fun places(): List<Place> = Places.decode(prefs.getString("places", "").orEmpty())
    fun setPlaces(list: List<Place>) = prefs.edit().putString("places", Places.encode(list)).apply()

    /** Tracking is on unless the user turned it off. */
    fun enabled(): Boolean = prefs.getBoolean("enabled", true)
    fun setEnabled(on: Boolean) = prefs.edit().putBoolean("enabled", on).apply()

    /** "Turing, yuring" after this many still minutes; 0 = off (the user picks it). */
    fun sitReminder(): Int = prefs.getInt("sit_min", 0)
    fun setSitReminder(minutes: Int) = prefs.edit().putInt("sit_min", minutes).apply()

    /** The step counter's running total at the last sample (it counts from boot). */
    fun lastCounter(): Float = prefs.getFloat("last_counter", -1f)
    fun setLastCounter(v: Float) = prefs.edit().putFloat("last_counter", v).apply()

    /** When the user last walked (epoch ms) and the sitting stretch already reminded about. */
    fun lastActive(): Long = prefs.getLong("last_active", 0)
    fun setLastActive(t: Long) = prefs.edit().putLong("last_active", t).apply()
    fun remindedFor(): Long = prefs.getLong("reminded_for", 0)
    fun setRemindedFor(t: Long) = prefs.edit().putLong("reminded_for", t).apply()

    /** Days older than [keepDays] are removed (the track stays small). */
    fun prune(keepDays: Long = 120) {
        val oldest = LocalDate.now().minusDays(keepDays)
        dir.listFiles()?.forEach { f ->
            val d = runCatching { LocalDate.parse(f.name.removePrefix("track_").removeSuffix(".tsv")) }.getOrNull()
            if (d != null && d.isBefore(oldest)) f.delete()
        }
    }
}
