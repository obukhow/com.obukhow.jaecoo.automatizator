package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.model.SpeedRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowSpeedEngineTest {
    private val sensors = SpeedRule(enabled = true, belowKmh = 10)
    private val camera = SpeedRule(enabled = true, belowKmh = 15)

    private fun run(
        speeds: List<Int>,
        sensors: SpeedRule = this.sensors,
        camera: SpeedRule = this.camera,
    ): List<LowSpeedStep> {
        val steps = ArrayList<LowSpeedStep>()
        var memory = LowSpeedMemory()
        speeds.forEach { speed ->
            val step = LowSpeedEngine.step(sensors, camera, speed, memory)
            steps += step
            memory = step.memory
        }
        return steps
    }

    @Test
    fun stoppedCarDoesNotFire() {
        val steps = run(listOf(40, 0))
        assertFalse(steps.last().action.openCamera)
        assertFalse(steps.last().action.enableSensors)
        assertTrue(steps.last().memory.cameraArmed)
        assertTrue(steps.last().memory.sensorArmed)
    }

    @Test
    fun cameraFiresWhenSpeedDropsToTheChosenValue() {
        val early = run(listOf(12), camera = camera, sensors = sensors.copy(enabled = false))
        assertTrue(early.all { !it.action.openCamera })

        val armed = run(listOf(20, 16, 15), sensors = sensors.copy(enabled = false))
        assertFalse(armed[1].action.openCamera)
        assertTrue(armed[2].action.openCamera)
        assertFalse(armed[2].action.enableSensors)
    }

    @Test
    fun sensorsFireAtTheirOwnSpeed() {
        val steps = run(listOf(40, 14, 10))
        assertTrue(steps[1].action.openCamera)
        assertFalse(steps[1].action.enableSensors)
        assertFalse(steps[2].action.openCamera)
        assertTrue(steps[2].action.enableSensors)
    }

    @Test
    fun eachFeatureCanBeTurnedOff() {
        val steps = run(listOf(40, 8), sensors = sensors.copy(enabled = false), camera = camera.copy(enabled = false))
        assertTrue(steps.all { !it.action.openCamera && !it.action.enableSensors })
    }

    @Test
    fun cameraPressIsNotRepeatedWhileItStaysOpen() {
        val steps = run(listOf(40, 12, 9))
        assertTrue(steps[1].action.openCamera)
        assertFalse(steps[2].action.openCamera)
        assertTrue(steps[2].action.enableSensors)
    }

    @Test
    fun nextSlowdownWaitsUntilSpeedClimbsAgain() {
        val steps = run(listOf(40, 8, 9, 35, 14), sensors = sensors.copy(enabled = false))
        assertTrue(steps[1].action.openCamera)
        assertFalse(steps[2].action.openCamera)
        assertTrue(steps[4].action.openCamera)
    }
}
