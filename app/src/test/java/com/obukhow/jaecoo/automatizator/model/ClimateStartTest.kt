package com.obukhow.jaecoo.automatizator.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateStartTest {
    @Test
    fun temperatureStepUsesWholeDegreesFromFifteen() {
        assertEquals(0, ClimateStart.temperatureStep(15))
        assertEquals(7, ClimateStart.temperatureStep(22))
        assertEquals(16, ClimateStart.temperatureStep(40))
        assertEquals(0, ClimateStart.temperatureStep(10))
    }

    @Test
    fun emptyStartDoesNoWork() {
        assertFalse(ClimateStart().hasWork())
        assertTrue(ClimateStart(power = true).hasWork())
        assertFalse(ClimateStart(recirculation = true).hasWork())
    }
}
