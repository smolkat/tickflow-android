package com.smolkat.tickflow.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.smolkat.tickflow.audio.SoundHapticPlayer
import com.smolkat.tickflow.core.AppSettings
import com.smolkat.tickflow.core.BuiltInDefaults
import com.smolkat.tickflow.core.HistoryCategory
import com.smolkat.tickflow.core.HistoryEntry
import com.smolkat.tickflow.core.IntervalRoutine
import com.smolkat.tickflow.core.IntervalState
import com.smolkat.tickflow.core.IntervalStep
import com.smolkat.tickflow.core.LapRecord
import com.smolkat.tickflow.core.PhaseKind
import com.smolkat.tickflow.core.TimerItem
import com.smolkat.tickflow.core.TimerPreset
import com.smolkat.tickflow.core.TimerStatus
import com.smolkat.tickflow.receiver.TimerAlarmReceiver
import com.smolkat.tickflow.service.TimerService
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet

object TimerEngine {

    interface Listener {
        fun onStateChanged()
        fun onAlertChanged(ringingLabel: String?, ringingTimerId: String?)
    }

    private lateinit var appContext: Context
    private lateinit var store: TickFlowStore
    lateinit var player: SoundHapticPlayer
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<Listener>()
    private var initialized = false

    private val _timers = mutableListOf<TimerItem>()
    val timers: List<TimerItem> get() = _timers.toList()

    private val _presets = mutableListOf<TimerPreset>()
    val presets: List<TimerPreset> get() = _presets.toList()

    private val _customRoutines = mutableListOf<IntervalRoutine>()
    val allRoutines: List<IntervalRoutine>
        get() = BuiltInDefaults.defaultRoutines() + _customRoutines

    private val _history = mutableListOf<HistoryEntry>()
    val history: List<HistoryEntry> get() = _history.toList()

    var settings: AppSettings = AppSettings()
        private set

    var intervalState: IntervalState = IntervalState(BuiltInDefaults.defaultRoutines().first().id)
        private set

    var stopwatchRunning: Boolean = false
        private set
    private var stopwatchAccumulatedMs: Long = 0L
    private var stopwatchStartElapsed: Long = 0L
    private val _laps = mutableListOf<LapRecord>()
    val laps: List<LapRecord> get() = _laps.toList()

    var ringingTimerId: String? = null
        private set
    var ringingLabel: String? = null
        private set

    private val engineTick = object : Runnable {
        override fun run() {
            val changed = checkExpirationsAndCues()
            if (changed) notifyState()
            if (hasActiveCountdown()) {
                mainHandler.postDelayed(this, 250L)
            } else {
                tickScheduled = false
            }
        }
    }
    private var tickScheduled = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        store = TickFlowStore(appContext)
        player = SoundHapticPlayer(appContext)

        settings = store.loadSettings()
        _presets.clear()
        _presets.addAll(store.loadPresets())
        _customRoutines.clear()
        _customRoutines.addAll(store.loadCustomRoutines())
        _history.clear()
        _history.addAll(store.loadHistory())
        _timers.clear()
        _timers.addAll(store.loadTimers())

        val savedInterval = store.loadIntervalState()
        val firstRoutine = allRoutines.first()
        if (savedInterval != null && getRoutineById(savedInterval.routineId) != null) {
            intervalState = savedInterval
        } else {
            val firstStep = firstRoutine.buildSteps().firstOrNull()
            intervalState = IntervalState(
                routineId = firstRoutine.id,
                stepIndex = 0,
                status = TimerStatus.IDLE,
                remainingMillis = firstStep?.durationMillis ?: 0L
            )
        }

        val sw = store.loadStopwatchState()
        stopwatchRunning = sw.running
        stopwatchAccumulatedMs = sw.accumulatedMillis
        // Guard against reboot resetting elapsedRealtime
        val nowElapsed = SystemClock.elapsedRealtime()
        stopwatchStartElapsed = if (sw.running && sw.startElapsedRealtime <= nowElapsed) {
            sw.startElapsedRealtime
        } else {
            stopwatchRunning = false
            nowElapsed
        }
        _laps.clear()
        _laps.addAll(sw.laps)

        ensureEngineTick()
        syncService()
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun notifyState() {
        mainHandler.post {
            for (l in listeners) l.onStateChanged()
        }
    }

