package com.obukhow.jaecoo.automatizator.car

/**
 * HVAC cmd 19 is named celsius on Desay. Values above a real outdoor range
 * are treated as the usual +40 CAN offset.
 */
object OutsideTemp {
    fun celsius(raw: Int): Int? = when {
        raw in -40..55 -> raw
        raw - 40 in -40..55 -> raw - 40
        else -> null
    }
}
