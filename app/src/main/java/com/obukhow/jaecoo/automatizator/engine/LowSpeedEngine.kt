package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.model.SpeedRule

data class LowSpeedMemory(
    val cameraArmed: Boolean = false,
    val sensorArmed: Boolean = false,
    val cameraOpen: Boolean = false,
)

data class LowSpeedAction(
    val openCamera: Boolean = false,
    val enableSensors: Boolean = false,
)

data class LowSpeedStep(
    val memory: LowSpeedMemory,
    val action: LowSpeedAction,
)

/**
 * Each feature has its own speed, like a temperature rule.
 * It arms above the chosen speed and fires once on the way down.
 * A stopped car (0 km/h) does not fire.
 */
object LowSpeedEngine {
    fun step(
        sensors: SpeedRule,
        camera: SpeedRule,
        speedKmh: Int,
        memory: LowSpeedMemory,
    ): LowSpeedStep {
        if (speedKmh <= 0) return LowSpeedStep(memory, LowSpeedAction())

        val cameraEdge = cross(speedKmh, camera.belowKmh, memory.cameraArmed)
        val sensorEdge = cross(speedKmh, sensors.belowKmh, memory.sensorArmed)
        val openCamera = camera.enabled && cameraEdge.fire && !memory.cameraOpen
        return LowSpeedStep(
            LowSpeedMemory(
                cameraArmed = cameraEdge.armed,
                sensorArmed = sensorEdge.armed,
                cameraOpen = if (cameraEdge.above) false else memory.cameraOpen || openCamera,
            ),
            LowSpeedAction(
                openCamera = openCamera,
                enableSensors = sensors.enabled && sensorEdge.fire,
            ),
        )
    }

    private fun cross(speedKmh: Int, belowKmh: Int, armed: Boolean): Edge =
        if (speedKmh > belowKmh) Edge(armed = true, above = true, fire = false)
        else Edge(armed = false, above = false, fire = armed)

    private data class Edge(val armed: Boolean, val above: Boolean, val fire: Boolean)
}
