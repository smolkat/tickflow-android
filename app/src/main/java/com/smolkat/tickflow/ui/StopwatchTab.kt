package com.smolkat.tickflow.ui

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.smolkat.tickflow.R
import com.smolkat.tickflow.core.LapSummary
import com.smolkat.tickflow.core.TimeFormatter
import com.smolkat.tickflow.data.TimerEngine

class StopwatchTab(
    private val context: Context,
    private val onRequestNotificationPermission: () -> Unit
) {
    private var palette: Palette = UiTheme.resolve(context, TimerEngine.settings)
    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private var dial: StopwatchDial? = null
    private var lapSummaryTv: TextView? = null
    private var lapsContainer: LinearLayout? = null
    private var lastSig: String = ""

    fun view(): View = root

    fun applyTheme(p: Palette) {
        palette = p
        lastSig = ""
        rebuild()
    }

    fun onStateChanged() {
        val sig = "${TimerEngine.stopwatchRunning}|${TimerEngine.laps.size}|${palette.accent}|${palette.bg}"
        if (sig != lastSig) {
            lastSig = sig
            rebuild()
        } else {
            tick()
        }
    }

    fun tick() {
        val d = dial ?: return
        val ms = TimerEngine.currentStopwatchMillis()
        d.elapsedMillis = ms
        d.mainText = TimeFormatter.formatStopwatchMain(ms)
        d.centisText = TimeFormatter.formatCentiseconds(ms)
        d.running = TimerEngine.stopwatchRunning
    }

    private fun rebuild() {
        val p = palette
        root.removeAllViews()
        val pad = UiTheme.dp(context, 18)
        root.setPadding(pad, UiTheme.dp(context, 12), pad, UiTheme.dp(context, 94))

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 6) }
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiTheme.label(context, "Stopwatch", 28f, p.textPrimary, bold = true))
        titleCol.addView(UiTheme.label(context, "Precision laps & splits", 13f, p.textSecondary))
        header.addView(titleCol)

        if (TimerEngine.laps.isNotEmpty()) {
            header.addView(
                UiTheme.iconCircleButton(context, R.drawable.ic_share, 40, 18, p.surfaceAlt, p.textPrimary, "Share laps") {
                    shareLaps()
                }
            )
        }
        root.addView(header)

        // Dial
        val d = StopwatchDial(context).apply {
            accentColor = p.accent
            accentEndColor = p.accentSecondary
            trackColor = p.surfaceAlt
            tickColor = p.border
            textPrimaryColor = p.textPrimary
            textSecondaryColor = p.textSecondary
            val sz = UiTheme.dp(context, 250)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                topMargin = UiTheme.dp(context, 4)
                bottomMargin = UiTheme.dp(context, 12)
            }
        }
        dial = d
        root.addView(d)

        // Controls row
        val running = TimerEngine.stopwatchRunning
        val hasTime = TimerEngine.currentStopwatchMillis() > 0L
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 16) }
        }

        // Left: Lap (while running) or Reset (while paused)
        if (running) {
            controls.addView(
                UiTheme.pillButton(context, "Lap", p.surfaceAlt, p.textPrimary, R.drawable.ic_lap, p.border, 1f, 20, 13) {
                    TimerEngine.recordLap()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = UiTheme.dp(context, 16)
                    }
                }
            )
        } else if (hasTime) {
            controls.addView(
                UiTheme.pillButton(context, "Reset", p.surfaceAlt, p.textPrimary, R.drawable.ic_reset, p.border, 1f, 18, 13) {
                    TimerEngine.resetStopwatch(saveToHistory = false)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = UiTheme.dp(context, 16)
                    }
                }
            )
        }

        // Center: Play / Pause
        controls.addView(
            UiTheme.iconCircleButton(
                context,
                if (running) R.drawable.ic_pause else R.drawable.ic_play,
                74,
                32,
                p.accent,
                p.onAccent,
                if (running) "Pause" else "Start"
            ) {
                onRequestNotificationPermission()
                TimerEngine.toggleStopwatch()
            }
        )

        // Right: Save to history (when paused with time)
        if (!running && hasTime) {
            controls.addView(
                UiTheme.pillButton(context, "Save", p.accentSoft, p.accent, R.drawable.ic_bookmark, p.accent, 1f, 18, 13) {
                    TimerEngine.resetStopwatch(saveToHistory = true)
                    Toast.makeText(context, "Saved to Stats history", Toast.LENGTH_SHORT).show()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = UiTheme.dp(context, 16)
                    }
                }
            )
        }
        root.addView(controls)

        // Laps summary + list
        val laps = TimerEngine.laps
        if (laps.isNotEmpty()) {
            val summary = LapSummary.compute(laps)
            val sumTv = UiTheme.label(
                context,
                "${laps.size} laps • Avg ${TimeFormatter.formatStopwatch(summary.averageLapMillis)}",
                12.5f,
                p.textSecondary,
                bold = true,
                tabular = true
            ).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiTheme.dp(context, 8) }
            }
            lapSummaryTv = sumTv
            root.addView(sumTv)

            val listCard = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                background = UiTheme.roundedBg(context, p.surface, 20f, p.border, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }
            val listCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 10), UiTheme.dp(context, 16), UiTheme.dp(context, 10))
            }
            lapsContainer = listCol

            // Column headers
            val hdr = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, UiTheme.dp(context, 4), 0, UiTheme.dp(context, 8))
            }
            hdr.addView(UiTheme.label(context, "LAP", 11f, p.textMuted, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
            })
            hdr.addView(UiTheme.label(context, "LAP TIME", 11f, p.textMuted, bold = true).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
            })
            hdr.addView(UiTheme.label(context, "TOTAL", 11f, p.textMuted, bold = true).apply {
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
            })
            listCol.addView(hdr)

            for (lap in laps) {
                val isFastest = summary.fastestIndex == lap.index
                val isSlowest = summary.slowestIndex == lap.index
                val rowColor = when {
                    isFastest -> p.success
                    isSlowest -> p.danger
                    else -> p.textPrimary
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, UiTheme.dp(context, 9), 0, UiTheme.dp(context, 9))
                }
                val idxLabel = buildString {
                    append("#${lap.index}")
                    if (isFastest) append(" ★")
                    if (isSlowest) append(" ▾")
                }
                row.addView(UiTheme.label(context, idxLabel, 14f, rowColor, bold = true, tabular = true).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
                })
                row.addView(UiTheme.label(context, TimeFormatter.formatStopwatch(lap.lapMillis), 14.5f, rowColor, bold = true, tabular = true).apply {
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
                })
                row.addView(UiTheme.label(context, TimeFormatter.formatStopwatch(lap.splitMillis), 14f, p.textSecondary, tabular = true).apply {
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
                })
                listCol.addView(row)
                listCol.addView(View(context).apply {
                    setBackgroundColor(UiTheme.withAlpha(p.border, 120))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 1f).coerceAtLeast(1))
                })
            }

            listCard.addView(listCol)
            root.addView(listCard)
        }

        tick()
    }

    private fun shareLaps() {
        val laps = TimerEngine.laps.reversed()
        if (laps.isEmpty()) return
        val summary = LapSummary.compute(laps)
        val text = buildString {
            appendLine("TickFlow Stopwatch Session")
            appendLine("Total: ${TimeFormatter.formatStopwatch(laps.last().splitMillis)} | Laps: ${laps.size} | Avg: ${TimeFormatter.formatStopwatch(summary.averageLapMillis)}")
            appendLine("---")
            for (l in laps) {
                val tag = when (l.index) {
                    summary.fastestIndex -> " (fastest)"
                    summary.slowestIndex -> " (slowest)"
                    else -> ""
                }
                appendLine("Lap ${l.index}: ${TimeFormatter.formatStopwatch(l.lapMillis)}  [Total ${TimeFormatter.formatStopwatch(l.splitMillis)}]$tag")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "TickFlow Stopwatch Laps")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Laps"))
    }
}