    private fun notifyAlert() {
        val label = ringingLabel
        val id = ringingTimerId
        mainHandler.post {
            for (l in listeners) l.onAlertChanged(label, id)
        }
    }

    fun hasActiveCountdown(): Boolean =
        _timers.any { it.status == TimerStatus.RUNNING } ||
            intervalState.status == TimerStatus.RUNNING

    fun hasAnyActiveWork(): Boolean =
        hasActiveCountdown() || stopwatchRunning || ringingLabel != null

    private fun ensureEngineTick() {
        if (!tickScheduled && hasActiveCountdown()) {
            tickScheduled = true
            mainHandler.postDelayed(engineTick, 200L)
        }
    }

    // ---- Settings ----

    fun updateSettings(newSettings: AppSettings) {
        settings = newSettings
        store.saveSettings(newSettings)
        notifyState()
    }

    // ---- Timers ----

    fun createAndStartTimer(label: String, durationMillis: Long, startImmediately: Boolean = true): TimerItem {
        val safeDuration = durationMillis.coerceAtLeast(1_000L)
        val now = System.currentTimeMillis()
        val item = TimerItem(
            id = UUID.randomUUID().toString(),
            label = label.ifBlank { "Timer" },
            durationMillis = safeDuration,
            remainingMillis = safeDuration,
            status = if (startImmediately) TimerStatus.RUNNING else TimerStatus.IDLE,
            endTimeWallMillis = if (startImmediately) now + safeDuration else 0L,
            soundEnabled = settings.soundEnabled,
            vibrateEnabled = settings.vibrationEnabled
        )
        _timers.add(0, item)
        store.saveTimers(_timers)
        if (startImmediately) {
            scheduleExactAlarm(item.id, item.label, item.endTimeWallMillis, isInterval = false)
            player.tapHaptic(settings.vibrationEnabled)
        }
        ensureEngineTick()
        syncService()
        notifyState()
        return item
    }

    fun toggleTimer(id: String) {
        val idx = _timers.indexOfFirst { it.id == id }
        if (idx < 0) return
        val t = _timers[idx]
        val now = System.currentTimeMillis()
        val updated = when (t.status) {
            TimerStatus.RUNNING -> {
                cancelAlarm(id)
                t.copy(
                    status = TimerStatus.PAUSED,
                    remainingMillis = (t.endTimeWallMillis - now).coerceAtLeast(0L),
                    endTimeWallMillis = 0L
                )
            }
            TimerStatus.IDLE, TimerStatus.PAUSED -> {
                val end = now + t.remainingMillis.coerceAtLeast(1_000L)
                scheduleExactAlarm(t.id, t.label, end, isInterval = false)
                t.copy(status = TimerStatus.RUNNING, endTimeWallMillis = end)
            }
            TimerStatus.FINISHED -> {
                stopAlarmIfMatches(id)
                t.copy(
                    status = TimerStatus.IDLE,
                    remainingMillis = t.durationMillis,
                    endTimeWallMillis = 0L,
                    finishedAtWallMillis = 0L
                )
            }
        }
        _timers[idx] = updated
        store.saveTimers(_timers)
        player.tapHaptic(settings.vibrationEnabled)
        ensureEngineTick()
        syncService()
        notifyState()
    }

    fun addOneMinuteToTimer(id: String) {
        val idx = _timers.indexOfFirst { it.id == id }
        if (idx < 0) return
        val t = _timers[idx]
        val now = System.currentTimeMillis()
        val updated = when (t.status) {
            TimerStatus.RUNNING -> {
                val newEnd = t.endTimeWallMillis + 60_000L
                scheduleExactAlarm(t.id, t.label, newEnd, isInterval = false)
                t.copy(durationMillis = t.durationMillis + 60_000L, endTimeWallMillis = newEnd)
            }
            TimerStatus.FINISHED -> {
                stopAlarmIfMatches(id)
                val newEnd = now + 60_000L
                scheduleExactAlarm(t.id, t.label, newEnd, isInterval = false)
                t.copy(
                    status = TimerStatus.RUNNING,
                    remainingMillis = 60_000L,
                    endTimeWallMillis = newEnd,
                    finishedAtWallMillis = 0L
                )
            }
            else -> t.copy(
                durationMillis = t.durationMillis + 60_000L,
                remainingMillis = t.remainingMillis + 60_000L
            )
        }
        _timers[idx] = updated
        store.saveTimers(_timers)
        player.tapHaptic(settings.vibrationEnabled)
        ensureEngineTick()
        syncService()
        notifyState()
    }

