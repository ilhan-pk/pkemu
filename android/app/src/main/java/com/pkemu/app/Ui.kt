package com.pkemu.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * PKEmu design system — code-drawn (zero extra APK assets, fast inflation).
 * Palette: deep-space navy base, electric violet -> cyan brand gradient,
 * glass cards, pill chips, gradient PLAY buttons with ripple + press scale.
 */
object Ui {
    val BG_TOP = 0xFF0B1026.toInt()
    val BG_BOT = 0xFF05070F.toInt()
    val CARD = 0xFF161E38.toInt()
    val CARD_EDGE = 0xFF2A3763.toInt()
    val TEXT = Color.WHITE
    val MUTED = 0xFF93A5D9.toInt()
    val VIOLET = 0xFF7C4DFF.toInt()
    val CYAN = 0xFF00E5FF.toInt()
    val PINK = 0xFFFF4081.toInt()
    val GREEN = 0xFF00E676.toInt()
    val AMBER = 0xFFFFC400.toInt()

    fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    fun gradientBg(ctx: Context, colors: IntArray, radius: Float = 0f): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            cornerRadius = ctx.dp(radius).toFloat()
        }

    fun cardBg(ctx: Context): RippleDrawable {
        val stroke = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dp(18f).toFloat()
            setColor(CARD)
            setStroke(ctx.dp(1f), CARD_EDGE)
        }
        return RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), stroke, null)
    }

    /** Icon-pack image (vector drawable, tinted). No emoji anywhere in the UI. */
    fun icon(ctx: Context, res: Int, tint: Int = Color.WHITE, sizeDp: Float = 24f): ImageView =
        ImageView(ctx).apply {
            setImageResource(res); setColorFilter(tint)
            layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
        }

    fun tintedIcon(ctx: Context, res: Int, tint: Int, sizePx: Int) =
        ContextCompat.getDrawable(ctx, res)?.mutate()?.apply {
            setTint(tint); setBounds(0, 0, sizePx, sizePx)
        }

    fun pillButton(ctx: Context, label: String, colors: IntArray = intArrayOf(VIOLET, CYAN),
                   textColor: Int = Color.WHITE, size: Float = 13f, bold: Boolean = true,
                   iconRes: Int = 0): TextView =
        TextView(ctx).apply {
            text = label; textSize = size; gravity = Gravity.CENTER
            setTextColor(textColor)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(ctx.dp(14f), ctx.dp(11f), ctx.dp(14f), ctx.dp(11f))
            background = RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF),
                gradientBg(ctx, colors, 999f), null)
            if (iconRes != 0) {
                val d = tintedIcon(ctx, iconRes, textColor, ctx.dp(18f))
                setCompoundDrawables(d, null, null, null)
                compoundDrawablePadding = ctx.dp(6f)
            }
            pressScale(this)
        }

    fun chip(ctx: Context, label: String, accent: Int = CYAN): TextView = TextView(ctx).apply {
        text = label; textSize = 12f; setTextColor(TEXT)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(accent)
        setPadding(ctx.dp(10f), ctx.dp(6f), ctx.dp(12f), ctx.dp(6f))
        background = GradientDrawable().apply {
            cornerRadius = ctx.dp(999f).toFloat()
            setColor(0x22FFFFFF)
            setStroke(ctx.dp(1f), 0x44FFFFFF)
        }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, ctx.dp(8f), 0) }
    }

    fun sectionTitle(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text; textSize = 15f; setTextColor(MUTED)
        typeface = Typeface.DEFAULT_BOLD
        setLetterSpacing(0.18f)
        setPadding(0, ctx.dp(18f), 0, ctx.dp(10f))
    }

    /** Subtle press bounce — tactile but cheap (hardware-accelerated transform). */
    fun pressScale(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.action) {
                android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
    }

    /** Staggered entrance: fade + slide up, one-time cost per row. */
    fun animateIn(v: View, index: Int) {
        v.alpha = 0f; v.translationY = 36f
        v.animate().alpha(1f).translationY(0f)
            .setStartDelay((index.coerceAtMost(12) * 45).toLong())
            .setDuration(320).setInterpolator(DecelerateInterpolator()).start()
    }

    fun verticalGradient(ctx: Context): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOT))
}
