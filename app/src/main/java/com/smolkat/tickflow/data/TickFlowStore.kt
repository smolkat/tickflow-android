package com.smolkat.tickflow.data

import android.content.Context
import com.smolkat.tickflow.core.AccentPalette
import com.smolkat.tickflow.core.AppSettings
import com.smolkat.tickflow.core.BuiltInDefaults
import com.smolkat.tickflow.core.HistoryCategory
import com.smolkat.tickflow.core.HistoryEntry
import com.smolkat.tickflow.core.IntervalPhase
import com.smolkat.tickflow.core.IntervalRoutine
import com.smolkat.tickflow.core.IntervalState
import com.smolkat.tickflow.core.LapRecord
import com.smolkat.tickflow.core.PhaseKind
import com.smolkat.tickflow.core.ThemeMode
import com.smolkat.tickflow.core.TimerItem
import com.smolkat.tickflow.core.TimerPreset
import com.smolkat.tickflow.core.TimerStatus
import org.json.JSONArray
import org.json.JSONObject

data class StopwatchPersistedState(
    val running: Boolean = false,
    val accumulatedMillis: Long = 0L,
    val startElapsedRealtime: Long = 0L,
    val laps: List<LapRecord> = emptyList()
)

class TickFlowStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTimers(): List<TimerItem> {
        val raw = prefs.getString(KEY_TIMERS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TimerItem(
                            id = o.getString("id"),
                            label = o.optString("label", "Timer"),
                            durationMillis = o.getLong("duration"),
                            remainingMillis = o.getLong("remaining"),
                            status = runCatching { TimerStatus.valueOf(o.getString("status")) }.getOrDefault(TimerStatus.IDLE),
                            endTimeWallMillis = o.optLong("endWall", 0L),
                            finishedAtWallMillis = o.optLong("finishedWall", 0L),
                            soundEnabled = o.optBoolean("sound", true),
                            vibrateEnabled = o.optBoolean("vibrate", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveTimers(timers: List<TimerItem>) {
        val arr = JSONArray()
        for (t in timers) {
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("label", t.label)
                put("duration", t.durationMillis)
                put("remaining", t.remainingMillis)
                put("status", t.status.name)
                put("endWall", t.endTimeWallMillis)
                put("finishedWall", t.finishedAtWallMillis)
                put("sound", t.soundEnabled)
                put("vibrate", t.vibrateEnabled)
            })
        }
        prefs.edit().putString(KEY_TIMERS, arr.toString()).apply()
    }

    fun loadPresets(): List<TimerPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return BuiltInDefaults.defaultPresets()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TimerPreset(
                            id = o.getString("id"),
                            label = o.getString("label"),
                            durationMillis = o.getLong("duration")
                        )
                    )
                }
            }
        }.getOrDefault(BuiltInDefaults.defaultPresets())
    }

    fun savePresets(presets: List<TimerPreset>) {
        val arr = JSONArray()
        for (p in presets) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("duration", p.durationMillis)
            })
        }
        prefs.edit().putString(KEY_PRESETS, arr.toString()).apply()
    }

    fun loadCustomRoutines(): List<IntervalRoutine> {
        val raw = prefs.getString(KEY_CUSTOM_ROUTINES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val phasesArr = o.getJSONArray("phases")
                    val phases = buildList {
                        for (j in 0 until phasesArr.length()) {
                            val po = phasesArr.getJSONObject(j)
                            add(
                                IntervalPhase(
                                    name = po.getString("name"),
                                    durationMillis = po.getLong("duration"),
                                    kind = runCatching { PhaseKind.valueOf(po.getString("kind")) }.getOrDefault(PhaseKind.WORK)
                                )
                            )
                        }
                    }
                    add(
                        IntervalRoutine(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            rounds = o.getInt("rounds"),
                            phases = phases,
                            warmupMillis = o.optLong("warmup", 0L),
                            cooldownMillis = o.optLong("cooldown", 0L),
                            builtIn = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomRoutines(routines: List<IntervalRoutine>) {
        val arr = JSONArray()
        for (r in routines.filter { !it.builtIn }) {
            val phasesArr = JSONArray()
            for (p in r.phases) {
                phasesArr.put(JSONObject().apply {
                    put("name", p.name)
                    put("duration", p.durationMillis)
                    put("kind", p.kind.name)
                })
            }
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("rounds", r.rounds)
                put("phases", phasesArr)
                put("warmup", r.warmupMillis)
                put("cooldown", r.cooldownMillis)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_ROUTINES, arr.toString()).apply()
    }

    fun loadIntervalState(): IntervalState? {
        val raw = prefs.getString(KEY_INTERVAL_STATE, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            IntervalState(
                routineId = o.getString("routineId"),
                stepIndex = o.optInt("stepIndex", 0),
                status = runCatching { TimerStatus.valueOf(o.getString("status")) }.getOrDefault(TimerStatus.IDLE),
                remainingMillis = o.optLong("remaining", 0L),
                endTimeWallMillis = o.optLong("endWall", 0L),
                lastCountdownBeepSecond = -1
            )
        }.getOrNull()
    }

    fun saveIntervalState(state: IntervalState?) {
        if (state == null) {
            prefs.edit().remove(KEY_INTERVAL_STATE).apply()
            return
        }
        val o = JSONObject().apply {
            put("routineId", state.routineId)
            put("stepIndex", state.stepIndex)
            put("status", state.status.name)
            put("remaining", state.remainingMillis)
            put("endWall", state.endTimeWallMillis)
        }
        prefs.edit().putString(KEY_INTERVAL_STATE, o.toString()).apply()
    }

    fun loadStopwatchState(): StopwatchPersistedState {
        val raw = prefs.getString(KEY_STOPWATCH, null) ?: return StopwatchPersistedState()
        return runCatching {
            val o = JSONObject(raw)
            val lapsArr = o.optJSONArray("laps") ?: JSONArray()
            val laps = buildList {
                for (i in 0 until lapsArr.length()) {
                    val lo = lapsArr.getJSONObject(i)
                    add(LapRecord(lo.getInt("index"), lo.getLong("split"), lo.getLong("lap")))
                }
            }
            StopwatchPersistedState(
                running = o.optBoolean("running", false),
                accumulatedMillis = o.optLong("accumulated", 0L),
                startElapsedRealtime = o.optLong("startElapsed", 0L),
                laps = laps
            )
        }.getOrDefault(StopwatchPersistedState())
    }

    fun saveStopwatchState(state: StopwatchPersistedState) {
        val lapsArr = JSONArray()
        for (l in state.laps) {
            lapsArr.put(JSONObject().apply {
                put("index", l.index)
                put("split", l.splitMillis)
                put("lap", l.lapMillis)
            })
        }
        val o = JSONObject().apply {
            put("running", state.running)
            put("accumulated", state.accumulatedMillis)
            put("startElapsed", state.startElapsedRealtime)
            put("laps", lapsArr)
        }
        prefs.edit().putString(KEY_STOPWATCH, o.toString()).apply()
    }

    fun loadHistory(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            id = o.getString("id"),
                            label = o.optString("label", "Session"),
                            category = runCatching { HistoryCategory.valueOf(o.getString("category")) }.getOrDefault(HistoryCategory.TIMER),
                            durationMillis = o.getLong("duration"),
                            completedAtWallMillis = o.getLong("completedAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(entries: List<HistoryEntry>) {
        val trimmed = entries.take(MAX_HISTORY)
        val arr = JSONArray()
        for (e in trimmed) {
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("label", e.label)
                put("category", e.category.name)
                put("duration", e.durationMillis)
                put("completedAt", e.completedAtWallMillis)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching {
            val o = JSONObject(raw)
            AppSettings(
                themeMode = runCatching { ThemeMode.valueOf(o.getString("theme")) }.getOrDefault(ThemeMode.DARK),
                accent = AccentPalette.fromKey(o.optString("accent", "cyan")),
                soundEnabled = o.optBoolean("sound", true),
                vibrationEnabled = o.optBoolean("vibrate", true),
                countdownBeeps = o.optBoolean("beeps", true),
                keepScreenOn = o.optBoolean("keepScreenOn", true)
            )
        }.getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        val o = JSONObject().apply {
            put("theme", settings.themeMode.name)
            put("accent", settings.accent.key)
            put("sound", settings.soundEnabled)
            put("vibrate", settings.vibrationEnabled)
            put("beeps", settings.countdownBeeps)
            put("keepScreenOn", settings.keepScreenOn)
        }
        prefs.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "tickflow_prefs"
        private const val KEY_TIMERS = "timers"
        private const val KEY_PRESETS = "presets"
        private const val KEY_CUSTOM_ROUTINES = "custom_routines"
        private const val KEY_INTERVAL_STATE = "interval_state"
        private const val KEY_STOPWATCH = "stopwatch"
        private const val KEY_HISTORY = "history"
        private const val KEY_SETTINGS = "settings"
        private const val MAX_HISTORY = 250
    }
}
