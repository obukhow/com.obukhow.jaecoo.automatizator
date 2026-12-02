package com.obukhow.jaecoo.automatizator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterfaceScaleTest {
    @Test
    fun aWideLowDensityPanelAt150MatchesThePreviewCanvas() {
        val scale = InterfaceScale.scale(160, 1920, 1080, 150)!!

        assertEquals(240, scale.densityDpi)
        assertEquals(1280, scale.widthDp)
        assertEquals(720, scale.heightDp)
    }

    @Test
    fun oneHundredPercentLeavesTheSystemDensity() {
        assertNull(InterfaceScale.scale(160, 1920, 720, 100))
    }

    @Test
    fun anUnknownChoiceFallsBackToTheDefault() {
        assertEquals(InterfaceScale.DEFAULT, InterfaceScale.normalize(175))
        assertEquals(240, InterfaceScale.scale(160, 1920, 1080, 175)!!.densityDpi)
    }

    @Test
    fun doubleSizeHalvesTheDpCanvas() {
        val scale = InterfaceScale.scale(160, 1920, 720, 200)!!

        assertEquals(320, scale.densityDpi)
        assertEquals(960, scale.widthDp)
        assertEquals(360, scale.heightDp)
    }
}
