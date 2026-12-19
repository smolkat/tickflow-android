package com.smolkat.tickflow.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.smolkat.tickflow.MainActivity
import com.smolkat.tickflow.R
import com.smolkat.tickflow.core.TimerStatus
import com.smolkat.tickflow.data.TimerEngine
import com.smolkat.tickflow.receiver.TimerActionReceiver

class TimerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TimerEngine.init(this)
        ensureChannels(this)

        if (!TimerEngine.hasAnyActiveWork()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildRunningNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID_RUNNING, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID_RUNNING, notif)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_RUNNING = "tickflow_running"
        const val CHANNEL_ALARM = "tickflow_alarm"
        const val NOTIF_ID_RUNNING = 1001
        const val NOTIF_ID_ALARM = 1002

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_RUNNING) == null) {
                val running = NotificationChannel(
                    CHANNEL_RUNNING,
                    context.getString(R.string.notif_channel_running),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_running_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(running)
            }
            if (nm.getNotificationChannel(CHANNEL_ALARM) == null) {
                val alarm = NotificationChannel(
                    CHANNEL_ALARM,
                    context.getString(R.string.notif_channel_alarm),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_alarm_desc)
                    enableVibration(true)
                    setSound(null, null) // Sound managed directly by SoundHapticPlayer (USAGE_ALARM loop)
                }
                nm.createNotificationChannel(alarm)
            }
        }

        fun sync(context: Context) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (TimerEngine.ringingLabel == null) {
                nm?.cancel(NOTIF_ID_ALARM)
            }
            if (TimerEngine.hasAnyActiveWork()) {
                val intent = Intent(context, TimerService::class.java)
                runCatching {
                    context.startForegroundService(intent)
                }.onFailure {
                    nm?.notify(NOTIF_ID_RUNNING, buildRunningNotification(context))
                }
            } else {
                runCatching {
                    context.stopService(Intent(context, TimerService::class.java))
                }
                nm?.cancel(NOTIF_ID_RUNNING)
            }
        }

        fun showAlarmNotification(context: Context, label: String, timerId: String?) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                200,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dismissPi = PendingIntent.getBroadcast(
                context,
                201,
                Intent(context, TimerActionReceiver::class.java).setAction(TimerActionReceiver.ACTION_DISMISS_ALERT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = Notification.Builder(context, CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle(label)
                .setContentText("Timer finished — tap to open TickFlow")
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(openPi)
                .setFullScreenIntent(openPi, true)
                .addAction(Notification.Action.Builder(null, "Dismiss", dismissPi).build())

            if (timerId != null) {
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    202,
                    Intent(context, TimerActionReceiver::class.java).setAction(TimerActionReceiver.ACTION_SNOOZE_1M),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(Notification.Action.Builder(null, "+1 min", snoozePi).build())
            }

            runCatching { nm.notify(NOTIF_ID_ALARM, builder.build()) }
        }

        private fun buildRunningNotification(context: Context): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                100,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val runningTimers = TimerEngine.timers.filter { it.status == TimerStatus.RUNNING }
            val intervalRunning = TimerEngine.intervalState.status == TimerStatus.RUNNING
            val swRunning = TimerEngine.stopwatchRunning

            val title: String
            val text: String
            var whenMs = System.currentTimeMillis()
            var useChrono = false
            var countDown = false

            when {
                runningTimers.isNotEmpty() -> {
                    val soonest = runningTimers.minByOrNull { it.endTimeWallMillis }!!
                    title = if (runningTimers.size == 1) soonest.label else "${runningTimers.size} timers running"
                    text = if (runningTimers.size == 1) "Countdown active" else "Next: ${soonest.label}"
                    whenMs = soonest.endTimeWallMillis
                    useChrono = true
                    countDown = true
                }
                intervalRunning -> {
                    val routine = TimerEngine.getCurrentRoutine()
                    val step = TimerEngine.getCurrentSteps().getOrNull(TimerEngine.intervalState.stepIndex)
                    title = routine.name
                    text = step?.let { "${it.name} • Round ${it.roundIndex}/${it.totalRounds}" } ?: "Interval active"
                    whenMs = TimerEngine.intervalState.endTimeWallMillis
                    useChrono = true
                    countDown = true
                }
                swRunning -> {
                    title = "Stopwatch"
                    text = "${TimerEngine.laps.size} lap(s) recorded"
                    whenMs = System.currentTimeMillis() - TimerEngine.currentStopwatchMillis()
                    useChrono = true
                    countDown = false
                }
                else -> {
                    title = "TickFlow"
                    text = TimerEngine.ringingLabel ?: "Timer alert active"
                    whenMs = System.currentTimeMillis()
                }
            }

            val builder = Notification.Builder(context, CHANNEL_RUNNING)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .setWhen(whenMs)

            if (useChrono) {
                builder.setUsesChronometer(true)
                builder.setChronometerCountDown(countDown)
            }

            if (runningTimers.isNotEmpty() || intervalRunning) {
                val pausePi = PendingIntent.getBroadcast(
                    context,
                    101,
                    Intent(context, TimerActionReceiver::class.java).setAction(TimerActionReceiver.ACTION_PAUSE_ALL),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(Notification.Action.Builder(null, "Pause", pausePi).build())
            } else if (swRunning) {
                val lapPi = PendingIntent.getBroadcast(
                    context,
                    102,
                    Intent(context, TimerActionReceiver::class.java).setAction(TimerActionReceiver.ACTION_LAP_STOPWATCH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val pauseSwPi = PendingIntent.getBroadcast(
                    context,
                    103,
                    Intent(context, TimerActionReceiver::class.java).setAction(TimerActionReceiver.ACTION_TOGGLE_STOPWATCH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(Notification.Action.Builder(null, "Lap", lapPi).build())
                builder.addAction(Notification.Action.Builder(null, "Pause", pauseSwPi).build())
            }

            // Avoid lint warning about SystemClock
            @Suppress("UNUSED_VARIABLE")
            val ignored = SystemClock.elapsedRealtime()

            return builder.build()
        }
    }
}
