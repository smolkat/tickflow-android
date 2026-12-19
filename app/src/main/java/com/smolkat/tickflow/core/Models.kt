package com.smolkat.tickflow.core

/**
 * Pure Kotlin domain models for TickFlow (JVM-testable).
 */
enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    FINISHED
}

data class TimerItem(
    val id: String,
    val label: String,
    val durationMillis: Long,
    val remainingMillis: Long,
    val status: TimerStatus = TimerStatus.IDLE,
    /** Wall-clock System.currentTimeMillis() when running timer hits 0. */
    val endTimeWallMillis: Long = 0L,
    /** Wall-clock System.currentTimeMillis() when timer finished (for overtime display). */
    val finishedAtWallMillis: Long = 0L,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true
) {
    /** Positive remaining time if not expired, or negative overtime if expired. */
    fun computeRemainingMillis(nowWallMillis: Long): Long {
        return when (status) {
            TimerStatus.RUNNING -> endTimeWallMillis - nowWallMillis
            TimerStatus.FINISHED -> -(nowWallMillis - finishedAtWallMillis).coerceAtLeast(0L)
            else -> remainingMillis
        }
    }

    fun progressFraction(nowWallMillis: Long): Float {
        if (durationMillis <= 0L) return 0f
        val rem = computeRemainingMillis(nowWallMillis)
        if (rem <= 0L) return 0f
        return (rem.toFloat() / durationMillis.toFloat()).coerceIn(0f, 1f)
    }
}

data class TimerPreset(
    val id: String,
    val label: String,
    val durationMillis: Long
)

enum class PhaseKind(val colorHex: Long) {
    WARMUP(0xFFF59E0B),
    WORK(0xFFEF4444),
    FOCUS(0xFF22D3EE),
    REST(0xFF10B981),
    COOLDOWN(0xFF818CF8),
    BREATH(0xFF38BDF8)
}

data class IntervalPhase(
    val name: String,
    val durationMillis: Long,
    val kind: PhaseKind = PhaseKind.WORK
)

data class IntervalRoutine(
    val id: String,
    val name: String,
    val rounds: Int,
    val phases: List<IntervalPhase>,
    val warmupMillis: Long = 0L,
    val cooldownMillis: Long = 0L,
    val builtIn: Boolean = false
) {
    /** Flattens warmup + (phases * rounds) + cooldown into ordered executable steps. */
    fun buildSteps(): List<IntervalStep> {
        val steps = mutableListOf<IntervalStep>()
        if (warmupMillis > 0L) {
            steps += IntervalStep("Warm Up", warmupMillis, PhaseKind.WARMUP, roundIndex = 0, totalRounds = rounds)
        }
        val safeRounds = rounds.coerceAtLeast(1)
        for (round in 1..safeRounds) {
            for (phase in phases) {
                if (phase.durationMillis > 0L) {
                    steps += IntervalStep(phase.name, phase.durationMillis, phase.kind, roundIndex = round, totalRounds = safeRounds)
                }
            }
        }
        if (cooldownMillis > 0L) {
            steps += IntervalStep("Cool Down", cooldownMillis, PhaseKind.COOLDOWN, roundIndex = safeRounds, totalRounds = safeRounds)
        }
        return steps
    }

    fun totalDurationMillis(): Long = buildSteps().sumOf { it.durationMillis }
}

data class IntervalStep(
    val name: String,
    val durationMillis: Long,
    val kind: PhaseKind,
    val roundIndex: Int,
    val totalRounds: Int
)

data class IntervalState(
    val routineId: String,
    val stepIndex: Int = 0,
    val status: TimerStatus = TimerStatus.IDLE,
    val remainingMillis: Long = 0L,
    val endTimeWallMillis: Long = 0L,
    val lastCountdownBeepSecond: Int = -1
)

data class LapRecord(
    val index: Int,
    val splitMillis: Long,
    val lapMillis: Long
)

