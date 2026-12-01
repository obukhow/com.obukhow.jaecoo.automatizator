package com.obukhow.jaecoo.automatizator.ui.theme

import android.graphics.Color

data class AppPalette(
    val background: Int,
    val surface: Int,
    val button: Int,
    val outline: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val accent: Int,
    val onAccent: Int,
    val accentTrack: Int,
    val trackOff: Int,
    val success: Int,
    val ripple: Int,
    val focusRing: Int,
) {
    companion object {
        val DARK = AppPalette(
            background = Color.rgb(12, 17, 27),
            surface = Color.rgb(21, 30, 44),
            button = Color.rgb(31, 43, 61),
            outline = Color.rgb(42, 56, 75),
            primaryText = Color.rgb(241, 245, 252),
            secondaryText = Color.rgb(168, 182, 202),
            accent = Color.rgb(166, 200, 255),
            onAccent = Color.rgb(12, 17, 27),
            accentTrack = Color.rgb(50, 88, 140),
            trackOff = Color.rgb(42, 56, 75),
            success = Color.rgb(127, 205, 154),
            ripple = 0x336F9FD9.toInt(),
            focusRing = Color.rgb(166, 200, 255),
        )
    }
}
