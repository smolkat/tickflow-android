package com.smolkat.tickflow

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.tickflow.core.TimerStatus
import com.smolkat.tickflow.data.TimerEngine
import com.smolkat.tickflow.ui.IntervalsTab
import com.smolkat.tickflow.ui.Palette
import com.smolkat.tickflow.ui.StatsTab
import com.smolkat.tickflow.ui.StopwatchTab
import com.smolkat.tickflow.ui.TimersTab
import com.smolkat.tickflow.ui.UiTheme

class MainActivity : Activity(), TimerEngine.Listener {

    private lateinit var rootFrame: FrameLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var navBar: LinearLayout
    private lateinit var alertOverlay: LinearLayout
    private lateinit var alertTitleTv: TextView
    private lateinit var alertSnoozeRow: LinearLayout

    private lateinit var timersTab: TimersTab
    private lateinit var intervalsTab: IntervalsTab
    private lateinit var stopwatchTab: StopwatchTab
    private lateinit var statsTab: StatsTab

    private var activeTabIndex = 0
    private var palette: Palette = Palette(
        true, 0xFF0B0E14.toInt(), 0xFF141923.toInt(), 0xFF1C2331.toInt(),
        0xFF242C3D.toInt(), 0xFFF8FAFC.toInt(), 0xFFA3B1C6.toInt(), 0xFF6B7890.toInt(),
        0xFF22D3EE.toInt(), 0xFF3B82F6.toInt(), 0x3322D3EE, 0xFFFB7185.toInt(),
        0x33FB7185, 0xFF34D399.toInt(), 0x3334D399, 0xFFFBBF24.toInt(),
        0xF0151B27.toInt(), 0xFF081018.toInt()
    )

    private var askedNotifPermission = false
    private val navDots = mutableListOf<View>()
    private val navIcons = mutableListOf<ImageView>()
    private val navLabels = mutableListOf<TextView>()
    private val navPills = mutableListOf<LinearLayout>()

