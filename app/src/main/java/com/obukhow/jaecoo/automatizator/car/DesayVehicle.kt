package com.obukhow.jaecoo.automatizator.car

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.obukhow.jaecoo.automatizator.model.ClimateStart
import com.obukhow.jaecoo.automatizator.model.RuleCatalog
import com.obukhow.jaecoo.automatizator.model.RuleId

class DesayVehicle(context: Context) : Vehicle {
    private val appContext = context.applicationContext
    private val bus = CarInfoBus(
        appContext,
        VehicleCodes.CARINFO_PACKAGE,
        VehicleCodes.CARINFO_ACTION,
        "carinfo",
    )
    private val aroundView = CarInfoBus(
        appContext,
        VehicleCodes.RVC_PACKAGE,
        VehicleCodes.RVC_ACTION,
        "around-view",
    )

    override fun initialize() {
        bus.initialize()
        aroundView.initialize()
    }

    override fun read(): VehicleSnapshot {
        val online = bus.available()
        if (!online) {
            return VehicleSnapshot(false, null, null, null, null)
        }
        return VehicleSnapshot(
            online = true,
            outsideC = readValue(VehicleCodes.MODULE_HVAC, VehicleCodes.HVAC_OUTSIDE_TEMP)?.let(OutsideTemp::celsius),
            engineRunning = readValue(VehicleCodes.MODULE_READONLY, VehicleCodes.READONLY_ENGINE)?.let { it == 1 || it == 2 },
            remoteStart = readValue(VehicleCodes.MODULE_READONLY, VehicleCodes.READONLY_REMOTE_START)?.let { it != 0 },
            driverSlot = readValue(VehicleCodes.MODULE_CAR_SETTING, VehicleCodes.RECALL_DRIVER)?.takeIf { it in 1..3 },
            speedKmh = readSpeed(),
        )
    }

    override fun applyLevel(id: RuleId, level: Int) {
        val cmd = VehicleCodes.seatCommand(id) ?: return
        send(VehicleCodes.MODULE_CAR_SETTING, cmd, level.coerceIn(0, 3))
    }

    override fun setBinary(id: RuleId, on: Boolean) {
        when (id) {
            RuleId.WHEEL -> send(VehicleCodes.MODULE_CAR_SETTING, VehicleCodes.WHEEL_HEAT, if (on) 1 else 0)
            else -> {
                val cmd = VehicleCodes.hvacBinary(id) ?: return
                send(VehicleCodes.MODULE_HVAC, cmd, if (on) 1 else 2)
            }
        }
    }

    override fun allOff() {
        listOf(
            RuleId.DRIVER_HEAT,
            RuleId.PASSENGER_HEAT,
            RuleId.REAR_LEFT_HEAT,
            RuleId.REAR_RIGHT_HEAT,
            RuleId.DRIVER_VENT,
            RuleId.PASSENGER_VENT,
        ).forEach { applyLevel(it, 0) }
        listOf(RuleId.WHEEL, RuleId.WINDSHIELD, RuleId.WINDSHIELD_BLOW, RuleId.REAR_DEFROST, RuleId.RECIRC)
            .forEach { setBinary(it, false) }
    }

    override fun recallDriver(slot: Int) {
        if (slot !in 1..3) return
        send(VehicleCodes.MODULE_CAR_SETTING, VehicleCodes.RECALL_DRIVER, slot)
    }

    override fun saveDriver(slot: Int) {
        if (slot !in 1..3) return
        send(VehicleCodes.MODULE_CAR_SETTING, VehicleCodes.SAVE_DRIVER, slot)
    }

    override fun enableParkingSensors() {
        val status = readValues(VehicleCodes.MODULE_RADAR, VehicleCodes.RADAR_WORK)?.firstOrNull()
        if (status == 1) return
        send(VehicleCodes.MODULE_RADAR, VehicleCodes.RADAR_WORK, 1)
    }

    override fun openAroundView() {
        val ok = aroundView.publish(VdEvent(VehicleCodes.AVM_ICON_PRESS, Bundle()))
        if (!ok) Log.w(TAG, "around view press failed")
    }

    override fun applyClimateStart(start: ClimateStart) {
        if (start.power) send(VehicleCodes.MODULE_HVAC, VehicleCodes.HVAC_POWER, VehicleCodes.HVAC_ON)
        if (start.ac) send(VehicleCodes.MODULE_HVAC, VehicleCodes.HVAC_AC, VehicleCodes.HVAC_ON)
        if (start.temperatureOn) {
            send(
                VehicleCodes.MODULE_HVAC,
                VehicleCodes.HVAC_TEMPERATURE,
                ClimateStart.temperatureStep(start.temperatureC),
            )
        }
        if (start.fanOn) send(VehicleCodes.MODULE_HVAC, VehicleCodes.HVAC_FAN, start.fanLevel.coerceIn(1, 7))
    }

    override fun openPanorama() {
        send(VehicleCodes.MODULE_CAR_SETTING, VehicleCodes.SUNROOF_OPERATE, VehicleCodes.SUNROOF_OPEN)
    }

    override fun aroundViewShowing(): Boolean? {
        val reply = aroundView.query(VdEvent(VehicleCodes.AVM_VIDEO_SIGNAL, Bundle())) ?: return null
        val payload = reply.payload ?: return null
        if (!payload.containsKey(VehicleCodes.KEY_STATUS)) return null
        return payload.getInt(VehicleCodes.KEY_STATUS) == 2
    }

    fun apply(id: RuleId, level: Int) {
        if (RuleCatalog.def(id).binary) setBinary(id, level > 0) else applyLevel(id, level)
    }

    private fun readSpeed(): Int? {
        val gauge = readValues(VehicleCodes.MODULE_READONLY, VehicleCodes.READONLY_SPEED_GAUGE)
        val displayed = gauge?.let { values -> if (values.size > 1) values[1] else values.firstOrNull() }
        displayed?.takeIf { it in 0..260 }?.let { return it }
        return readValues(VehicleCodes.MODULE_READONLY, VehicleCodes.READONLY_SPEED)
            ?.firstOrNull()
            ?.takeIf { it in 0..260 }
    }

    private fun readValue(module: Int, cmd: Int): Int? = readValues(module, cmd)?.firstOrNull()

    private fun readValues(module: Int, cmd: Int): IntArray? {
        val payload = Bundle().apply { putInt(VehicleCodes.KEY_CMD_ID, cmd) }
        val reply = bus.query(VdEvent(module, payload)) ?: return null
        return reply.payload?.getIntArray(VehicleCodes.KEY_VALUE)
    }

    private fun send(module: Int, cmd: Int, value: Int) {
        val payload = Bundle().apply {
            putInt(VehicleCodes.KEY_CMD_ID, cmd)
            putIntArray(VehicleCodes.KEY_VALUE, intArrayOf(value))
        }
        val ok = bus.publish(VdEvent(module, payload))
        if (!ok) Log.w(TAG, "write module=$module cmd=$cmd value=$value failed")
    }

    companion object {
        private const val TAG = "Automatizator"
    }
}
