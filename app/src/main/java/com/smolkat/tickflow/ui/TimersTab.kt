package com.smolkat.tickflow.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.tickflow.R
import com.smolkat.tickflow.core.TimeFormatter
import com.smolkat.tickflow.core.TimerItem
import com.smolkat.tickflow.core.TimerStatus
import com.smolkat.tickflow.data.TimerEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TimersTab(
    private val context: Context,
    private val onRequestNotificationPermission: () -> Unit
) {
    private var palette: Palette = UiTheme.resolve(context, TimerEngine.settings)
    private val root = FrameLayout(context)
    private val contentCol = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
        addView(contentCol)
    }

    private val endTimeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val timerRefs = mutableMapOf<String, TimerCardRef>()
    private var lastSignature: String = ""

    private data class TimerCardRef(
        val timeText: TextView,
        val subText: TextView,
        val ring: MiniRingView
    )

    init {
        root.addView(scrollView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    fun view(): View = root

    fun applyTheme(p: Palette) {
        palette = p
        lastSignature = ""
        rebuild()
    }

    fun onStateChanged() {
        val sig = buildSignature()
        if (sig != lastSignature) {
            lastSignature = sig
            rebuild()
        } else {
            tick()
        }
    }

    fun tick() {
        val now = System.currentTimeMillis()
        for (t in TimerEngine.timers) {
            val ref = timerRefs[t.id] ?: continue
            val rem = t.computeRemainingMillis(now)
            ref.timeText.text = TimeFormatter.formatCountdown(rem)
            ref.timeText.setTextColor(if (t.status == TimerStatus.FINISHED) palette.danger else palette.textPrimary)
            ref.ring.progress = if (t.status == TimerStatus.FINISHED) 1f else t.progressFraction(now)
            ref.ring.ringColor = when (t.status) {
                TimerStatus.FINISHED -> palette.danger
                TimerStatus.RUNNING -> palette.accent
                TimerStatus.PAUSED -> palette.warning
                TimerStatus.IDLE -> palette.textMuted
            }
            ref.subText.text = statusLine(t, now)
        }
    }

    private fun buildSignature(): String {
        val timersSig = TimerEngine.timers.joinToString("|") { "${it.id}:${it.status}:${it.durationMillis}:${it.label}" }
        val presetsSig = TimerEngine.presets.joinToString("|") { "${it.id}:${it.durationMillis}:${it.label}" }
        return "$timersSig##$presetsSig##${palette.accent}##${palette.bg}"
    }

    private fun statusLine(t: TimerItem, now: Long): String {
        return when (t.status) {
            TimerStatus.RUNNING -> "Ends at ${endTimeFmt.format(Date(t.endTimeWallMillis))} • ${TimeFormatter.formatDurationCompact(t.durationMillis)}"
            TimerStatus.PAUSED -> "Paused • ${TimeFormatter.formatDurationCompact(t.durationMillis)}"
            TimerStatus.FINISHED -> "Time's up! (${TimeFormatter.formatDurationCompact(t.durationMillis)})"
            TimerStatus.IDLE -> "Ready • ${TimeFormatter.formatDurationCompact(t.durationMillis)}"
        }
    }

    private fun rebuild() {
        val p = palette
        timerRefs.clear()
        contentCol.removeAllViews()
        val pad = UiTheme.dp(context, 18)
        contentCol.setPadding(pad, UiTheme.dp(context, 12), pad, UiTheme.dp(context, 110))

        // Header row
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 16) }
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Timers", 28f, p.textPrimary, bold = true))
        val runningCount = TimerEngine.timers.count { it.status == TimerStatus.RUNNING }
        val subtitle = if (runningCount > 0) "$runningCount running right now" else "Multi-timer & quick presets"
        titleCol.addView(UiTheme.label(context, subtitle, 13f, p.textSecondary))
        header.addView(titleCol)

        header.addView(
            UiTheme.pillButton(
                context = context,
                text = "New",
                bgColor = p.accent,
                fgColor = p.onAccent,
                iconRes = R.drawable.ic_plus,
                hPadDp = 16,
                vPadDp = 10
            ) { showNewTimerDialog() }
        )
        contentCol.addView(header)

        // Hero dial when there's a primary active or paused timer
        val timers = TimerEngine.timers
        if (timers.isNotEmpty()) {
            val activeLabel = UiTheme.label(context, "ACTIVE TIMERS", 11.5f, p.textMuted, bold = true).apply {
                letterSpacing = 0.1f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 10) }
            }
            contentCol.addView(activeLabel)

            val now = System.currentTimeMillis()
            for (item in timers) {
                contentCol.addView(buildTimerCard(item, now))
            }
        } else {
            // Empty hero card
            val emptyCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(UiTheme.dp(context, 24), UiTheme.dp(context, 34), UiTheme.dp(context, 24), UiTheme.dp(context, 34))
                background = UiTheme.roundedBg(context, p.surface, 24f, p.border, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 22) }
            }
            emptyCard.addView(UiTheme.label(context, "No timers running", 18f, p.textPrimary, bold = true))
            emptyCard.addView(UiTheme.label(context, "Tap a quick preset below or create a custom countdown.", 13.5f, p.textSecondary).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = UiTheme.dp(context, 6); bottomMargin = UiTheme.dp(context, 18) }
            })
            emptyCard.addView(
                UiTheme.pillButton(context, "Create Timer", p.accentSoft, p.accent, R.drawable.ic_plus, p.accent, 1f) {
                    showNewTimerDialog()
                }
            )
            contentCol.addView(emptyCard)
        }

        // Quick Presets section
        val presetsHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(context, 10)
                bottomMargin = UiTheme.dp(context, 10)
            }
        }
        presetsHeader.addView(UiTheme.label(context, "QUICK PRESETS", 11.5f, p.textMuted, bold = true).apply {
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        presetsHeader.addView(UiTheme.label(context, "Long-press to remove", 11f, p.textMuted))
        contentCol.addView(presetsHeader)

        // 2-column preset grid
        val presets = TimerEngine.presets
        var i = 0
        while (i < presets.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 10) }
            }
            val first = presets[i]
            row.addView(buildPresetTile(first).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(context, 5)
                }
            })
            if (i + 1 < presets.size) {
                val second = presets[i + 1]
                row.addView(buildPresetTile(second).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = UiTheme.dp(context, 5)
                    }
                })
            } else {
                row.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = UiTheme.dp(context, 5) }
                })
            }
            contentCol.addView(row)
            i += 2
        }
    }

    private fun buildTimerCard(item: TimerItem, now: Long): View {
        val p = palette
        val rem = item.computeRemainingMillis(now)
        val finished = item.status == TimerStatus.FINISHED

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(context, 18), UiTheme.dp(context, 16), UiTheme.dp(context, 18), UiTheme.dp(context, 14))
            background = UiTheme.roundedBg(
                context,
                if (finished) p.dangerSoft else p.surface,
                22f,
                if (finished) p.danger else if (item.status == TimerStatus.RUNNING) UiTheme.withAlpha(p.accent, 110) else p.border,
                if (finished || item.status == TimerStatus.RUNNING) 1.5f else 1f
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 12) }
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val ring = MiniRingView(context).apply {
            progress = if (finished) 1f else item.progressFraction(now)
            trackColor = p.surfaceAlt
            ringColor = when (item.status) {
                TimerStatus.FINISHED -> p.danger
                TimerStatus.RUNNING -> p.accent
                TimerStatus.PAUSED -> p.warning
                TimerStatus.IDLE -> p.textMuted
            }
            val sz = UiTheme.dp(context, 56)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = UiTheme.dp(context, 14) }
        }
        topRow.addView(ring)

        val infoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(UiTheme.label(context, item.label, 15.5f, p.textPrimary, bold = true))
        val timeTv = UiTheme.label(
            context,
            TimeFormatter.formatCountdown(rem),
            32f,
            if (finished) p.danger else p.textPrimary,
            bold = true,
            tabular = true
        )
        infoCol.addView(timeTv)
        val subTv = UiTheme.label(context, statusLine(item, now), 12f, p.textSecondary)
        infoCol.addView(subTv)
        topRow.addView(infoCol)

        topRow.addView(
            UiTheme.iconCircleButton(
                context,
                R.drawable.ic_trash,
                38,
                18,
                p.surfaceAlt,
                p.textSecondary,
                "Delete timer"
            ) { TimerEngine.deleteTimer(item.id) }
        )
        card.addView(topRow)

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiTheme.dp(context, 12) }
        }

        val primaryLabel = when (item.status) {
            TimerStatus.RUNNING -> "Pause"
            TimerStatus.PAUSED -> "Resume"
            TimerStatus.FINISHED -> "Stop"
            TimerStatus.IDLE -> "Start"
        }
        val primaryIcon = when (item.status) {
            TimerStatus.RUNNING -> R.drawable.ic_pause
            TimerStatus.FINISHED -> R.drawable.ic_check
            else -> R.drawable.ic_play
        }
        actions.addView(
            UiTheme.pillButton(
                context,
                primaryLabel,
                if (finished) p.danger else p.accent,
                if (finished) 0xFFFFFFFF.toInt() else p.onAccent,
                primaryIcon,
                hPadDp = 16,
                vPadDp = 9
            ) { TimerEngine.toggleTimer(item.id) }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(context, 8)
                }
            }
        )
        actions.addView(
            UiTheme.pillButton(context, "+1m", p.surfaceAlt, p.textPrimary, hPadDp = 14, vPadDp = 9) {
                TimerEngine.addOneMinuteToTimer(item.id)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = UiTheme.dp(context, 8) }
            }
        )
        actions.addView(
            UiTheme.iconCircleButton(
                context,
                R.drawable.ic_reset,
                40,
                19,
                p.surfaceAlt,
                p.textSecondary,
                "Reset timer"
            ) { TimerEngine.resetTimer(item.id) }
        )

        card.addView(actions)
        timerRefs[item.id] = TimerCardRef(timeTv, subTv, ring)
        return card
    }

    private fun buildPresetTile(preset: com.smolkat.tickflow.core.TimerPreset): View {
        val p = palette
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 14), UiTheme.dp(context, 14), UiTheme.dp(context, 14))
            background = UiTheme.rippleBg(context, p.surface, 18f, p.border, 1f, p.accentSoft)
            isClickable = true
            isFocusable = true
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(UiTheme.label(context, preset.label, 14.5f, p.textPrimary, bold = true))
            textCol.addView(UiTheme.label(context, TimeFormatter.formatDurationCompact(preset.durationMillis), 12.5f, p.accent, bold = true, tabular = true))
            addView(textCol)
            addView(UiTheme.iconCircleButton(context, R.drawable.ic_play, 32, 16, p.accentSoft, p.accent, "Start preset") {
                onRequestNotificationPermission()
                TimerEngine.createAndStartTimer(preset.label, preset.durationMillis, startImmediately = true)
            })
            UiTheme.attachPressScale(this)
            setOnClickListener {
                onRequestNotificationPermission()
                TimerEngine.createAndStartTimer(preset.label, preset.durationMillis, startImmediately = true)
            }
            setOnLongClickListener {
                AlertDialog.Builder(context)
                    .setTitle("Remove preset?")
                    .setMessage("Remove \"${preset.label}\" from your quick presets?")
                    .setPositiveButton("Remove") { _, _ -> TimerEngine.deletePreset(preset.id) }
                    .setNegativeButton("Cancel", null)
                    .show()
                true
            }
        }
    }

    fun showNewTimerDialog() {
        val p = palette
        var digits = ""

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(UiTheme.dp(context, 20), UiTheme.dp(context, 20), UiTheme.dp(context, 20), UiTheme.dp(context, 12))
            setBackgroundColor(p.surface)
        }

        val headerTv = UiTheme.label(context, "New Countdown Timer", 19f, p.textPrimary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 10) }
        }
        container.addView(headerTv)

        val labelInput = EditText(context).apply {
            hint = "Label (e.g. Tea, Laundry, Focus)"
            setHintTextColor(p.textMuted)
            setTextColor(p.textPrimary)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(UiTheme.dp(context, 14), UiTheme.dp(context, 10), UiTheme.dp(context, 14), UiTheme.dp(context, 10))
            background = UiTheme.roundedBg(context, p.surfaceAlt, 14f, p.border, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 14) }
        }
        container.addView(labelInput)

        val displayTv = UiTheme.label(context, "00h 00m 00s", 34f, p.accent, bold = true, tabular = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, UiTheme.dp(context, 8), 0, UiTheme.dp(context, 12))
        }
        container.addView(displayTv)

        fun refreshDisplay() {
            val (h, m, s) = TimeFormatter.formatDigitsDisplay(digits)
            displayTv.text = "${h}h ${m}m ${s}s"
        }

        // Quick-add chips
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 12) }
        }
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("+30s" to 30_000L, "+1m" to 60_000L, "+5m" to 300_000L, "+10m" to 600_000L, "+25m" to 1_500_000L).forEach { (txt, addMs) ->
            chipRow.addView(UiTheme.pillButton(context, txt, p.surfaceAlt, p.textPrimary, hPadDp = 12, vPadDp = 6) {
                val totalSec = ((TimeFormatter.digitsToMillis(digits) + addMs) / 1000L).coerceAtMost(99L * 3600L + 59L * 60L + 59L)
                val h = totalSec / 3600
                val m = (totalSec % 3600) / 60
                val s = totalSec % 60
                digits = String.format(Locale.US, "%02d%02d%02d", h, m, s)
                refreshDisplay()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = UiTheme.dp(context, 8) }
            })
        }
        chipScroll.addView(chipRow)
        container.addView(chipScroll)

        // Compact 3x4 numpad
        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("00", "0", "⌫")
        )
        for (rowKeys in keys) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 8) }
            }
            for (k in rowKeys) {
                val btn = TextView(context).apply {
                    text = k
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(if (k == "⌫") p.danger else p.textPrimary)
                    background = UiTheme.rippleBg(context, p.surfaceAlt, 14f, rippleColor = p.accentSoft)
                    setPadding(0, UiTheme.dp(context, 12), 0, UiTheme.dp(context, 12))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = UiTheme.dp(context, 4)
                        marginEnd = UiTheme.dp(context, 4)
                    }
                    isClickable = true
                    setOnClickListener {
                        digits = when (k) {
                            "⌫" -> digits.dropLast(1)
                            "00" -> (digits + "00").takeLast(6)
                            else -> (digits + k).takeLast(6)
                        }
                        refreshDisplay()
                    }
                }
                row.addView(btn)
            }
            container.addView(row)
        }

        val savePresetCheck = CheckBox(context).apply {
            text = "Also save as quick preset"
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiTheme.dp(context, 4) }
        }
        container.addView(savePresetCheck)

        val dialog = AlertDialog.Builder(context)
            .setView(container)
            .setPositiveButton("Start Timer") { _, _ ->
                val ms = TimeFormatter.digitsToMillis(digits).let { if (it <= 0L) 60_000L else it }
                val lbl = labelInput.text.toString().trim().ifEmpty { TimeFormatter.formatDurationCompact(ms) }
                if (savePresetCheck.isChecked) {
                    TimerEngine.addPreset(lbl, ms)
                }
                onRequestNotificationPermission()
                TimerEngine.createAndStartTimer(lbl, ms, startImmediately = true)
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.window?.setBackgroundDrawable(UiTheme.roundedBg(context, p.surface, 24f, p.border, 1f))
        dialog.show()
    }
}