    private var uiLoopRunning = false
    private val uiTick = object : Runnable {
        override fun run() {
            when (activeTabIndex) {
                0 -> timersTab.tick()
                1 -> intervalsTab.tick()
                2 -> stopwatchTab.tick()
            }
            if (uiLoopRunning) {
                if (activeTabIndex == 2 && TimerEngine.stopwatchRunning) {
                    contentHost.postOnAnimation(this)
                } else {
                    contentHost.postDelayed(this, 100L)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TimerEngine.init(this)
        palette = UiTheme.resolve(this, TimerEngine.settings)

        // Allow full-screen ringing alert over lock screen on older/newer Android
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        rootFrame = FrameLayout(this)
        contentHost = FrameLayout(this)
        rootFrame.addView(contentHost, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val requestNotif = { maybeRequestNotificationPermission() }
        timersTab = TimersTab(this, requestNotif)
        intervalsTab = IntervalsTab(this, requestNotif)
        stopwatchTab = StopwatchTab(this, requestNotif)
        statsTab = StatsTab(this) { applyPalette() }

        buildNavBar()
        rootFrame.addView(navBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            val side = UiTheme.dp(this@MainActivity, 16)
            setMargins(side, 0, side, UiTheme.dp(this@MainActivity, 14))
        })

        buildAlertOverlay()
        rootFrame.addView(alertOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Handle edge-to-edge system bar insets cleanly across Android 8 - 15
        rootFrame.setOnApplyWindowInsetsListener { _, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                topInset = bars.top
                bottomInset = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
            }
            contentHost.setPadding(0, topInset, 0, 0)
            (navBar.layoutParams as FrameLayout.LayoutParams).bottomMargin = bottomInset + UiTheme.dp(this, 12)
            navBar.requestLayout()
            insets
        }

        setContentView(rootFrame)
        applyPalette()
        selectTab(0)
        onAlertChanged(TimerEngine.ringingLabel, TimerEngine.ringingTimerId)
    }

    override fun onStart() {
        super.onStart()
        TimerEngine.addListener(this)
        uiLoopRunning = true
        contentHost.post(uiTick)
        syncKeepScreenOn()
        onStateChanged()
        onAlertChanged(TimerEngine.ringingLabel, TimerEngine.ringingTimerId)
    }

    override fun onStop() {
        super.onStop()
        TimerEngine.removeListener(this)
        uiLoopRunning = false
        contentHost.removeCallbacks(uiTick)
    }

    override fun onStateChanged() {
        timersTab.onStateChanged()
        intervalsTab.onStateChanged()
        stopwatchTab.onStateChanged()
        statsTab.onStateChanged()
        updateNavIndicators()
        syncKeepScreenOn()
    }

    override fun onAlertChanged(ringingLabel: String?, ringingTimerId: String?) {
        if (ringingLabel != null) {
            alertTitleTv.text = ringingLabel
            alertSnoozeRow.visibility = if (ringingTimerId != null) View.VISIBLE else View.GONE
            alertOverlay.visibility = View.VISIBLE
            alertOverlay.alpha = 0f
            alertOverlay.animate().alpha(1f).setDuration(180).start()
        } else {
            alertOverlay.visibility = View.GONE
        }
    }

    private fun applyPalette() {
        palette = UiTheme.resolve(this, TimerEngine.settings)
        rootFrame.setBackgroundColor(palette.bg)

        // Update system bar icon contrast
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                if (palette.isDark) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (palette.isDark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT

        navBar.background = UiTheme.roundedBg(this, palette.navBg, 28f, palette.border, 1f)
        timersTab.applyTheme(palette)
        intervalsTab.applyTheme(palette)
        stopwatchTab.applyTheme(palette)
        statsTab.applyTheme(palette)
        styleNavSelection()
        syncKeepScreenOn()
    }

    private fun syncKeepScreenOn() {
        val keep = TimerEngine.settings.keepScreenOn && TimerEngine.hasAnyActiveWork()
        if (keep) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun selectTab(index: Int) {
        activeTabIndex = index
        contentHost.removeAllViews()
        val view = when (index) {
            0 -> timersTab.view()
            1 -> intervalsTab.view()
            2 -> stopwatchTab.view()
            else -> statsTab.view()
        }
        view.alpha = 0f
        contentHost.addView(view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        view.animate().alpha(1f).setDuration(150).start()
        styleNavSelection()
        onStateChanged()
    }

    private fun buildNavBar() {
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            elevation = UiTheme.dp(this@MainActivity, 10).toFloat()
            setPadding(UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6), UiTheme.dp(this@MainActivity, 8), UiTheme.dp(this@MainActivity, 6))
        }

        val tabs = listOf(
            "Timers" to R.drawable.ic_tab_timers,
            "Intervals" to R.drawable.ic_tab_intervals,
            "Stopwatch" to R.drawable.ic_tab_stopwatch,
            "Stats" to R.drawable.ic_tab_stats
        )

        tabs.forEachIndexed { idx, (label, iconRes) ->
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, UiTheme.dp(this@MainActivity, 8), 0, UiTheme.dp(this@MainActivity, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = true
                setOnClickListener { selectTab(idx) }
            }

            val iconFrame = FrameLayout(this)
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                val sz = UiTheme.dp(this@MainActivity, 22)
                layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xFF22D3EE.toInt())
                }
                val sz = UiTheme.dp(this@MainActivity, 6)
                layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.TOP or Gravity.END)
                visibility = View.GONE
            }
            iconFrame.addView(icon)
            iconFrame.addView(dot)
            iconFrame.layoutParams = LinearLayout.LayoutParams(UiTheme.dp(this, 30), UiTheme.dp(this, 24))

            val tv = UiTheme.label(this, label, 11f, palette.textMuted, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = UiTheme.dp(this@MainActivity, 3)
                }
            }

            pill.addView(iconFrame)
            pill.addView(tv)
            navPills.add(pill)
            navIcons.add(icon)
            navLabels.add(tv)
            navDots.add(dot)
            navBar.addView(pill)
        }
    }

    private fun styleNavSelection() {
        for (i in navPills.indices) {
            val selected = i == activeTabIndex
            navPills[i].background = if (selected) UiTheme.roundedBg(this, palette.accentSoft, 22f) else null
            navIcons[i].setColorFilter(if (selected) palette.accent else palette.textMuted)
            navLabels[i].setTextColor(if (selected) palette.accent else palette.textMuted)
        }
        updateNavIndicators()
    }

    private fun updateNavIndicators() {
        if (navDots.size < 4) return
        val timersActive = TimerEngine.timers.any { it.status == TimerStatus.RUNNING || it.status == TimerStatus.FINISHED }
        val intervalActive = TimerEngine.intervalState.status == TimerStatus.RUNNING
        val swActive = TimerEngine.stopwatchRunning

        val dotStates = listOf(timersActive, intervalActive, swActive, false)
        for (i in 0..3) {
            navDots[i].visibility = if (dotStates[i]) View.VISIBLE else View.GONE
            (navDots[i].background as? GradientDrawable)?.setColor(
                if (i == 0 && TimerEngine.timers.any { it.status == TimerStatus.FINISHED }) palette.danger else palette.accent
            )
        }
    }

    private fun buildAlertOverlay() {
        alertOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xEB090C12.toInt())
            visibility = View.GONE
            isClickable = true
            setPadding(UiTheme.dp(this@MainActivity, 28), UiTheme.dp(this@MainActivity, 28), UiTheme.dp(this@MainActivity, 28), UiTheme.dp(this@MainActivity, 28))
        }

        val bell = ImageView(this).apply {
            setImageResource(R.drawable.ic_bell)
            setColorFilter(0xFFFFFFFF.toInt())
            val pad = UiTheme.dp(this@MainActivity, 22)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFE11D48.toInt())
            }
            val sz = UiTheme.dp(this@MainActivity, 84)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { bottomMargin = UiTheme.dp(this@MainActivity, 22) }
        }
        alertOverlay.addView(bell)

        alertOverlay.addView(UiTheme.label(this, "TIME'S UP", 13f, 0xFFFB7185.toInt(), bold = true).apply {
            letterSpacing = 0.2f
        })

        alertTitleTv = UiTheme.label(this, "Timer", 34f, 0xFFFFFFFF.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiTheme.dp(this@MainActivity, 8)
                bottomMargin = UiTheme.dp(this@MainActivity, 32)
            }
        }
        alertOverlay.addView(alertTitleTv)

        alertSnoozeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(this@MainActivity, 16)
            }
        }
        alertSnoozeRow.addView(UiTheme.pillButton(this, "Snooze +1m", 0xFF1E293B.toInt(), 0xFFFFFFFF.toInt(), hPadDp = 20, vPadDp = 13) {
            TimerEngine.snoozeActiveAlert(60_000L)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = UiTheme.dp(this@MainActivity, 12)
            }
        })
        alertSnoozeRow.addView(UiTheme.pillButton(this, "Snooze +5m", 0xFF1E293B.toInt(), 0xFFFFFFFF.toInt(), hPadDp = 20, vPadDp = 13) {
            TimerEngine.snoozeActiveAlert(300_000L)
        })
        alertOverlay.addView(alertSnoozeRow)

        alertOverlay.addView(
            UiTheme.pillButton(this, "Dismiss", 0xFFE11D48.toInt(), 0xFFFFFFFF.toInt(), R.drawable.ic_check, hPadDp = 36, vPadDp = 15) {
                TimerEngine.dismissActiveAlert()
            }
        )
    }

    private fun maybeRequestNotificationPermission() {
        if (askedNotifPermission) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                askedNotifPermission = true
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
    }
}
