package com.obukhow.jaecoo.automatizator.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.obukhow.jaecoo.automatizator.ui.theme.AppPalette
import kotlin.math.roundToInt

enum class ButtonKind { PRIMARY, SECONDARY }

object Widgets {
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()

    fun rounded(fill: Int, stroke: Int, radiusDp: Float, density: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * density
            setStroke((1 * density).roundToInt().coerceAtLeast(1), stroke)
        }

    fun stylePillButton(button: Button, kind: ButtonKind, palette: AppPalette) {
        button.isAllCaps = false
        button.stateListAnimator = null
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.minHeight = dp(button.context, 48)
        button.setPadding(dp(button.context, 18), dp(button.context, 10), dp(button.context, 18), dp(button.context, 10))
        val density = button.resources.displayMetrics.density
        val (fill, text, stroke) = when (kind) {
            ButtonKind.PRIMARY -> Triple(palette.accent, palette.onAccent, palette.accent)
            ButtonKind.SECONDARY -> Triple(palette.button, palette.primaryText, palette.outline)
        }
        val radius = 24f * density
        button.setTextColor(text)
        button.background = RippleDrawable(
            ColorStateList.valueOf(palette.ripple),
            GradientDrawable().apply {
                setColor(fill)
                cornerRadius = radius
                setStroke((1 * density).roundToInt().coerceAtLeast(1), stroke)
            },
            null,
        )
    }

    /** Stepper buttons light up in the accent color while they are held. */
    fun lightWhilePressed(button: Button, palette: AppPalette) {
        val density = button.resources.displayMetrics.density
        val radius = 24f * density
        val stroke = (1 * density).roundToInt().coerceAtLeast(1)
        fun disk(fill: Int, edge: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius
            setStroke(stroke, edge)
        }
        button.setTextColor(ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
            intArrayOf(palette.onAccent, palette.primaryText),
        ))
        button.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), disk(palette.accent, palette.accent))
            addState(intArrayOf(), disk(palette.button, palette.outline))
        }
    }

    fun applyLargeSwitch(switch: Switch, palette: AppPalette) = applySwitch(switch, palette, 60, 34, 28)

    fun applyCompactSwitch(switch: Switch, palette: AppPalette) = applySwitch(switch, palette, 46, 26, 20)

    private fun applySwitch(switch: Switch, palette: AppPalette, widthDp: Int, heightDp: Int, thumbDp: Int) {
        val density = switch.resources.displayMetrics.density
        fun px(value: Int) = (value * density).roundToInt()
        val thumbInset = px(3)
        switch.thumbDrawable = InsetDrawable(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(px(thumbDp), px(thumbDp))
                setColor(Color.WHITE)
            },
            thumbInset,
        )
        // Opaque white, then a full-strength tint. A translucent track turns the accent into gray
        // on the dark cards, so an on switch does not read as on.
        switch.trackDrawable = GradientDrawable().apply {
            cornerRadius = px(heightDp / 2).toFloat()
            setSize(px(widthDp), px(heightDp))
            setColor(Color.WHITE)
        }
        switch.switchMinWidth = px(widthDp)
        switch.showText = false
        switch.splitTrack = false
        switch.thumbTintList = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf(),
            ),
            intArrayOf(
                ColorUtils.setAlphaComponent(palette.secondaryText, 0x61),
                palette.onAccent,
                palette.secondaryText,
            ),
        )
        switch.trackTintList = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf(),
            ),
            intArrayOf(
                ColorUtils.setAlphaComponent(palette.trackOff, 0x61),
                palette.accent,
                palette.trackOff,
            ),
        )
    }

    fun sectionTitle(context: Context, text: String, palette: AppPalette): TextView =
        TextView(context).apply {
            this.text = text
            textSize = 13f
            setTextColor(palette.accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.08f
            setPadding(0, dp(context, 4), 0, dp(context, 8))
        }

    fun card(context: Context, palette: AppPalette): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val density = resources.displayMetrics.density
            background = rounded(palette.surface, palette.outline, 16f, density)
            setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 16))
        }

    fun matchWidth(bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = bottom }

    fun h(context: Context, gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            this.gravity = gravity
        }
}