    fun resetTimer(id: String) {
        val idx = _timers.indexOfFirst { it.id == id }
        if (idx < 0) return
        cancelAlarm(id)
        stopAlarmIfMatches(id)
        val t = _timers[idx]
        _timers[idx] = t.copy(
            status = TimerStatus.IDLE,
            remainingMillis = t.durationMillis,
            endTimeWallMillis = 0L,
            finishedAtWallMillis = 0L
        )
        store.saveTimers(_timers)
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    fun deleteTimer(id: String) {
        cancelAlarm(id)
        stopAlarmIfMatches(id)
        _timers.removeAll { it.id == id }
        store.saveTimers(_timers)
        syncService()
        notifyState()
    }

    fun snoozeActiveAlert(extraMillis: Long = 60_000L) {
        val id = ringingTimerId
        player.stopAlarm()
        ringingLabel = null
        ringingTimerId = null
        if (id != null && _timers.any { it.id == id }) {
            addOneMinuteToTimer(id)
            if (extraMillis > 60_000L) {
                val idx = _timers.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val t = _timers[idx]
                    val newEnd = System.currentTimeMillis() + extraMillis
                    scheduleExactAlarm(t.id, t.label, newEnd, isInterval = false)
                    _timers[idx] = t.copy(endTimeWallMillis = newEnd, durationMillis = maxOf(t.durationMillis, extraMillis))
                    store.saveTimers(_timers)
                }
            }
        }
        notifyAlert()
        syncService()
        notifyState()
    }

    fun dismissActiveAlert() {
        val id = ringingTimerId
        player.stopAlarm()
        ringingLabel = null
        ringingTimerId = null
        if (id != null) {
            val idx = _timers.indexOfFirst { it.id == id }
            if (idx >= 0 && _timers[idx].status == TimerStatus.FINISHED) {
                val t = _timers[idx]
                _timers[idx] = t.copy(
                    status = TimerStatus.IDLE,
                    remainingMillis = t.durationMillis,
                    endTimeWallMillis = 0L,
                    finishedAtWallMillis = 0L
                )
                store.saveTimers(_timers)
            }
        }
        notifyAlert()
        syncService()
        notifyState()
    }

    fun pauseAllRunning() {
        val now = System.currentTimeMillis()
        var changed = false
        for (i in _timers.indices) {
            val t = _timers[i]
            if (t.status == TimerStatus.RUNNING) {
                cancelAlarm(t.id)
                _timers[i] = t.copy(
                    status = TimerStatus.PAUSED,
                    remainingMillis = (t.endTimeWallMillis - now).coerceAtLeast(0L),
                    endTimeWallMillis = 0L
                )
                changed = true
            }
        }
        if (changed) store.saveTimers(_timers)
        if (intervalState.status == TimerStatus.RUNNING) {
            cancelAlarm(INTERVAL_ALARM_ID)
            intervalState = intervalState.copy(
                status = TimerStatus.PAUSED,
                remainingMillis = (intervalState.endTimeWallMillis - now).coerceAtLeast(0L),
                endTimeWallMillis = 0L
            )
            store.saveIntervalState(intervalState)
            changed = true
        }
        if (changed) {
            syncService()
            notifyState()
        }
    }

    private fun stopAlarmIfMatches(id: String) {
        if (ringingTimerId == id) {
            player.stopAlarm()
            ringingTimerId = null
            ringingLabel = null
            notifyAlert()
        }
    }

    // ---- Presets ----

    fun addPreset(label: String, durationMillis: Long) {
        if (durationMillis < 1_000L) return
        _presets.add(
            TimerPreset(
                id = UUID.randomUUID().toString(),
                label = label.ifBlank { "Preset" },
                durationMillis = durationMillis
            )
        )
        store.savePresets(_presets)
        notifyState()
    }

