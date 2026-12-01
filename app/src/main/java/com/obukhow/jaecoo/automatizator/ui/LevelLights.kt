package com.obukhow.jaecoo.automatizator.ui

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import com.obukhow.jaecoo.automatizator.ui.theme.AppPalette
import kotlin.math.roundToInt

/** Three cutouts. Light shows through every slot up to the chosen level. */
class LevelLights(context: Context) : View(context) {
    var level: Int = 1
        set(value) {
            val next = value.coerceIn(1, 3)
            if (field == next) return
            field = next
            contentDescription = next.toString()
            invalidate()
        }

    var onPick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val padX = dp(8f)
    private val padY = dp(14f)
    private val slotWidth = dp(52f)
    private val slotHeight = dp(36f)
    private val gap = dp(8f)
    private val radius = dp(8f)
    private val slot = RectF()
    private val clip = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = dp(15f)
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isClickable = true
        contentDescription = level.toString()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = (padX * 2 + slotWidth * 3 + gap * 2).roundToInt()
        val height = (padY * 2 + slotHeight).roundToInt()
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        for (index in 0 until 3) {
            val left = padX + index * (slotWidth + gap)
            slot.set(left, padY, left + slotWidth, padY + slotHeight)
            drawCutout(canvas, slot, index < level, (index + 1).toString())
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val picked = slotAt(event.x, event.y)
            if (picked != null) {
                level = picked
                onPick?.invoke(picked)
                performClick()
            }
        }
        return true
    }

    private fun drawCutout(canvas: Canvas, rect: RectF, lit: Boolean, number: String) {
        if (lit) {
            glow.color = Color.rgb(166, 200, 255)
            glow.alpha = 40
            glow.maskFilter = BlurMaskFilter(dp(8f), BlurMaskFilter.Blur.NORMAL)
            canvas.drawRoundRect(rect, radius, radius, glow)
            glow.maskFilter = null
            glow.alpha = 255
        }
        fill.shader = if (lit) {
            RadialGradient(
                rect.centerX(),
                rect.centerY() + dp(2f),
                rect.width() * 0.72f,
                intArrayOf(Color.rgb(238, 245, 255), Color.rgb(197, 220, 255), Color.rgb(142, 182, 245)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else {
            RadialGradient(
                rect.centerX(),
                rect.centerY() - dp(2f),
                rect.width() * 0.7f,
                intArrayOf(Color.rgb(18, 25, 36), Color.rgb(7, 11, 18)),
                floatArrayOf(0f, 0.8f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
        rim.strokeWidth = dp(if (lit) 2f else 1f)
        rim.color = if (lit) Color.argb(13, 18, 32, 58) else Color.argb(140, 0, 0, 0)
        val inset = rim.strokeWidth / 2f
        canvas.drawRoundRect(
            rect.left + inset,
            rect.top + inset,
            rect.right - inset,
            rect.bottom - inset,
            radius,
            radius,
            rim,
        )

        clip.rewind()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        val layer = canvas.save()
        canvas.clipPath(clip)
        shade.color = if (lit) Color.argb(90, 12, 24, 48) else Color.argb(190, 0, 0, 0)
        shade.maskFilter = BlurMaskFilter(dp(if (lit) 3f else 4.5f), BlurMaskFilter.Blur.NORMAL)
        canvas.drawRect(rect.left, rect.top - dp(5f), rect.right, rect.top + dp(if (lit) 4f else 8f), shade)
        if (lit) {
            shade.color = Color.argb(140, 255, 255, 255)
            shade.maskFilter = BlurMaskFilter(dp(3f), BlurMaskFilter.Blur.NORMAL)
            canvas.drawRect(rect.left, rect.bottom - dp(5f), rect.right, rect.bottom + dp(2f), shade)
        }
        shade.maskFilter = null
        canvas.restoreToCount(layer)

        label.color = if (lit) AppPalette.DARK.onAccent else Color.rgb(110, 125, 146)
        val baseline = rect.centerY() - (label.ascent() + label.descent()) / 2f
        canvas.drawText(number, rect.centerX(), baseline, label)
    }

    private fun slotAt(x: Float, y: Float): Int? {
        for (index in 0 until 3) {
            val left = padX + index * (slotWidth + gap)
            slot.set(left, padY, left + slotWidth, padY + slotHeight)
            if (slot.contains(x, y)) return index + 1
        }
        return null
    }

    private fun dp(value: Float): Float = value * density
}