data class LapSummary(
    val fastestIndex: Int?,
    val slowestIndex: Int?,
    val averageLapMillis: Long
) {
    companion object {
        fun compute(laps: List<LapRecord>): LapSummary {
            if (laps.isEmpty()) return LapSummary(null, null, 0L)
            val avg = laps.sumOf { it.lapMillis } / laps.size
            if (laps.size < 2) return LapSummary(null, null, avg)
            val fastest = laps.minByOrNull { it.lapMillis }?.index
            val slowest = laps.maxByOrNull { it.lapMillis }?.index
            return LapSummary(fastest, slowest, avg)
        }
    }
}

enum class HistoryCategory {
    TIMER,
    INTERVAL,
    STOPWATCH
}

data class HistoryEntry(
    val id: String,
    val label: String,
    val category: HistoryCategory,
    val durationMillis: Long,
    val completedAtWallMillis: Long
)

enum class ThemeMode {
    SYSTEM,
    DARK,
    AMOLED,
    LIGHT
}

enum class AccentPalette(
    val key: String,
    val displayName: String,
    val primaryHex: Long,
    val secondaryHex: Long
) {
    CYAN("cyan", "Cyan", 0xFF22D3EE, 0xFF3B82F6),
    CORAL("coral", "Coral", 0xFFFB7185, 0xFFF97316),
    EMERALD("emerald", "Mint", 0xFF10B981, 0xFF14B8A6),
    AMBER("amber", "Amber", 0xFFF59E0B, 0xFFEF4444);

    companion object {
        fun fromKey(key: String?): AccentPalette = entries.firstOrNull { it.key == key } ?: CYAN
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: AccentPalette = AccentPalette.CYAN,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val countdownBeeps: Boolean = true,
    val keepScreenOn: Boolean = true
)

object BuiltInDefaults {
    fun defaultPresets(): List<TimerPreset> = listOf(
        TimerPreset("p_1m", "1 min", 60_000L),
        TimerPreset("p_3m", "Tea", 180_000L),
        TimerPreset("p_5m", "Break", 300_000L),
        TimerPreset("p_10m", "Pasta", 600_000L),
        TimerPreset("p_15m", "Power Nap", 900_000L),
        TimerPreset("p_25m", "Focus", 1_500_000L),
        TimerPreset("p_45m", "Deep Work", 2_700_000L),
        TimerPreset("p_60m", "1 hour", 3_600_000L)
    )

    fun defaultRoutines(): List<IntervalRoutine> = listOf(
        IntervalRoutine(
            id = "r_hiit",
            name = "Classic HIIT",
            rounds = 8,
            phases = listOf(
                IntervalPhase("Work", 40_000L, PhaseKind.WORK),
                IntervalPhase("Rest", 20_000L, PhaseKind.REST)
            ),
            warmupMillis = 15_000L,
            cooldownMillis = 30_000L,
            builtIn = true
        ),
        IntervalRoutine(
            id = "r_tabata",
            name = "Tabata Sprint",
            rounds = 8,
            phases = listOf(
                IntervalPhase("Sprint", 20_000L, PhaseKind.WORK),
                IntervalPhase("Recover", 10_000L, PhaseKind.REST)
            ),
            warmupMillis = 10_000L,
            builtIn = true
        ),
        IntervalRoutine(
            id = "r_pomodoro",
            name = "Pomodoro",
            rounds = 4,
            phases = listOf(
                IntervalPhase("Focus", 25 * 60_000L, PhaseKind.FOCUS),
                IntervalPhase("Short Break", 5 * 60_000L, PhaseKind.REST)
            ),
            cooldownMillis = 15 * 60_000L,
            builtIn = true
        ),
        IntervalRoutine(
            id = "r_box",
            name = "Box Breathing",
            rounds = 6,
            phases = listOf(
                IntervalPhase("Inhale", 4_000L, PhaseKind.BREATH),
                IntervalPhase("Hold", 4_000L, PhaseKind.WARMUP),
                IntervalPhase("Exhale", 4_000L, PhaseKind.REST),
                IntervalPhase("Hold", 4_000L, PhaseKind.COOLDOWN)
            ),
            builtIn = true
        ),
        IntervalRoutine(
            id = "r_stretch",
            name = "Quick Stretch",
            rounds = 7,
            phases = listOf(
                IntervalPhase("Hold Pose", 30_000L, PhaseKind.FOCUS),
                IntervalPhase("Switch", 10_000L, PhaseKind.REST)
            ),
            builtIn = true
        )
    )
}
