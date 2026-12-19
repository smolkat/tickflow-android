package com.smolkat.tickflow.core

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure Kotlin stats calculator for activity history.
 */
object StatsCalculator {

    data class StatsSnapshot(
        val totalSessions: Int,
        val totalDurationMillis: Long,
        val todaySessions: Int,
        val todayDurationMillis: Long,
        val currentStreakDays: Int
    )

    fun compute(
        entries: List<HistoryEntry>,
        nowWallMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): StatsSnapshot {
        if (entries.isEmpty()) {
            return StatsSnapshot(0, 0L, 0, 0L, 0)
        }
        val todayKey = dayKey(nowWallMillis, timeZone)
        val todayEntries = entries.filter { dayKey(it.completedAtWallMillis, timeZone) == todayKey }
        val activeDays = entries.map { dayKey(it.completedAtWallMillis, timeZone) }.toSet()

        var streak = 0
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowWallMillis }
        // Start from today; if no session today, allow streak continuing from yesterday.
        if (todayKey !in activeDays) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (dayKey(cal.timeInMillis, timeZone) in activeDays) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        return StatsSnapshot(
            totalSessions = entries.size,
            totalDurationMillis = entries.sumOf { it.durationMillis },
            todaySessions = todayEntries.size,
            todayDurationMillis = todayEntries.sumOf { it.durationMillis },
            currentStreakDays = streak
        )
    }

    private fun dayKey(millis: Long, timeZone: TimeZone): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }
}
