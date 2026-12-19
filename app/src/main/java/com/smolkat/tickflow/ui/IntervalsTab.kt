package com.smolkat.tickflow.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.smolkat.tickflow.R
import com.smolkat.tickflow.core.IntervalPhase
import com.smolkat.tickflow.core.IntervalRoutine
import com.smolkat.tickflow.core.PhaseKind
import com.smolkat.tickflow.core.TimeFormatter
import com.smolkat.tickflow.core.TimerStatus
import com.smolkat.tickflow.data.TimerEngine
import java.util.UUID

class IntervalsTab(
    private val context: Context,
    private val onRequestNotificationPermission: () -> Unit
) {
    private var palette: Palette = UiTheme.resolve(context, TimerEngine.settings)
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val contentCol = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private var dial: CircularTimerDial? = null
    private var nextStepTv: TextView? = null
    private var lastSig: String = ""

    init {
        scrollView.addView(contentCol)
    }

    fun view(): View = scrollView

    fun applyTheme(p: Palette) {
        palette = p
        lastSig = ""
        rebuild()
    }

    fun onStateChanged() {
        val st = TimerEngine.intervalState
        val sig = "${st.routineId}|${st.stepIndex}|${st.status}|${TimerEngine.allRoutines.size}|${palette.accent}|${palette.bg}"
        if (sig != lastSig) {
            lastSig = sig
            rebuild()
        } else {
            tick()
        }
    }

    fun tick() {
        val d = dial ?: return
        val state = TimerEngine.intervalState
        val steps = TimerEngine.getCurrentSteps()
        if (steps.isEmpty()) return
        val step = steps[state.stepIndex.coerceIn(0, steps.lastIndex)]
        val now = System.currentTimeMillis()
        val rem = when (state.status) {
            TimerStatus.RUNNING -> (state.endTimeWallMillis - now).coerceAtLeast(0L)
            TimerStatus.FINISHED -> 0L
            else -> if (state.remainingMillis > 0L) state.remainingMillis else step.durationMillis
        }
        val frac = if (step.durationMillis > 0L) (rem.toFloat() / step.durationMillis.toFloat()).coerceIn(0f, 1f) else 0f
        val phaseColor = step.kind.colorHex.toInt()
        d.progress = if (state.status == TimerStatus.FINISHED) 1f else frac
        d.arcStartColor = phaseColor
        d.arcEndColor = palette.accent
        d.badgeColor = phaseColor
        d.topLabel = if (state.status == TimerStatus.FINISHED) "DONE" else step.name
        d.primaryText = TimeFormatter.formatCountdown(rem)
        d.bottomLabel = if (state.status == TimerStatus.FINISHED) {
            "Workout complete!"
        } else if (step.roundIndex == 0) {
            "Warm Up • Step ${state.stepIndex + 1}/${steps.size}"
        } else {
            "Round ${step.roundIndex} / ${step.totalRounds} • Step ${state.stepIndex + 1}/${steps.size}"
        }
        d.showPulseRing = state.status == TimerStatus.FINISHED

        val next = steps.getOrNull(state.stepIndex + 1)
        nextStepTv?.text = when {
            state.status == TimerStatus.FINISHED -> "Tap Play to run again"
            next != null -> "Up next: ${next.name} • ${TimeFormatter.formatDurationCompact(next.durationMillis)}"
            else -> "Final interval!"
        }
    }

    private fun rebuild() {
        val p = palette
        contentCol.removeAllViews()
        val pad = UiTheme.dp(context, 18)
        contentCol.setPadding(pad, UiTheme.dp(context, 12), pad, UiTheme.dp(context, 110))

        val routine = TimerEngine.getCurrentRoutine()
        val steps = routine.buildSteps()
        val state = TimerEngine.intervalState
        val safeIdx = state.stepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 10) }
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Intervals", 28f, p.textPrimary, bold = true))
        titleCol.addView(UiTheme.label(context, "${routine.name} • ${TimeFormatter.formatDurationCompact(routine.totalDurationMillis())}", 13f, p.textSecondary))
        header.addView(titleCol)
        header.addView(
            UiTheme.pillButton(context, "Custom", p.surfaceAlt, p.textPrimary, R.drawable.ic_plus, p.border, 1f, 14, 9) {
                showCreateRoutineDialog()
            }
        )
        contentCol.addView(header)

        // Hero Dial
        val d = CircularTimerDial(context).apply {
            trackColor = p.surfaceAlt
            tickColor = p.border
            textPrimaryColor = p.textPrimary
            textSecondaryColor = p.textSecondary
            val sz = UiTheme.dp(context, 272)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                topMargin = UiTheme.dp(context, 6)
                bottomMargin = UiTheme.dp(context, 10)
            }
        }
        dial = d
        contentCol.addView(d)

        // Segmented timeline bar
        val segContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiTheme.dp(context, 10)
            ).apply { bottomMargin = UiTheme.dp(context, 10) }
        }
        val maxVisible = steps.take(36)
        for ((i, s) in maxVisible.withIndex()) {
            val weight = (s.durationMillis.toFloat() / 1000f).coerceAtLeast(1f)
            val color = when {
                i < safeIdx -> UiTheme.withAlpha(s.kind.colorHex.toInt(), 90)
                i == safeIdx -> s.kind.colorHex.toInt()
                else -> p.surfaceAlt
            }
            segContainer.addView(View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = UiTheme.dp(context, 5).toFloat()
                    setColor(color)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                    marginEnd = if (i < maxVisible.lastIndex) UiTheme.dp(context, 2) else 0
                }
            })
        }
        contentCol.addView(segContainer)

        // Next step pill
        val nextTv = UiTheme.label(context, "", 13f, p.textSecondary, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 7), UiTheme.dp(context, 16), UiTheme.dp(context, 7))
            background = UiTheme.roundedBg(context, p.surface, 999f, p.border, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 18) }
        }
        nextStepTv = nextTv
        contentCol.addView(nextTv)

        // Transport Controls
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 24) }
        }
        controls.addView(
            UiTheme.iconCircleButton(context, R.drawable.ic_reset, 48, 20, p.surfaceAlt, p.textSecondary, "Reset") {
                TimerEngine.resetInterval()
            }.apply { layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 48), UiTheme.dp(context, 48)).apply { marginEnd = UiTheme.dp(context, 12) } }
        )
        controls.addView(
            UiTheme.iconCircleButton(context, R.drawable.ic_skip_prev, 52, 22, p.surfaceAlt, p.textPrimary, "Previous") {
                TimerEngine.skipIntervalStep(-1)
            }.apply { layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 52), UiTheme.dp(context, 52)).apply { marginEnd = UiTheme.dp(context, 16) } }
        )
        val isRunning = state.status == TimerStatus.RUNNING
        controls.addView(
            UiTheme.iconCircleButton(
                context,
                if (isRunning) R.drawable.ic_pause else R.drawable.ic_play,
                72,
                32,
                p.accent,
                p.onAccent,
                if (isRunning) "Pause" else "Start"
            ) {
                onRequestNotificationPermission()
                TimerEngine.toggleInterval()
            }.apply { layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 72), UiTheme.dp(context, 72)).apply { marginEnd = UiTheme.dp(context, 16) } }
        )
        controls.addView(
            UiTheme.iconCircleButton(context, R.drawable.ic_skip_next, 52, 22, p.surfaceAlt, p.textPrimary, "Next") {
                TimerEngine.skipIntervalStep(1)
            }
        )
        contentCol.addView(controls)

        // Routines Picker
        contentCol.addView(UiTheme.label(context, "ROUTINES", 11.5f, p.textMuted, bold = true).apply {
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 10) }
        })

        val hs = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (r in TimerEngine.allRoutines) {
            val selected = r.id == routine.id
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 14), UiTheme.dp(context, 16), UiTheme.dp(context, 14))
                background = UiTheme.rippleBg(
                    context,
                    if (selected) p.accentSoft else p.surface,
                    18f,
                    if (selected) p.accent else p.border,
                    if (selected) 1.5f else 1f,
                    p.accentSoft
                )
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 164), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiTheme.dp(context, 10)
                }
                isClickable = true
                UiTheme.attachPressScale(this)
                addView(UiTheme.label(context, r.name, 14.5f, if (selected) p.accent else p.textPrimary, bold = true))
                addView(UiTheme.label(context, "${r.rounds} rounds • ${TimeFormatter.formatDurationCompact(r.totalDurationMillis())}", 12f, p.textSecondary).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = UiTheme.dp(context, 4) }
                })
                if (!r.builtIn) {
                    addView(UiTheme.label(context, "Custom • hold to delete", 10.5f, p.textMuted).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = UiTheme.dp(context, 4) }
                    })
                }
                setOnClickListener { TimerEngine.selectRoutine(r.id) }
                if (!r.builtIn) {
                    setOnLongClickListener {
                        AlertDialog.Builder(context)
                            .setTitle("Delete routine?")
                            .setMessage("Delete \"${r.name}\"?")
                            .setPositiveButton("Delete") { _, _ -> TimerEngine.deleteCustomRoutine(r.id) }
                            .setNegativeButton("Cancel", null)
                            .show()
                        true
                    }
                }
            }
            row.addView(card)
        }
        hs.addView(row)
        contentCol.addView(hs)

        tick()
    }

    private fun showCreateRoutineDialog() {
        val p = palette
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(context, 20), UiTheme.dp(context, 18), UiTheme.dp(context, 20), UiTheme.dp(context, 10))
            setBackgroundColor(p.surface)
        }
        col.addView(UiTheme.label(context, "Create Custom Routine", 19f, p.textPrimary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 14)
            }
        })

        fun field(hint: String, defaultVal: String, numeric: Boolean = false): EditText = EditText(context).apply {
            this.hint = hint
            setText(defaultVal)
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setPadding(UiTheme.dp(context, 14), UiTheme.dp(context, 10), UiTheme.dp(context, 14), UiTheme.dp(context, 10))
            background = UiTheme.roundedBg(context, p.surfaceAlt, 12f, p.border, 1f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        }

        val nameEt = field("Routine name", "My Workout")
        val workEt = field("Work seconds", "45", numeric = true)
        val restEt = field("Rest seconds", "15", numeric = true)
        val roundsEt = field("Rounds", "6", numeric = true)
        val warmupEt = field("Warm-up seconds (0 for none)", "10", numeric = true)
        val cooldownEt = field("Cool-down seconds (0 for none)", "20", numeric = true)

        col.addView(UiTheme.label(context, "Routine Name", 11.5f, p.textSecondary))
        col.addView(nameEt)
        col.addView(UiTheme.label(context, "Work Duration (sec)", 11.5f, p.textSecondary))
        col.addView(workEt)
        col.addView(UiTheme.label(context, "Rest Duration (sec)", 11.5f, p.textSecondary))
        col.addView(restEt)
        col.addView(UiTheme.label(context, "Rounds", 11.5f, p.textSecondary))
        col.addView(roundsEt)
        col.addView(UiTheme.label(context, "Warm-up (sec)", 11.5f, p.textSecondary))
        col.addView(warmupEt)
        col.addView(UiTheme.label(context, "Cool-down (sec)", 11.5f, p.textSecondary))
        col.addView(cooldownEt)

        val scroll = ScrollView(context).apply { addView(col) }
        val dialog = AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("Save Routine") { _, _ ->
                val name = nameEt.text.toString().trim().ifEmpty { "Custom Interval" }
                val workSec = workEt.text.toString().toLongOrNull()?.coerceIn(1, 7200) ?: 30L
                val restSec = restEt.text.toString().toLongOrNull()?.coerceIn(0, 7200) ?: 15L
                val rounds = roundsEt.text.toString().toIntOrNull()?.coerceIn(1, 99) ?: 5
                val warmSec = warmupEt.text.toString().toLongOrNull()?.coerceIn(0, 3600) ?: 0L
                val coolSec = cooldownEt.text.toString().toLongOrNull()?.coerceIn(0, 3600) ?: 0L
                val phases = mutableListOf(IntervalPhase("Work", workSec * 1000L, PhaseKind.WORK))
                if (restSec > 0L) phases += IntervalPhase("Rest", restSec * 1000L, PhaseKind.REST)
                val routine = IntervalRoutine(
                    id = "custom_${UUID.randomUUID()}",
                    name = name,
                    rounds = rounds,
                    phases = phases,
                    warmupMillis = warmSec * 1000L,
                    cooldownMillis = coolSec * 1000L,
                    builtIn = false
                )
                TimerEngine.saveCustomRoutine(routine)
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.window?.setBackgroundDrawable(UiTheme.roundedBg(context, p.surface, 24f, p.border, 1f))
        dialog.show()
    }
}
