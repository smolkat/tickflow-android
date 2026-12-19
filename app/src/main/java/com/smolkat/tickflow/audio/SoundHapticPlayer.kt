package com.smolkat.tickflow.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class SoundHapticPlayer(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var activeRingtone: Ringtone? = null
    private var alarmStopRunnable: Runnable? = null
    private var isLoopingAlarm = false

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun tapHaptic(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val v = getVibrator() ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(18L, 80))
        }
    }

    fun lapHaptic(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val v = getVibrator() ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(32L, 140))
        }
    }

    fun playCountdownBeep(soundEnabled: Boolean, vibrateEnabled: Boolean) {
        if (vibrateEnabled) {
            runCatching {
                getVibrator()?.vibrate(VibrationEffect.createOneShot(35L, 120))
            }
        }
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP, 110)
        }
    }

    fun playPhaseTransition(soundEnabled: Boolean, vibrateEnabled: Boolean, isRest: Boolean) {
        if (vibrateEnabled) {
            runCatching {
                val pattern = if (isRest) longArrayOf(0, 90, 60, 90) else longArrayOf(0, 180)
                getVibrator()?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
        if (soundEnabled) {
            val tone = if (isRest) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP2
            playTone(tone, 240)
        }
    }

    fun startAlarm(soundEnabled: Boolean, vibrateEnabled: Boolean) {
        stopAlarm()
        isLoopingAlarm = true

        if (vibrateEnabled) {
            runCatching {
                val pattern = longArrayOf(0, 450, 250, 450, 650)
                getVibrator()?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        }

        if (soundEnabled) {
            val started = runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching false
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = true
                }
                ringtone.play()
                activeRingtone = ringtone
                true
            }.getOrDefault(false)

            if (!started) {
                playFallbackBurst()
            }
        }

        // Safety auto-stop after 90 seconds so an unattended phone doesn't drain battery.
        val stop = Runnable { stopAlarm() }
        alarmStopRunnable = stop
        handler.postDelayed(stop, 90_000L)
    }

    fun playTestChime(soundEnabled: Boolean, vibrateEnabled: Boolean) {
        if (vibrateEnabled) {
            runCatching {
                val pattern = longArrayOf(0, 140, 80, 140)
                getVibrator()?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
        if (soundEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP2, 300)
        }
    }

    fun stopAlarm() {
        isLoopingAlarm = false
        alarmStopRunnable?.let { handler.removeCallbacks(it) }
        alarmStopRunnable = null
        runCatching {
            activeRingtone?.stop()
        }
        activeRingtone = null
        runCatching {
            getVibrator()?.cancel()
        }
    }

    private fun playFallbackBurst() {
        if (!isLoopingAlarm) return
        playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400)
        handler.postDelayed({ playFallbackBurst() }, 900L)
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        Thread {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_ALARM, 85)
                tg.startTone(toneType, durationMs)
                Thread.sleep((durationMs + 80).toLong())
                tg.release()
            }
        }.start()
    }
}
