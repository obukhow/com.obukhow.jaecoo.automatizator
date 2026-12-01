package com.obukhow.jaecoo.automatizator.model

enum class Compare { BELOW, ABOVE }

enum class RuleId {
    DRIVER_HEAT,
    PASSENGER_HEAT,
    REAR_LEFT_HEAT,
    REAR_RIGHT_HEAT,
    DRIVER_VENT,
    PASSENGER_VENT,
    WHEEL,
    WINDSHIELD,
    WINDSHIELD_BLOW,
    REAR_DEFROST,
    RECIRC,
}

data class Rule(
    val id: RuleId,
    val enabled: Boolean,
    val thresholdC: Int,
    val level: Int,
    /** Minutes until this heat or ventilation turns itself off. 0 keeps it on for the trip. */
    val offAfterMin: Int = 3,
)

data class DriverProfile(
    val slot: Int,
    val name: String,
    val bluetoothName: String,
    val rules: List<Rule>,
)

data class ClimateStart(
    val power: Boolean = false,
    val ac: Boolean = false,
    val temperatureOn: Boolean = false,
    val temperatureC: Int = 22,
    val fanOn: Boolean = false,
    val fanLevel: Int = 3,
    val recirculation: Boolean = false,
) {
    fun hasWork(): Boolean = power || ac || temperatureOn || fanOn

    companion object {
        /** Whole-degree head units: step 0 is 15°C, step 16 is 31°C. */
        fun temperatureStep(celsius: Int): Int = (celsius - 15).coerceIn(0, 16)
    }
}

data class Gates(
    val useOutdoorTemp: Boolean = true,
    val allowRemoteStart: Boolean = true,
    val cooldownMin: Int = 0,
    val cutoffMin: Int = 0,
)

data class SpeedRule(
    val enabled: Boolean = false,
    val belowKmh: Int = 15,
) {
    companion object {
        const val MIN_KMH = 5
        const val MAX_KMH = 40
        const val STEP_KMH = 5

        fun speed(kmh: Int): Int = kmh.coerceIn(MIN_KMH, MAX_KMH)
    }
}

data class Settings(
    val gates: Gates = Gates(),
    val forceDriverOne: Boolean = false,
    val bluetoothSelect: Boolean = false,
    val sensors: SpeedRule = SpeedRule(belowKmh = 10),
    val camera: SpeedRule = SpeedRule(belowKmh = 15),
    val sensorsWithCamera: Boolean = true,
    val climateStart: ClimateStart = ClimateStart(),
    val openPanorama: Boolean = false,
    val launchPackages: List<String> = emptyList(),
    val drivers: List<DriverProfile> = DriverProfiles.defaults(),
)

object LaunchApps {
    const val JEPLAY = "ru.jeplay.app"

    fun ordered(packages: Iterable<String>): List<String> =
        packages.distinct().sortedWith(compareBy<String> { it != JEPLAY }.thenBy { it.lowercase() })
}

data class SessionState(
    val activeDriver: Int = 1,
    val applied: Set<RuleId> = emptySet(),
    val engineLatched: Boolean = false,
    val headUnitOnAt: Long = 0L,
    val lastEngineOffAt: Long = 0L,
    val dismissedBluetooth: String = "",
    val connectedBluetooth: String = "",
    val pendingDriver: Int = 0,
    val cameraArmed: Boolean = false,
    val sensorArmed: Boolean = false,
    val cameraOpen: Boolean = false,
    val appliedAt: Map<RuleId, Long> = emptyMap(),
    val released: Set<RuleId> = emptySet(),
    val climateStartApplied: Boolean = false,
    val panoramaOpened: Boolean = false,
    val appsLaunched: Boolean = false,
)

object DriverProfiles {
    fun defaults(): List<DriverProfile> = (1..3).map { slot ->
        DriverProfile(
            slot = slot,
            name = "Водитель $slot",
            bluetoothName = "",
            rules = RuleCatalog.defaultRules(),
        )
    }
}

object RuleCatalog {
    data class Def(
        val id: RuleId,
        val compare: Compare,
        val binary: Boolean,
        val defaultEnabled: Boolean,
        val defaultThreshold: Int,
        val defaultLevel: Int,
    )

    val all: List<Def> = listOf(
        Def(RuleId.DRIVER_HEAT, Compare.BELOW, false, true, 10, 2),
        Def(RuleId.PASSENGER_HEAT, Compare.BELOW, false, true, 10, 2),
        Def(RuleId.REAR_LEFT_HEAT, Compare.BELOW, false, false, 5, 1),
        Def(RuleId.REAR_RIGHT_HEAT, Compare.BELOW, false, false, 5, 1),
        Def(RuleId.DRIVER_VENT, Compare.ABOVE, false, false, 26, 2),
        Def(RuleId.PASSENGER_VENT, Compare.ABOVE, false, false, 26, 2),
        Def(RuleId.WHEEL, Compare.BELOW, true, true, 10, 1),
        Def(RuleId.WINDSHIELD, Compare.BELOW, true, true, 5, 1),
        Def(RuleId.WINDSHIELD_BLOW, Compare.BELOW, true, false, 5, 1),
        Def(RuleId.REAR_DEFROST, Compare.BELOW, true, true, 5, 1),
        Def(RuleId.RECIRC, Compare.BELOW, true, false, 10, 1),
    )

    private val byId = all.associateBy { it.id }

    fun def(id: RuleId): Def = byId.getValue(id)

    fun defaultRules(): List<Rule> = all.map {
        Rule(it.id, it.defaultEnabled, it.defaultThreshold, it.defaultLevel)
    }

    /** Heat wins over ventilation on the same seat when both would fire. */
    val ventilationSuppressedBy: Map<RuleId, RuleId> = mapOf(
        RuleId.DRIVER_VENT to RuleId.DRIVER_HEAT,
        RuleId.PASSENGER_VENT to RuleId.PASSENGER_HEAT,
    )
}
