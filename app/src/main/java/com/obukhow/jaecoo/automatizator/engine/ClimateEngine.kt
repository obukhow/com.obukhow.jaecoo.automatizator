package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.model.Compare
import com.obukhow.jaecoo.automatizator.model.DriverProfile
import com.obukhow.jaecoo.automatizator.model.Gates
import com.obukhow.jaecoo.automatizator.model.Rule
import com.obukhow.jaecoo.automatizator.model.RuleCatalog
import com.obukhow.jaecoo.automatizator.model.RuleId

enum class BlockReason {
    NONE,
    IGNITION,
    COOLDOWN,
    CUTOFF,
    NO_TEMP,
}

data class PlannedAction(
    val id: RuleId,
    val level: Int,
)

data class World(
    val nowMillis: Long,
    val engineRunning: Boolean,
    val remoteStart: Boolean,
    val outsideC: Int?,
    val headUnitOnAt: Long,
    val lastEngineOffAt: Long,
    val applied: Set<RuleId>,
)

data class Plan(
    val actions: List<PlannedAction>,
    val block: BlockReason,
)

object ClimateEngine {
    fun ignitionOn(engineRunning: Boolean, remoteStart: Boolean, allowRemoteStart: Boolean): Boolean =
        engineRunning || (remoteStart && allowRemoteStart)

    /**
     * Car seat-memory slot wins. «Driver 1 for everyone» keeps profile 1.
     * [carSlot] is null when the head unit did not answer.
     */
    fun profileSlot(forceDriverOne: Boolean, carSlot: Int?, saved: Int): Int {
        if (forceDriverOne) return 1
        if (carSlot != null && carSlot in 1..3) return carSlot
        return saved.coerceIn(1, 3)
    }

    /**
     * Bluetooth match asks before applying. Returns 0 when there is nothing to ask.
     */
    fun suggestDriver(
        bluetoothSelect: Boolean,
        connectedName: String,
        drivers: List<DriverProfile>,
        activeSlot: Int,
        dismissedName: String,
    ): Int {
        if (!bluetoothSelect) return 0
        val name = connectedName.trim()
        if (name.isEmpty()) return 0
        if (name.equals(dismissedName.trim(), ignoreCase = true)) return 0
        val match = drivers.firstOrNull { it.bluetoothName.trim().equals(name, ignoreCase = true) }
            ?: return 0
        if (match.slot == activeSlot) return 0
        return match.slot
    }

    fun plan(rules: List<Rule>, gates: Gates, world: World): Plan {
        val ignition = ignitionOn(world.engineRunning, world.remoteStart, gates.allowRemoteStart)
        if (!ignition) return Plan(emptyList(), BlockReason.IGNITION)

        if (gates.cooldownMin > 0 && world.lastEngineOffAt > 0L) {
            val offFor = world.nowMillis - world.lastEngineOffAt
            if (offFor in 0 until gates.cooldownMin * 60_000L) {
                return Plan(emptyList(), BlockReason.COOLDOWN)
            }
        }
        if (gates.cutoffMin > 0 && world.headUnitOnAt > 0L) {
            val runningFor = world.nowMillis - world.headUnitOnAt
            if (runningFor > gates.cutoffMin * 60_000L) {
                return Plan(emptyList(), BlockReason.CUTOFF)
            }
        }

        val pending = rules.filter { it.enabled && it.id !in world.applied }
        if (pending.isEmpty()) return Plan(emptyList(), BlockReason.NONE)

        if (gates.useOutdoorTemp && world.outsideC == null) {
            return Plan(emptyList(), BlockReason.NO_TEMP)
        }

        val matched = pending.mapNotNull { rule ->
            if (!temperatureMatches(rule, gates, world.outsideC)) null
            else PlannedAction(rule.id, actionLevel(rule))
        }
        val heatOn = matched.map { it.id }.toSet()
        val resolved = matched.filter { action ->
            val heat = RuleCatalog.ventilationSuppressedBy[action.id]
            heat == null || heat !in heatOn
        }
        return Plan(resolved, BlockReason.NONE)
    }

    /** Rules whose on-timer has elapsed and that have not been switched off yet. */
    fun dueOff(
        rules: List<Rule>,
        appliedAt: Map<RuleId, Long>,
        released: Set<RuleId>,
        nowMillis: Long,
    ): List<RuleId> {
        val minutes = rules.associate { it.id to it.offAfterMin }
        return appliedAt.mapNotNull { (id, at) ->
            val limit = minutes[id] ?: return@mapNotNull null
            if (id in released || limit <= 0) null
            else if (nowMillis - at >= limit * 60_000L) id
            else null
        }
    }

    private fun temperatureMatches(rule: Rule, gates: Gates, outsideC: Int?): Boolean {
        if (!gates.useOutdoorTemp) return true
        val temp = outsideC ?: return false
        val spec = RuleCatalog.def(rule.id)
        return when (spec.compare) {
            Compare.BELOW -> temp < rule.thresholdC
            Compare.ABOVE -> temp > rule.thresholdC
        }
    }

    private fun actionLevel(rule: Rule): Int {
        val spec = RuleCatalog.def(rule.id)
        return if (spec.binary) 1 else rule.level.coerceIn(1, 3)
    }
}
