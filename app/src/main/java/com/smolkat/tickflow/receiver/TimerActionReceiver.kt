package com.smolkat.tickflow.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smolkat.tickflow.data.TimerEngine

class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerEngine.init(context)
        when (intent.action) {
            ACTION_DISMISS_ALERT -> TimerEngine.dismissActiveAlert()
            ACTION_SNOOZE_1M -> TimerEngine.snoozeActiveAlert(60_000L)
            ACTION_PAUSE_ALL -> TimerEngine.pauseAllRunning()
            ACTION_TOGGLE_STOPWATCH -> TimerEngine.toggleStopwatch()
            ACTION_LAP_STOPWATCH -> TimerEngine.recordLap()
        }
    }

    companion object {
        const val ACTION_DISMISS_ALERT = "com.smolkat.tickflow.ACTION_DISMISS_ALERT"
        const val ACTION_SNOOZE_1M = "com.smolkat.tickflow.ACTION_SNOOZE_1M"
        const val ACTION_PAUSE_ALL = "com.smolkat.tickflow.ACTION_PAUSE_ALL"
        const val ACTION_TOGGLE_STOPWATCH = "com.smolkat.tickflow.ACTION_TOGGLE_STOPWATCH"
        const val ACTION_LAP_STOPWATCH = "com.smolkat.tickflow.ACTION_LAP_STOPWATCH"
    }
}
