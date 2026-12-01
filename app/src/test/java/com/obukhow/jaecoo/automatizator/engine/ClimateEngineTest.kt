package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.car.OutsideTemp
import com.obukhow.jaecoo.automatizator.model.DriverProfile
import com.obukhow.jaecoo.automatizator.model.Gates
import com.obukhow.jaecoo.automatizator.model.Rule
import com.obukhow.jaecoo.automatizator.model.RuleCatalog
import com.obukhow.jaecoo.automatizator.model.RuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateEngineTest {
    private val rules = RuleCatalog.defaultRules()

    @Test
    fun heatAppliesBelowThresholdOncePerTrip() {
        val plan = ClimateEngine.plan(rules, Gates(), world(outside = 4))
        assertEquals(BlockReason.NONE, plan.block)
        assertTrue(plan.actions.any { it.id == RuleId.DRIVER_HEAT && it.level == 2 })
        assertTrue(plan.actions.any { it.id == RuleId.WHEEL })
        assertTrue(plan.actions.none { it.id == RuleId.DRIVER_VENT })

        val again = ClimateEngine.plan(
            rules,
            Gates(),
            world(outside = 4, applied = plan.actions.map { it.id }.toSet()),
        )
        assertTrue(again.actions.isEmpty())
    }

    @Test
    fun heatStaysOffAtOrAboveThreshold() {
        val plan = ClimateEngine.plan(rules, Gates(), world(outside = 10))
        assertTrue(plan.actions.none { it.id == RuleId.DRIVER_HEAT })
    }

    @Test
    fun ventilationAppliesWhenHotterAndHeatDoesNot() {
        val enabled = rules.map {
            if (it.id == RuleId.DRIVER_VENT) it.copy(enabled = true) else it
        }
        val plan = ClimateEngine.plan(enabled, Gates(), world(outside = 30))
        assertTrue(plan.actions.any { it.id == RuleId.DRIVER_VENT && it.level == 2 })
        assertTrue(plan.actions.none { it.id == RuleId.DRIVER_HEAT })
    }

    @Test
    fun ignoringTemperatureKeepsHeatAndDropsVentilationOnTheSameSeat() {
        val both = rules.map {
            if (it.id == RuleId.DRIVER_VENT || it.id == RuleId.DRIVER_HEAT) it.copy(enabled = true) else it
        }
        val plan = ClimateEngine.plan(both, Gates(useOutdoorTemp = false), world(outside = null))
        assertTrue(plan.actions.any { it.id == RuleId.DRIVER_HEAT })
        assertTrue(plan.actions.none { it.id == RuleId.DRIVER_VENT })
    }

    @Test
    fun shortStopBlocksANewTrip() {
        val now = 1_000_000L
        val plan = ClimateEngine.plan(
            rules,
            Gates(cooldownMin = 10),
            world(now = now, outside = 0, lastEngineOffAt = now - 5 * 60_000L),
        )
        assertEquals(BlockReason.COOLDOWN, plan.block)
        assertTrue(plan.actions.isEmpty())
    }

    @Test
    fun longHeadUnitSessionStopsNewActions() {
        val now = 2_000_000L
        val plan = ClimateEngine.plan(
            rules,
            Gates(cutoffMin = 10),
            world(now = now, outside = 0, headUnitOnAt = now - 11 * 60_000L),
        )
        assertEquals(BlockReason.CUTOFF, plan.block)
    }

    @Test
    fun engineOffDoesNotRun() {
        val plan = ClimateEngine.plan(rules, Gates(), world(outside = 0, engine = false))
        assertEquals(BlockReason.IGNITION, plan.block)
    }

    @Test
    fun remoteStartRunsOnlyWhenAllowed() {
        val remote = world(outside = 0, engine = false, remote = true)
        assertEquals(BlockReason.IGNITION, ClimateEngine.plan(rules, Gates(allowRemoteStart = false), remote).block)
        assertTrue(ClimateEngine.plan(rules, Gates(allowRemoteStart = true), remote).actions.isNotEmpty())
    }

    @Test
    fun normalEngineStartStillRunsWhenRemoteSwitchIsOff() {
        val plan = ClimateEngine.plan(
            rules,
            Gates(allowRemoteStart = false),
            world(outside = 0, engine = true, remote = false),
        )
        assertTrue(plan.actions.isNotEmpty())
    }

    @Test
    fun missingTemperatureBlocksSensorRules() {
        val plan = ClimateEngine.plan(rules, Gates(), world(outside = null))
        assertEquals(BlockReason.NO_TEMP, plan.block)
    }

    @Test
    fun driverOneOverrideAndBluetoothSuggestion() {
        assertEquals(1, ClimateEngine.profileSlot(forceDriverOne = true, carSlot = 3, saved = 2))
        assertEquals(3, ClimateEngine.profileSlot(forceDriverOne = false, carSlot = 3, saved = 1))
        assertEquals(2, ClimateEngine.profileSlot(forceDriverOne = false, carSlot = null, saved = 2))

        val drivers = listOf(
            DriverProfile(1, "A", "Phone A", emptyList()),
            DriverProfile(2, "B", "Phone B", emptyList()),
            DriverProfile(3, "C", "", emptyList()),
        )
        assertEquals(2, ClimateEngine.suggestDriver(true, "phone b", drivers, 1, ""))
        assertEquals(0, ClimateEngine.suggestDriver(true, "phone b", drivers, 2, ""))
        assertEquals(0, ClimateEngine.suggestDriver(true, "phone b", drivers, 1, "Phone B"))
        assertEquals(0, ClimateEngine.suggestDriver(false, "phone b", drivers, 1, ""))
    }

    @Test
    fun outsideTemperatureUsesCelsiusAndCanOffset() {
        assertEquals(21, OutsideTemp.celsius(21))
        assertEquals(-12, OutsideTemp.celsius(-12))
        assertEquals(20, OutsideTemp.celsius(60))
        assertNull(OutsideTemp.celsius(400))
    }

    @Test
    fun heatTurnsOffAfterItsOwnMinutesAndZeroNeverDoes() {
        val heat = rules.first { it.id == RuleId.DRIVER_HEAT }.copy(offAfterMin = 3)
        val wheel = rules.first { it.id == RuleId.WHEEL }.copy(offAfterMin = 0)
        val started = mapOf(RuleId.DRIVER_HEAT to 0L, RuleId.WHEEL to 0L)
        assertTrue(ClimateEngine.dueOff(listOf(heat, wheel), started, emptySet(), 3 * 60_000L - 1).isEmpty())
        assertEquals(
            listOf(RuleId.DRIVER_HEAT),
            ClimateEngine.dueOff(listOf(heat, wheel), started, emptySet(), 3 * 60_000L),
        )
        assertTrue(
            ClimateEngine.dueOff(listOf(heat, wheel), started, setOf(RuleId.DRIVER_HEAT), 10 * 60_000L).isEmpty(),
        )
    }

    private fun world(
        now: Long = 10_000L,
        outside: Int?,
        engine: Boolean = true,
        remote: Boolean = false,
        headUnitOnAt: Long = 9_000L,
        lastEngineOffAt: Long = 0L,
        applied: Set<RuleId> = emptySet(),
    ) = World(now, engine, remote, outside, headUnitOnAt, lastEngineOffAt, applied)

    @Suppress("unused")
    private fun rule(id: RuleId): Rule = rules.first { it.id == id }
}
