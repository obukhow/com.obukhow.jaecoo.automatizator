package com.obukhow.jaecoo.automatizator.car

import com.obukhow.jaecoo.automatizator.model.ClimateStart
import com.obukhow.jaecoo.automatizator.model.RuleId

/** Desay carinfo modules and command ids used by climate and driver memory. */
object VehicleCodes {
    const val MODULE_CAR_SETTING = 327681
    const val MODULE_READONLY = 327684
    const val MODULE_RADAR = 327689
    const val MODULE_HVAC = 327690

    const val KEY_CMD_ID = "CMD_ID"
    const val KEY_VALUE = "VALUE"

    const val SEAT_DRIVER_VENT = 93
    const val SEAT_PASSENGER_VENT = 94
    const val SEAT_DRIVER_HEAT = 95
    const val SEAT_PASSENGER_HEAT = 96
    const val SEAT_REAR_LEFT_HEAT = 139
    const val SEAT_REAR_RIGHT_HEAT = 141

    const val WHEEL_HEAT = 160
    const val RECALL_DRIVER = 52
    const val SAVE_DRIVER = 54

    const val HVAC_OUTSIDE_TEMP = 19
    const val HVAC_FRONT_GLASS = 65
    /** Max front defrost: airflow onto the windshield, not the heated wires. */
    const val HVAC_FRONT_DEFROST = 24
    const val HVAC_REAR_DEFROST = 80
    const val HVAC_POWER = 9
    const val HVAC_AC = 1
    const val HVAC_TEMPERATURE = 10
    const val HVAC_FAN = 12
    const val HVAC_RECIRC = 8
    const val HVAC_ON = 1

    const val SUNROOF_OPERATE = 5
    const val SUNROOF_OPEN = 1

    const val READONLY_ENGINE = 74
    const val READONLY_REMOTE_START = 60
    const val READONLY_SPEED = 0
    const val READONLY_SPEED_GAUGE = 119

    const val RADAR_WORK = 17

    const val AVM_ICON_PRESS = 786834
    const val AVM_VIDEO_SIGNAL = 786635
    const val KEY_STATUS = "status"

    const val CARINFO_PACKAGE = "com.desaysv.ivi.vds.carinfo"
    const val CARINFO_ACTION = "action.desaysv.ivi.vds.carinfo.SERVICE"
    const val RVC_PACKAGE = "com.desaysv.ivi.vds.rvc"
    const val RVC_ACTION = "action.desaysv.ivi.vds.rvc.SERVICE"

    fun seatCommand(id: RuleId): Int? = when (id) {
        RuleId.DRIVER_HEAT -> SEAT_DRIVER_HEAT
        RuleId.PASSENGER_HEAT -> SEAT_PASSENGER_HEAT
        RuleId.REAR_LEFT_HEAT -> SEAT_REAR_LEFT_HEAT
        RuleId.REAR_RIGHT_HEAT -> SEAT_REAR_RIGHT_HEAT
        RuleId.DRIVER_VENT -> SEAT_DRIVER_VENT
        RuleId.PASSENGER_VENT -> SEAT_PASSENGER_VENT
        else -> null
    }

    fun hvacBinary(id: RuleId): Int? = when (id) {
        RuleId.WINDSHIELD -> HVAC_FRONT_GLASS
        RuleId.WINDSHIELD_BLOW -> HVAC_FRONT_DEFROST
        RuleId.REAR_DEFROST -> HVAC_REAR_DEFROST
        RuleId.RECIRC -> HVAC_RECIRC
        else -> null
    }
}

data class VehicleSnapshot(
    val online: Boolean,
    val outsideC: Int?,
    val engineRunning: Boolean?,
    val remoteStart: Boolean?,
    val driverSlot: Int?,
    val speedKmh: Int? = null,
)

interface Vehicle {
    fun initialize()
    fun read(): VehicleSnapshot
    fun applyLevel(id: RuleId, level: Int)
    fun setBinary(id: RuleId, on: Boolean)
    fun allOff()
    fun recallDriver(slot: Int)
    fun saveDriver(slot: Int)
    fun enableParkingSensors()
    fun openAroundView()
    fun aroundViewShowing(): Boolean?
    fun applyClimateStart(start: ClimateStart)
    fun openPanorama()
}
