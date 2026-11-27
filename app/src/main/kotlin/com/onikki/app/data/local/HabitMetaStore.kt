package com.onikki.app.data.local

import android.content.Context
import com.onikki.app.domain.habits.HabitMeta

/** Each habit's importance, time and reminder level (kept beside the habit, by its id). */
class HabitMetaStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("habit_meta", Context.MODE_PRIVATE)

    fun get(habitId: Long): HabitMeta = HabitMeta.decode(prefs.getString("h$habitId", null))

    fun all(): Map<Long, HabitMeta> = prefs.all.mapNotNull { (k, v) ->
        k.removePrefix("h").toLongOrNull()?.let { it to HabitMeta.decode(v as? String) }
    }.toMap()

    fun set(habitId: Long, meta: HabitMeta) {
        prefs.edit().putString("h$habitId", HabitMeta.encode(meta)).apply()
    }

    fun remove(habitId: Long) {
        prefs.edit().remove("h$habitId").apply()
    }
}
