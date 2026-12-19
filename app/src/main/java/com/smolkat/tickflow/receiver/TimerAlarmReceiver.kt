package com.smolkat.tickflow.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smolkat.tickflow.data.TimerEngine

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerEngine.init(context)
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID) ?: return
        val isInterval = intent.getBooleanExtra(EXTRA_IS_INTERVAL, false)
        TimerEngine.onAlarmFired(alarmId, isInterval)
    }

    companion object {
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_LABEL = "label"
        const val EXTRA_IS_INTERVAL = "is_interval"
    }
}
