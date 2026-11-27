package com.onikki.app.domain.habits

import com.onikki.app.data.db.entity.Habit
import com.onikki.app.domain.plan.NotifyLevel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class HabitMetaTest {
    @Test
    fun metaRoundTripAndDefaults() {
        val m = HabitMeta(3, LocalTime.of(7, 0), NotifyLevel.URGENT)
        assertEquals(m, HabitMeta.decode(HabitMeta.encode(m)))
        assertEquals(HabitMeta(), HabitMeta.decode(null))
        assertEquals(HabitMeta(2, null, NotifyLevel.NORMAL), HabitMeta.decode("2||NORMAL"))
        assertEquals("★★★", m.stars)
        assertEquals("★☆☆", HabitMeta(1).stars)
    }

    private fun stats(id: Long, name: String, active: Boolean, done: Boolean) = HabitStats(
        habit = Habit(id = id, name = name, icon = "•", dailyTarget = 1),
        todayCount = if (done) 1 else 0,
        isActiveToday = active,
        currentStreak = 0,
        bestStreak = 0,
        completionRate = 0f,
        last7Days = emptyList(),
        history = emptyList(),
        totalDoneDays = 0
    )

    @Test
    fun toDoFirstByImportanceThenTime() {
        val list = listOf(
            stats(1, "Sport", active = true, done = false),
            stats(2, "Kitob", active = true, done = true),
            stats(3, "Suv", active = true, done = false),
            stats(4, "Bozor", active = false, done = false),
            stats(5, "Namoz", active = true, done = false)
        )
        val meta = mapOf(1L to HabitMeta(2, LocalTime.of(18, 0)), 3L to HabitMeta(2, LocalTime.of(8, 0)), 5L to HabitMeta(3))
        val sorted = HabitOrder.sorted(list) { meta[it] ?: HabitMeta() }
        assertEquals(listOf("Namoz", "Suv", "Sport", "Kitob", "Bozor"), sorted.map { it.habit.name })
        assertEquals(HabitOrder.Group.DONE, HabitOrder.groupOf(list[1]))
        assertEquals(HabitOrder.Group.REST, HabitOrder.groupOf(list[3]))
    }
}
