package com.obukhow.jaecoo.automatizator

import android.content.Context
import android.content.res.Resources
import android.util.DisplayMetrics
import kotlin.math.roundToInt

/**
 * Head units often report a low density for a large panel, so the same dp layout looks tiny.
 * 100% keeps the system density. Anything higher enlarges text and controls together.
 */
object InterfaceScale {
    const val DEFAULT = 150
    val CHOICES = intArrayOf(100, 125, 150, 200)

    private const val PREFS = "automatizator"
    private const val KEY = "interface_scale"

    fun stored(context: Context): Int =
        normalize(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, DEFAULT))

    fun save(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY, normalize(percent))
            .apply()
    }

    fun normalize(percent: Int): Int = percent.takeIf { it in CHOICES } ?: DEFAULT

    /** Scaled window, or null when the interface stays at the system density. */
    fun scale(systemDpi: Int, widthPx: Int, heightPx: Int, percent: Int): Scale? {
        val choice = normalize(percent)
        if (choice == 100 || systemDpi <= 0 || widthPx <= 0 || heightPx <= 0) return null
        val densityDpi = (systemDpi * (choice / 100f)).roundToInt()
        val density = densityDpi / DisplayMetrics.DENSITY_DEFAULT.toFloat()
        val widthDp = (widthPx / density).roundToInt()
        val heightDp = (heightPx / density).roundToInt()
        return Scale(densityDpi, density, widthDp, heightDp, minOf(widthDp, heightDp))
    }

    /** Writes [scale] into the live resources. Returns true when something had to change. */
    fun enforce(resources: Resources, scale: Scale): Boolean {
        val metrics = resources.displayMetrics
        val configuration = resources.configuration
        if (metrics.densityDpi == scale.densityDpi &&
            configuration.densityDpi == scale.densityDpi &&
            configuration.screenWidthDp == scale.widthDp &&
            configuration.screenHeightDp == scale.heightDp &&
            configuration.smallestScreenWidthDp == scale.smallestWidthDp
        ) {
            return false
        }
        val fontRatio = if (metrics.density > 0f) metrics.scaledDensity / metrics.density else 1f
        metrics.densityDpi = scale.densityDpi
        metrics.density = scale.density
        metrics.scaledDensity = scale.density * fontRatio
        configuration.densityDpi = scale.densityDpi
        configuration.screenWidthDp = scale.widthDp
        configuration.screenHeightDp = scale.heightDp
        configuration.smallestScreenWidthDp = scale.smallestWidthDp
        return true
    }

    data class Scale(
        val densityDpi: Int,
        val density: Float,
        val widthDp: Int,
        val heightDp: Int,
        val smallestWidthDp: Int,
    )
}