    fun deletePreset(id: String) {
        _presets.removeAll { it.id == id }
        store.savePresets(_presets)
        notifyState()
    }

    // ---- Intervals ----

    fun getRoutineById(id: String): IntervalRoutine? = allRoutines.firstOrNull { it.id == id }

    fun getCurrentRoutine(): IntervalRoutine =
        getRoutineById(intervalState.routineId) ?: BuiltInDefaults.defaultRoutines().first()

    fun getCurrentSteps(): List<IntervalStep> = getCurrentRoutine().buildSteps()

    fun selectRoutine(routineId: String) {
        val routine = getRoutineById(routineId) ?: return
        cancelAlarm(INTERVAL_ALARM_ID)
        val firstStep = routine.buildSteps().firstOrNull()
        intervalState = IntervalState(
            routineId = routine.id,
            stepIndex = 0,
            status = TimerStatus.IDLE,
            remainingMillis = firstStep?.durationMillis ?: 0L
        )
        store.saveIntervalState(intervalState)
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    fun saveCustomRoutine(routine: IntervalRoutine) {
        val existing = _customRoutines.indexOfFirst { it.id == routine.id }
        if (existing >= 0) {
            _customRoutines[existing] = routine
        } else {
            _customRoutines.add(routine)
        }
        store.saveCustomRoutines(_customRoutines)
        selectRoutine(routine.id)
    }

    fun deleteCustomRoutine(id: String) {
        _customRoutines.removeAll { it.id == id }
        store.saveCustomRoutines(_customRoutines)
        if (intervalState.routineId == id) {
            selectRoutine(BuiltInDefaults.defaultRoutines().first().id)
        } else {
            notifyState()
        }
    }

    fun toggleInterval() {
        val steps = getCurrentSteps()
        if (steps.isEmpty()) return
        val now = System.currentTimeMillis()
        when (intervalState.status) {
            TimerStatus.RUNNING -> {
                cancelAlarm(INTERVAL_ALARM_ID)
                intervalState = intervalState.copy(
                    status = TimerStatus.PAUSED,
                    remainingMillis = (intervalState.endTimeWallMillis - now).coerceAtLeast(0L),
                    endTimeWallMillis = 0L
                )
            }
            TimerStatus.IDLE, TimerStatus.PAUSED -> {
                val rem = if (intervalState.remainingMillis > 0L) intervalState.remainingMillis else steps[intervalState.stepIndex].durationMillis
                val end = now + rem
                intervalState = intervalState.copy(
                    status = TimerStatus.RUNNING,
                    remainingMillis = rem,
                    endTimeWallMillis = end,
                    lastCountdownBeepSecond = -1
                )
                scheduleExactAlarm(INTERVAL_ALARM_ID, "${getCurrentRoutine().name}: ${steps[intervalState.stepIndex].name}", end, isInterval = true)
            }
            TimerStatus.FINISHED -> {
                val first = steps.first()
                val end = now + first.durationMillis
                intervalState = IntervalState(
                    routineId = intervalState.routineId,
                    stepIndex = 0,
                    status = TimerStatus.RUNNING,
                    remainingMillis = first.durationMillis,
                    endTimeWallMillis = end
                )
                scheduleExactAlarm(INTERVAL_ALARM_ID, "${getCurrentRoutine().name}: ${first.name}", end, isInterval = true)
            }
        }
        store.saveIntervalState(intervalState)
        player.tapHaptic(settings.vibrationEnabled)
        ensureEngineTick()
        syncService()
        notifyState()
    }

    fun skipIntervalStep(delta: Int) {
        val steps = getCurrentSteps()
        if (steps.isEmpty()) return
        val newIndex = (intervalState.stepIndex + delta).coerceIn(0, steps.lastIndex)
        val step = steps[newIndex]
        val now = System.currentTimeMillis()
        val running = intervalState.status == TimerStatus.RUNNING
        val end = if (running) now + step.durationMillis else 0L
        intervalState = intervalState.copy(
            stepIndex = newIndex,
            remainingMillis = step.durationMillis,
            endTimeWallMillis = end,
            status = if (running) TimerStatus.RUNNING else TimerStatus.IDLE,
            lastCountdownBeepSecond = -1
        )
        if (running) {
            scheduleExactAlarm(INTERVAL_ALARM_ID, "${getCurrentRoutine().name}: ${step.name}", end, isInterval = true)
        } else {
            cancelAlarm(INTERVAL_ALARM_ID)
        }
        store.saveIntervalState(intervalState)
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    fun resetInterval() {
        cancelAlarm(INTERVAL_ALARM_ID)
        val first = getCurrentSteps().firstOrNull()
        intervalState = IntervalState(
            routineId = intervalState.routineId,
            stepIndex = 0,
            status = TimerStatus.IDLE,
            remainingMillis = first?.durationMillis ?: 0L
        )
        store.saveIntervalState(intervalState)
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    // ---- Stopwatch ----

    fun currentStopwatchMillis(): Long {
        return if (stopwatchRunning) {
            stopwatchAccumulatedMs + (SystemClock.elapsedRealtime() - stopwatchStartElapsed).coerceAtLeast(0L)
        } else {
            stopwatchAccumulatedMs
        }
    }

    fun toggleStopwatch() {
        if (stopwatchRunning) {
            stopwatchAccumulatedMs = currentStopwatchMillis()
            stopwatchRunning = false
        } else {
            stopwatchStartElapsed = SystemClock.elapsedRealtime()
            stopwatchRunning = true
        }
        persistStopwatch()
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    fun recordLap() {
        val total = currentStopwatchMillis()
        if (total <= 0L) return
        val prevSplit = _laps.firstOrNull()?.splitMillis ?: 0L
        val record = LapRecord(
            index = _laps.size + 1,
            splitMillis = total,
            lapMillis = (total - prevSplit).coerceAtLeast(0L)
        )
        _laps.add(0, record)
        persistStopwatch()
        player.lapHaptic(settings.vibrationEnabled)
        notifyState()
    }

    fun resetStopwatch(saveToHistory: Boolean = false) {
        val total = currentStopwatchMillis()
        if (saveToHistory && total >= 3_000L) {
            recordHistory("Stopwatch (${_laps.size} laps)", HistoryCategory.STOPWATCH, total)
        }
        stopwatchRunning = false
        stopwatchAccumulatedMs = 0L
        stopwatchStartElapsed = 0L
        _laps.clear()
        persistStopwatch()
        player.tapHaptic(settings.vibrationEnabled)
        syncService()
        notifyState()
    }

    private fun persistStopwatch() {
        store.saveStopwatchState(
            StopwatchPersistedState(
                running = stopwatchRunning,
                accumulatedMillis = stopwatchAccumulatedMs,
                startElapsedRealtime = stopwatchStartElapsed,
                laps = _laps.toList()
            )
        )
    }

    // ---- History ----

    private fun recordHistory(label: String, category: HistoryCategory, durationMillis: Long) {
        _history.add(
            0,
            HistoryEntry(
                id = UUID.randomUUID().toString(),
                label = label,
                category = category,
                durationMillis = durationMillis,
                completedAtWallMillis = System.currentTimeMillis()
            )
        )
        store.saveHistory(_history)
    }

    fun clearHistory() {
        _history.clear()
        store.saveHistory(_history)
        notifyState()
    }

    // ---- Alarm / Expiration handling ----

    fun onAlarmFired(alarmId: String, isInterval: Boolean) {
        checkExpirationsAndCues()
        if (isInterval && intervalState.status == TimerStatus.RUNNING) {
            // Re-sync in case clock shifted slightly
            notifyState()
        } else if (!isInterval) {
            val t = _timers.firstOrNull { it.id == alarmId }
            if (t != null && t.status == TimerStatus.RUNNING && t.endTimeWallMillis <= System.currentTimeMillis() + 500L) {
                finishTimer(t.id, System.currentTimeMillis())
            }
        }
        syncService()
        notifyState()
    }

    private fun checkExpirationsAndCues(): Boolean {
        val now = System.currentTimeMillis()
        var changed = false

        // 1. Check multi-timers
        val toFinish = _timers.filter { it.status == TimerStatus.RUNNING && it.endTimeWallMillis <= now }
        for (t in toFinish) {
            finishTimer(t.id, now)
            changed = true
        }

        // 2. Check active interval
        if (intervalState.status == TimerStatus.RUNNING) {
            val rem = intervalState.endTimeWallMillis - now
            if (rem <= 0L) {
                advanceIntervalOnComplete(now)
                changed = true
            } else if (settings.countdownBeeps && rem <= 3_150L) {
                val sec = ((rem + 999L) / 1000L).toInt()
                if (sec in 1..3 && sec != intervalState.lastCountdownBeepSecond) {
                    intervalState = intervalState.copy(lastCountdownBeepSecond = sec)
                    player.playCountdownBeep(settings.soundEnabled, settings.vibrationEnabled)
                }
            }
        }

        return changed
    }

    private fun finishTimer(id: String, now: Long) {
        val idx = _timers.indexOfFirst { it.id == id }
        if (idx < 0) return
        val t = _timers[idx]
        if (t.status == TimerStatus.FINISHED) return
        _timers[idx] = t.copy(
            status = TimerStatus.FINISHED,
            remainingMillis = 0L,
            finishedAtWallMillis = now
        )
        store.saveTimers(_timers)
        recordHistory(t.label, HistoryCategory.TIMER, t.durationMillis)
        ringingTimerId = t.id
        ringingLabel = t.label
        player.startAlarm(
            soundEnabled = settings.soundEnabled && t.soundEnabled,
            vibrateEnabled = settings.vibrationEnabled && t.vibrateEnabled
        )
        TimerService.showAlarmNotification(appContext, t.label, t.id)
        notifyAlert()
    }

    private fun advanceIntervalOnComplete(now: Long) {
        val routine = getCurrentRoutine()
        val steps = routine.buildSteps()
        val nextIndex = intervalState.stepIndex + 1
        if (nextIndex < steps.size) {
            val next = steps[nextIndex]
            val end = now + next.durationMillis
            intervalState = intervalState.copy(
                stepIndex = nextIndex,
                status = TimerStatus.RUNNING,
                remainingMillis = next.durationMillis,
                endTimeWallMillis = end,
                lastCountdownBeepSecond = -1
            )
            store.saveIntervalState(intervalState)
            scheduleExactAlarm(INTERVAL_ALARM_ID, "${routine.name}: ${next.name}", end, isInterval = true)
            player.playPhaseTransition(
                soundEnabled = settings.soundEnabled,
                vibrateEnabled = settings.vibrationEnabled,
                isRest = next.kind == PhaseKind.REST || next.kind == PhaseKind.COOLDOWN
            )
            ensureEngineTick()
        } else {
            cancelAlarm(INTERVAL_ALARM_ID)
            intervalState = intervalState.copy(
                status = TimerStatus.FINISHED,
                remainingMillis = 0L,
                endTimeWallMillis = 0L,
                lastCountdownBeepSecond = -1
            )
            store.saveIntervalState(intervalState)
            recordHistory(routine.name, HistoryCategory.INTERVAL, routine.totalDurationMillis())
            ringingTimerId = null
            ringingLabel = "${routine.name} Complete!"
            player.startAlarm(settings.soundEnabled, settings.vibrationEnabled)
            TimerService.showAlarmNotification(appContext, "${routine.name} Complete!", null)
            notifyAlert()
        }
    }

    // ---- AlarmManager scheduling ----

    private fun scheduleExactAlarm(id: String, label: String, triggerWallMillis: Long, isInterval: Boolean) {
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmPendingIntent(id, label, isInterval)
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else true

            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerWallMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerWallMillis, pi)
            }
        }
    }

    private fun cancelAlarm(id: String) {
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmPendingIntent(id, "", false)
        runCatching { am.cancel(pi) }
    }

    private fun alarmPendingIntent(id: String, label: String, isInterval: Boolean): PendingIntent {
        val intent = Intent(appContext, TimerAlarmReceiver::class.java).apply {
            action = "com.smolkat.tickflow.ALARM.$id"
            putExtra(TimerAlarmReceiver.EXTRA_ALARM_ID, id)
            putExtra(TimerAlarmReceiver.EXTRA_LABEL, label)
            putExtra(TimerAlarmReceiver.EXTRA_IS_INTERVAL, isInterval)
        }
        return PendingIntent.getBroadcast(
            appContext,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun syncService() {
        TimerService.sync(appContext)
    }

    const val INTERVAL_ALARM_ID = "__interval__"
}
