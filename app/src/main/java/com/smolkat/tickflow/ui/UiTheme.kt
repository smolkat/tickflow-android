package com.smolkat.tickflow.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.tickflow.core.AppSettings
import com.smolkat.tickflow.core.ThemeMode

data class Palette(
    val isDark: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val accentSecondary: Int,
    val accentSoft: Int,
    val danger: Int,
    val dangerSoft: Int,
    val success: Int,
    val successSoft: Int,
    val warning: Int,
    val navBg: Int,
    val onAccent: Int
)

object UiTheme {

    fun resolve(context: Context, settings: AppSettings): Palette {
        val sysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val dark = when (settings.themeMode) {
            ThemeMode.SYSTEM -> sysDark
            ThemeMode.DARK, ThemeMode.AMOLED -> true
            ThemeMode.LIGHT -> false
        }
        val amoled = settings.themeMode == ThemeMode.AMOLED
        val accent = settings.accent.primaryHex.toInt()
        val accentSec = settings.accent.secondaryHex.toInt()
        val accentSoft = withAlpha(accent, if (dark) 42 else 30)

        return if (dark) {
            Palette(
                isDark = true,
                bg = if (amoled) 0xFF000000.toInt() else 0xFF0B0E14.toInt(),
                surface = if (amoled) 0xFF0D0F14.toInt() else 0xFF141923.toInt(),
                surfaceAlt = if (amoled) 0xFF161A22.toInt() else 0xFF1C2331.toInt(),
                border = if (amoled) 0xFF222733.toInt() else 0xFF242C3D.toInt(),
                textPrimary = 0xFFF8FAFC.toInt(),
                textSecondary = 0xFFA3B1C6.toInt(),
                textMuted = 0xFF6B7890.toInt(),
                accent = accent,
                accentSecondary = accentSec,
                accentSoft = accentSoft,
                danger = 0xFFFB7185.toInt(),
                dangerSoft = withAlpha(0xFFFB7185.toInt(), 42),
                success = 0xFF34D399.toInt(),
                successSoft = withAlpha(0xFF34D399.toInt(), 40),
                warning = 0xFFFBBF24.toInt(),
                navBg = if (amoled) 0xF00B0D12.toInt() else 0xF0151B27.toInt(),
                onAccent = 0xFF081018.toInt()
            )
        } else {
            Palette(
                isDark = false,
                bg = 0xFFF4F6FA.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                surfaceAlt = 0xFFEBF0F7.toInt(),
                border = 0xFFD9E1EE.toInt(),
                textPrimary = 0xFF0F172A.toInt(),
                textSecondary = 0xFF475569.toInt(),
                textMuted = 0xFF7B8BA3.toInt(),
                accent = accent,
                accentSecondary = accentSec,
                accentSoft = accentSoft,
                danger = 0xFFE11D48.toInt(),
                dangerSoft = withAlpha(0xFFE11D48.toInt(), 28),
                success = 0xFF059669.toInt(),
                successSoft = withAlpha(0xFF059669.toInt(), 28),
                warning = 0xFFD97706.toInt(),
                navBg = 0xF5FFFFFF.toInt(),
                onAccent = 0xFFFFFFFF.toInt()
            )
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    fun roundedBg(
        context: Context,
        fill: Int,
        radiusDp: Float = 18f,
        strokeColor: Int = 0,
        strokeDp: Float = 0f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, radiusDp).toFloat()
        setColor(fill)
        if (strokeDp > 0f && strokeColor != 0) {
            setStroke(dp(context, strokeDp), strokeColor)
        }
    }

    fun rippleBg(
        context: Context,
        fill: Int,
        radiusDp: Float = 18f,
        strokeColor: Int = 0,
        strokeDp: Float = 0f,
        rippleColor: Int = 0x33FFFFFF
    ): RippleDrawable {
        val content = roundedBg(context, fill, radiusDp, strokeColor, strokeDp)
        val mask = roundedBg(context, 0xFFFFFFFF.toInt(), radiusDp)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun circleRipple(context: Context, fill: Int, rippleColor: Int = 0x33FFFFFF): RippleDrawable {
        val content = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFFFFFFFF.toInt())
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun label(
        context: Context,
        text: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        tabular: Boolean = false
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
        if (tabular) {
            fontFeatureSettings = "tnum"
        }
    }

    fun pillButton(
        context: Context,
        text: String,
        bgColor: Int,
        fgColor: Int,
        iconRes: Int? = null,
        strokeColor: Int = 0,
        strokeDp: Float = 0f,
        hPadDp: Int = 18,
        vPadDp: Int = 11,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(context, hPadDp), dp(context, vPadDp), dp(context, hPadDp), dp(context, vPadDp))
        background = rippleBg(context, bgColor, 999f, strokeColor, strokeDp, withAlpha(fgColor, 48))
        isClickable = true
        isFocusable = true
        if (iconRes != null) {
            addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(fgColor)
                val sz = dp(context, 18)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    marginEnd = if (text.isNotEmpty()) dp(context, 8) else 0
                }
            })
        }
        if (text.isNotEmpty()) {
            addView(label(context, text, 14f, fgColor, bold = true))
        }
        attachPressScale(this)
        setOnClickListener { onClick() }
    }

    fun iconCircleButton(
        context: Context,
        iconRes: Int,
        sizeDp: Int,
        iconSizeDp: Int,
        bgColor: Int,
        fgColor: Int,
        contentDesc: String,
        onClick: () -> Unit
    ): ImageView = ImageView(context).apply {
        setImageResource(iconRes)
        setColorFilter(fgColor)
        contentDescription = contentDesc
        val pad = dp(context, (sizeDp - iconSizeDp) / 2f)
        setPadding(pad, pad, pad, pad)
        background = circleRipple(context, bgColor, withAlpha(fgColor, 50))
        val px = dp(context, sizeDp)
        layoutParams = LinearLayout.LayoutParams(px, px)
        isClickable = true
        isFocusable = true
        attachPressScale(this)
        setOnClickListener { onClick() }
    }

    fun attachPressScale(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }
}
