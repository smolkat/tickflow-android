package com.smolkat.tickflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CoreLogicTest {

    @Test
    fun formatCountdown_positiveZeroAndOvertime() {
        assertEquals("00:00", TimeFormatter.formatCountdown(0L))
        assertEquals("00:01", TimeFormatter.formatCountdown(250L))
        assertEquals("01:00", TimeFormatter.formatCountdown(60_000L))
        assertEquals("1:02:03", TimeFormatter.formatCountdown((3600L + 120L + 3L) * 1000L))
        assertEquals("+00:12", TimeFormatter.formatCountdown(-12_400L))
        assertEquals("+1:00:05", TimeFormatter.formatCountdown(-3_605_000L))
    }

    @Test
    fun formatStopwatch_splitsAndHours() {
        assertEquals("00:00.00", TimeFormatter.formatStopwatch(0L))
        assertEquals("01:05.42", TimeFormatter.formatStopwatch(65_429L))
        assertEquals("1:00:00.09", TimeFormatter.formatStopwatch(3_600_090L))
        assertEquals(".09", TimeFormatter.formatCentiseconds(90L))
    }

    @Test
    fun digitsToMillis_parsesKeypadInput() {
        assertEquals(0L, TimeFormatter.digitsToMillis(""))
        assertEquals(30_000L, TimeFormatter.digitsToMillis("30"))
        assertEquals(90_000L, TimeFormatter.digitsToMillis("130"))
        assertEquals(3_661_000L, TimeFormatter.digitsToMillis("10101"))
        val (h, m, s) = TimeFormatter.formatDigitsDisplay("542")
        assertEquals("00", h)
        assertEquals("05", m)
        assertEquals("42", s)
    }

    @Test
    fun timerItem_remainingAndProgress() {
        val running = TimerItem(
            id = "t1",
            label = "Tea",
            durationMillis = 60_000L,
            remainingMillis = 60_000L,
            status = TimerStatus.RUNNING,
            endTimeWallMillis = 160_000L
        )
        assertEquals(30_000L, running.computeRemainingMillis(130_000L))
        assertEquals(0.5f, running.progressFraction(130_000L), 0.001f)
        assertEquals(0f, running.progressFraction(170_000L), 0.001f)

        val finished = running.copy(status = TimerStatus.FINISHED, finishedAtWallMillis = 160_000L)
        assertEquals(-15_000L, finished.computeRemainingMillis(175_000L))
    }

    @Test
    fun intervalRoutine_flattensWarmupRoundsAndCooldown() {
        val routine = IntervalRoutine(
            id = "test",
            name = "Test",
            rounds = 3,
            phases = listOf(
                IntervalPhase("Work", 40_000L, PhaseKind.WORK),
                IntervalPhase("Rest", 20_000L, PhaseKind.REST)
            ),
            warmupMillis = 10_000L,
            cooldownMillis = 15_000L
        )
        val steps = routine.buildSteps()
        assertEquals(1 + 3 * 2 + 1, steps.size)
        assertEquals("Warm Up", steps.first().name)
        assertEquals("Cool Down", steps.last().name)
        assertEquals(205_000L, routine.totalDurationMillis())
        assertTrue(BuiltInDefaults.defaultRoutines().all { it.totalDurationMillis() > 0L })
    }

    @Test
    fun lapSummary_identifiesFastestSlowestAndAverage() {
        assertNull(LapSummary.compute(emptyList()).fastestIndex)
        val single = listOf(LapRecord(1, 10_000L, 10_000L))
        assertNull(LapSummary.compute(single).fastestIndex)
        assertEquals(10_000L, LapSummary.compute(single).averageLapMillis)

        val laps = listOf(
            LapRecord(1, 12_000L, 12_000L),
            LapRecord(2, 20_000L, 8_000L),
            LapRecord(3, 36_000L, 16_000L)
        )
        val summary = LapSummary.compute(laps)
        assertEquals(2, summary.fastestIndex)
        assertEquals(3, summary.slowestIndex)
        assertEquals(12_000L, summary.averageLapMillis)
    }

    @Test
    fun statsCalculator_computesStreakAndTotals() {
        val tz = TimeZone.getTimeZone("UTC")
        fun dayMs(dayOfMonth: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, dayOfMonth, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val entries = listOf(
            HistoryEntry("1", "Focus", HistoryCategory.TIMER, 1_500_000L, dayMs(19)),
            HistoryEntry("2", "HIIT", HistoryCategory.INTERVAL, 600_000L, dayMs(19)),
            HistoryEntry("3", "Tea", HistoryCategory.TIMER, 180_000L, dayMs(18)),
            HistoryEntry("4", "Run", HistoryCategory.STOPWATCH, 900_000L, dayMs(17)),
            HistoryEntry("5", "Old", HistoryCategory.TIMER, 300_000L, dayMs(10))
        )
        val snap = StatsCalculator.compute(entries, dayMs(19), tz)
        assertEquals(5, snap.totalSessions)
        assertEquals(3_480_000L, snap.totalDurationMillis)
        assertEquals(2, snap.todaySessions)
        assertEquals(2_100_000L, snap.todayDurationMillis)
        assertEquals(3, snap.currentStreakDays)
    }
}
