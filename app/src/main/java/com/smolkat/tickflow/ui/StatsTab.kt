package com.smolkat.tickflow.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import com.smolkat.tickflow.R
import com.smolkat.tickflow.core.AccentPalette
import com.smolkat.tickflow.core.HistoryCategory
import com.smolkat.tickflow.core.StatsCalculator
import com.smolkat.tickflow.core.ThemeMode
import com.smolkat.tickflow.core.TimeFormatter
import com.smolkat.tickflow.data.TimerEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StatsTab(
    private val context: Context,
    private val onThemeChanged: () -> Unit
) {
    private var palette: Palette = UiTheme.resolve(context, TimerEngine.settings)
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val col = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val dateFmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

    init {
        scrollView.addView(col)
    }

    fun view(): View = scrollView

    fun applyTheme(p: Palette) {
        palette = p
        rebuild()
    }

    fun onStateChanged() {
        rebuild()
    }

    private fun rebuild() {
        val p = palette
        col.removeAllViews()
        val pad = UiTheme.dp(context, 18)
        col.setPadding(pad, UiTheme.dp(context, 12), pad, UiTheme.dp(context, 110))

        // Header
        col.addView(UiTheme.label(context, "Stats & Settings", 28f, p.textPrimary, bold = true))
        col.addView(UiTheme.label(context, "Activity insights, themes, and alerts", 13f, p.textSecondary).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiTheme.dp(context, 18) }
        })

        // KPI Grid
        val stats = StatsCalculator.compute(TimerEngine.history, System.currentTimeMillis())
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        }
        row1.addView(statCard("TODAY", TimeFormatter.formatHumanTotal(stats.todayDurationMillis), "${stats.todaySessions} session(s)", p.accent, true))
        row1.addView(statCard("STREAK", "${stats.currentStreakDays}d", "consecutive days", p.success, false))
        col.addView(row1)

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 22)
            }
        }
        row2.addView(statCard("ALL-TIME", TimeFormatter.formatHumanTotal(stats.totalDurationMillis), "total tracked", p.accentSecondary, true))
        row2.addView(statCard("SESSIONS", "${stats.totalSessions}", "completed", p.warning, false))
        col.addView(row2)

        // Appearance Section
        sectionLabel("APPEARANCE")
        val themeCard = cardContainer()
        themeCard.addView(UiTheme.label(context, "Theme Mode", 14.5f, p.textPrimary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        })

        val currentSettings = TimerEngine.settings
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 16)
            }
        }
        listOf(
            ThemeMode.SYSTEM to "System",
            ThemeMode.DARK to "Dark",
            ThemeMode.AMOLED to "AMOLED",
            ThemeMode.LIGHT to "Light"
        ).forEachIndexed { idx, (mode, label) ->
            val selected = currentSettings.themeMode == mode
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(UiTheme.dp(context, 4), UiTheme.dp(context, 9), UiTheme.dp(context, 4), UiTheme.dp(context, 9))
                background = UiTheme.rippleBg(
                    context,
                    if (selected) p.accent else p.surfaceAlt,
                    999f,
                    rippleColor = UiTheme.withAlpha(if (selected) p.onAccent else p.accent, 50)
                )
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = UiTheme.dp(context, 6)
                }
                addView(UiTheme.label(context, label, 12f, if (selected) p.onAccent else p.textSecondary, bold = true).apply {
                    maxLines = 1
                })
                UiTheme.attachPressScale(this)
                setOnClickListener {
                    TimerEngine.updateSettings(TimerEngine.settings.copy(themeMode = mode))
                    onThemeChanged()
                }
            }
            modeRow.addView(chip)
        }
        themeCard.addView(modeRow)

        themeCard.addView(UiTheme.label(context, "Accent Color", 14.5f, p.textPrimary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 10)
            }
        })
        val swatchRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        AccentPalette.entries.forEachIndexed { idx, accent ->
            val selected = currentSettings.accent == accent
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(UiTheme.dp(context, 10), UiTheme.dp(context, 9), UiTheme.dp(context, 10), UiTheme.dp(context, 9))
                background = UiTheme.rippleBg(
                    context,
                    if (selected) UiTheme.withAlpha(accent.primaryHex.toInt(), 45) else p.surfaceAlt,
                    14f,
                    if (selected) accent.primaryHex.toInt() else 0,
                    if (selected) 1.5f else 0f
                )
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < AccentPalette.entries.lastIndex) marginEnd = UiTheme.dp(context, 6)
                }
                addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(accent.primaryHex.toInt())
                    }
                    val sz = UiTheme.dp(context, 12)
                    layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = UiTheme.dp(context, 6) }
                })
                addView(UiTheme.label(context, accent.displayName, 12f, p.textPrimary, bold = true))
                isClickable = true
                setOnClickListener {
                    TimerEngine.updateSettings(TimerEngine.settings.copy(accent = accent))
                    onThemeChanged()
                }
            }
            swatchRow.addView(chip)
        }
        themeCard.addView(swatchRow)
        col.addView(themeCard)

        // Alerts & Behavior
        sectionLabel("ALERTS & BEHAVIOR")
        val settingsCard = cardContainer()
        settingsCard.addView(switchRow("Alarm Sound", "Ring using system alarm volume", currentSettings.soundEnabled) {
            TimerEngine.updateSettings(TimerEngine.settings.copy(soundEnabled = it))
        })
        settingsCard.addView(divider())
        settingsCard.addView(switchRow("Vibration", "Haptics on taps, laps, and alarms", currentSettings.vibrationEnabled) {
            TimerEngine.updateSettings(TimerEngine.settings.copy(vibrationEnabled = it))
        })
        settingsCard.addView(divider())
        settingsCard.addView(switchRow("3-2-1 Interval Beeps", "Audio & haptic cue before phase switch", currentSettings.countdownBeeps) {
            TimerEngine.updateSettings(TimerEngine.settings.copy(countdownBeeps = it))
        })
        settingsCard.addView(divider())
        settingsCard.addView(switchRow("Keep Screen On", "Stay awake while timers are running", currentSettings.keepScreenOn) {
            TimerEngine.updateSettings(TimerEngine.settings.copy(keepScreenOn = it))
            onThemeChanged()
        })
        settingsCard.addView(divider())
        val testRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(context, 10), 0, UiTheme.dp(context, 2))
        }
        testRow.addView(UiTheme.label(context, "Preview Alert Chime", 14.5f, p.textPrimary, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        testRow.addView(
            UiTheme.pillButton(context, "Test", p.accentSoft, p.accent, R.drawable.ic_bell, hPadDp = 14, vPadDp = 7) {
                val s = TimerEngine.settings
                TimerEngine.player.playTestChime(s.soundEnabled, s.vibrationEnabled)
            }
        )
        settingsCard.addView(testRow)
        col.addView(settingsCard)

        // Activity History
        val histHdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiTheme.dp(context, 12)
                bottomMargin = UiTheme.dp(context, 8)
            }
        }
        histHdr.addView(UiTheme.label(context, "RECENT HISTORY", 11.5f, p.textMuted, bold = true).apply {
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (TimerEngine.history.isNotEmpty()) {
            histHdr.addView(UiTheme.label(context, "Export", 12.5f, p.accent, bold = true).apply {
                setPadding(UiTheme.dp(context, 10), UiTheme.dp(context, 4), UiTheme.dp(context, 10), UiTheme.dp(context, 4))
                setOnClickListener { exportHistory() }
            })
            histHdr.addView(UiTheme.label(context, "Clear", 12.5f, p.danger, bold = true).apply {
                setPadding(UiTheme.dp(context, 6), UiTheme.dp(context, 4), UiTheme.dp(context, 2), UiTheme.dp(context, 4))
                setOnClickListener {
                    AlertDialog.Builder(context)
                        .setTitle("Clear history?")
                        .setMessage("This will delete all recorded timer, interval, and stopwatch sessions.")
                        .setPositiveButton("Clear") { _, _ -> TimerEngine.clearHistory() }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            })
        }
        col.addView(histHdr)

        val histCard = cardContainer()
        val entries = TimerEngine.history.take(30)
        if (entries.isEmpty()) {
            histCard.addView(UiTheme.label(context, "Completed timers, workouts, and saved stopwatch sessions will appear here.", 13.5f, p.textSecondary))
        } else {
            entries.forEachIndexed { idx, e ->
                val badgeColor = when (e.category) {
                    HistoryCategory.TIMER -> p.accent
                    HistoryCategory.INTERVAL -> p.success
                    HistoryCategory.STOPWATCH -> p.warning
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, UiTheme.dp(context, 8), 0, UiTheme.dp(context, 8))
                }
                row.addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(badgeColor)
                    }
                    val sz = UiTheme.dp(context, 10)
                    layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = UiTheme.dp(context, 12) }
                })
                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(UiTheme.label(context, e.label, 14.5f, p.textPrimary, bold = true))
                textCol.addView(UiTheme.label(context, "${e.category.name.lowercase().replaceFirstChar { it.uppercase() }} • ${dateFmt.format(Date(e.completedAtWallMillis))}", 11.5f, p.textMuted))
                row.addView(textCol)
                row.addView(UiTheme.label(context, TimeFormatter.formatDurationCompact(e.durationMillis), 14f, p.accent, bold = true, tabular = true))
                histCard.addView(row)
                if (idx < entries.lastIndex) histCard.addView(divider())
            }
        }
        col.addView(histCard)
    }

    private fun sectionLabel(title: String) {
        col.addView(UiTheme.label(context, title, 11.5f, palette.textMuted, bold = true).apply {
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiTheme.dp(context, 4)
                bottomMargin = UiTheme.dp(context, 8)
            }
        })
    }

    private fun cardContainer(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 14), UiTheme.dp(context, 16), UiTheme.dp(context, 14))
        background = UiTheme.roundedBg(context, palette.surface, 20f, palette.border, 1f)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiTheme.dp(context, 16) }
    }

    private fun statCard(title: String, value: String, sub: String, color: Int, isLeft: Boolean): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiTheme.dp(context, 16), UiTheme.dp(context, 14), UiTheme.dp(context, 16), UiTheme.dp(context, 14))
        background = UiTheme.roundedBg(context, palette.surface, 20f, palette.border, 1f)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (isLeft) marginEnd = UiTheme.dp(context, 5) else marginStart = UiTheme.dp(context, 5)
        }
        addView(UiTheme.label(context, title, 11f, palette.textMuted, bold = true).apply { letterSpacing = 0.08f })
        addView(UiTheme.label(context, value, 26f, color, bold = true, tabular = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiTheme.dp(context, 4)
            }
        })
        addView(UiTheme.label(context, sub, 12f, palette.textSecondary))
    }

    private fun switchRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val p = palette
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(context, 6), 0, UiTheme.dp(context, 6))
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(UiTheme.label(context, title, 14.5f, p.textPrimary, bold = true))
            textCol.addView(UiTheme.label(context, subtitle, 12f, p.textMuted))
            addView(textCol)
            addView(Switch(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            })
        }
    }

    private fun divider(): View = View(context).apply {
        setBackgroundColor(UiTheme.withAlpha(palette.border, 130))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 1f).coerceAtLeast(1))
    }

    private fun exportHistory() {
        val entries = TimerEngine.history
        if (entries.isEmpty()) return
        val text = buildString {
            appendLine("TickFlow Activity History")
            appendLine("Sessions: ${entries.size}")
            appendLine("---")
            for (e in entries) {
                appendLine("${dateFmt.format(Date(e.completedAtWallMillis))} | ${e.category} | ${e.label} | ${TimeFormatter.formatDurationCompact(e.durationMillis)}")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "TickFlow History")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Export History"))
    }
}
