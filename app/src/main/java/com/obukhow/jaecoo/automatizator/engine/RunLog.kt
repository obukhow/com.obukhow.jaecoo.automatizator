package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.model.RuleId

/** One engine start: when it happened, the outside temperature, and what turned on. */
data class RunEntry(
    val startedAt: Long,
    val outsideC: Int?,
    val events: List<String>,
    val driver: String = "",
)

object RunLog {
    const val LIMIT = 40
    const val CLIMATE = "CLIMATE"
    const val PANORAMA = "PANORAMA"
    const val APPS = "APPS"
    const val SENSORS = "SENSORS"
    const val CAMERA = "CAMERA"

    fun begin(entries: List<RunEntry>, at: Long, outsideC: Int?, driver: String = ""): List<RunEntry> =
        (listOf(RunEntry(at, outsideC, emptyList(), driver)) + entries).take(LIMIT)

    /** Fills the temperature of the latest start once the sensor answers. */
    fun noteTemp(entries: List<RunEntry>, outsideC: Int?): List<RunEntry> {
        val head = entries.firstOrNull() ?: return entries
        if (outsideC == null || head.outsideC != null) return entries
        return listOf(head.copy(outsideC = outsideC)) + entries.drop(1)
    }

    /** Adds one automation to the latest start. A repeat in the same trip is ignored. */
    fun note(entries: List<RunEntry>, token: String): List<RunEntry> {
        val head = entries.firstOrNull() ?: return entries
        if (token.isEmpty() || token in head.events) return entries
        return listOf(head.copy(events = head.events + token)) + entries.drop(1)
    }

    fun rule(id: RuleId, level: Int): String = "${id.name}:${level.coerceIn(0, 3)}"

    fun encode(entries: List<RunEntry>): String =
        entries.joinToString("\n") { entry ->
            val temp = entry.outsideC?.toString().orEmpty()
            val driver = entry.driver.replace("|", " ").replace("\n", " ")
            "${entry.startedAt}|$temp|${entry.events.joinToString(",")}|$driver"
        }

    fun decode(raw: String): List<RunEntry> =
        raw.lineSequence().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split("|", limit = 4)
            val at = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val temp = parts.getOrNull(1)?.toIntOrNull()
            val events = parts.getOrNull(2).orEmpty().split(",").filter { it.isNotBlank() }
            val driver = parts.getOrNull(3).orEmpty()
            RunEntry(at, temp, events, driver)
        }.take(LIMIT).toList()
}
