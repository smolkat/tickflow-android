package com.smolkat.tickflow.core

import java.util.Locale

/**
 * Pure Kotlin formatting utilities (JVM-testable, zero Android dependencies).
 */
object TimeFormatter {

    fun formatCountdown(millis: Long): String {
        val abs = if (millis < 0) -millis else millis
        val totalSeconds = if (millis > 0) (abs + 999L) / 1000L else abs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val prefix = if (millis < 0 && totalSeconds > 0L) "+" else ""
        return if (hours > 0L) {
            String.format(Locale.US, "%s%d:%02d:%02d", prefix, hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%s%02d:%02d", prefix, minutes, seconds)
        }
    }

    fun formatDurationCompact(millis: Long): String {
        val totalSeconds = (if (millis < 0) 0L else millis) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    fun formatStopwatch(millis: Long): String {
        val safe = if (millis < 0) 0L else millis
        val totalSeconds = safe / 1000L
        val centiseconds = (safe % 1000L) / 10L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds)
        } else {
            String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centiseconds)
        }
    }

    fun formatStopwatchMain(millis: Long): String {
        val safe = if (millis < 0) 0L else millis
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCentiseconds(millis: Long): String {
        val safe = if (millis < 0) 0L else millis
        val cs = (safe % 1000L) / 10L
        return String.format(Locale.US, ".%02d", cs)
    }

    fun formatHumanTotal(millis: Long): String {
        val totalMinutes = (if (millis < 0) 0L else millis) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            totalMinutes > 0L -> "${minutes}m"
            else -> "${(millis.coerceAtLeast(0L) / 1000L)}s"
        }
    }

    /**
     * Parses a keypad digit buffer like "130" -> 1m 30s (90_000 ms), "10500" -> 1h 05m 00s.
     */
    fun digitsToMillis(digits: String): Long {
        val clean = digits.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
        val h = clean.substring(0, 2).toLong()
        val m = clean.substring(2, 4).toLong()
        val s = clean.substring(4, 6).toLong()
        return (h * 3600L + m * 60L + s) * 1000L
    }

    fun formatDigitsDisplay(digits: String): Triple<String, String, String> {
        val clean = digits.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
        return Triple(clean.substring(0, 2), clean.substring(2, 4), clean.substring(4, 6))
    }
}
