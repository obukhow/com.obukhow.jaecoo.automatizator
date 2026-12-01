package com.obukhow.jaecoo.automatizator.store

import android.content.Context
import com.obukhow.jaecoo.automatizator.engine.RunEntry
import com.obukhow.jaecoo.automatizator.engine.RunLog
import com.obukhow.jaecoo.automatizator.model.ClimateStart
import com.obukhow.jaecoo.automatizator.model.LaunchApps
import com.obukhow.jaecoo.automatizator.model.DriverProfile
import com.obukhow.jaecoo.automatizator.model.DriverProfiles
import com.obukhow.jaecoo.automatizator.model.Gates
import com.obukhow.jaecoo.automatizator.model.SpeedRule
import com.obukhow.jaecoo.automatizator.model.Rule
import com.obukhow.jaecoo.automatizator.model.RuleCatalog
import com.obukhow.jaecoo.automatizator.model.RuleId
import com.obukhow.jaecoo.automatizator.model.SessionState
import com.obukhow.jaecoo.automatizator.model.Settings

class AutomationStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadSettings(): Settings {
        val drivers = driverSlots().map { readDriver(it) }.ifEmpty { DriverProfiles.one() }
        return Settings(
            gates = Gates(
                useOutdoorTemp = prefs.getBoolean("use_temp", true),
                allowRemoteStart = prefs.getBoolean("remote_start", true),
                cooldownMin = prefs.getInt("cooldown", 0).coerceIn(0, 180),
                cutoffMin = prefs.getInt("cutoff", 0).coerceIn(0, 180),
            ),
            sensors = speedRule("sensors", 10, sensors = true),
            camera = speedRule("camera", 15, sensors = false),
            sensorsWithCamera = prefs.getBoolean("sensors_with_camera", true),
            climateStart = ClimateStart(
                power = prefs.getBoolean("cl_power", false),
                ac = prefs.getBoolean("cl_ac", false),
                temperatureOn = prefs.getBoolean("cl_temp_on", false),
                temperatureC = prefs.getInt("cl_temp", 22).coerceIn(15, 31),
                fanOn = prefs.getBoolean("cl_fan_on", false),
                fanLevel = prefs.getInt("cl_fan", 3).coerceIn(1, 7),
                recirculation = prefs.getBoolean("cl_recirc", false),
            ),
            openPanorama = prefs.getBoolean("panorama", false),
            launchPackages = LaunchApps.ordered(prefs.getStringSet("launch_apps", emptySet()).orEmpty()),
            drivers = drivers,
        )
    }

    fun saveSettings(settings: Settings) {
        val editor = prefs.edit()
        editor.putBoolean("use_temp", settings.gates.useOutdoorTemp)
        editor.putBoolean("remote_start", settings.gates.allowRemoteStart)
        editor.putInt("cooldown", settings.gates.cooldownMin.coerceIn(0, 180))
        editor.putInt("cutoff", settings.gates.cutoffMin.coerceIn(0, 180))
        editor.putBoolean("sensors_on", settings.sensors.enabled)
        editor.putInt("sensors_kmh", SpeedRule.speed(settings.sensors.belowKmh))
        editor.putBoolean("camera_on", settings.camera.enabled)
        editor.putInt("camera_kmh", SpeedRule.speed(settings.camera.belowKmh))
        editor.putBoolean("sensors_with_camera", settings.sensorsWithCamera)
        editor.putBoolean("cl_power", settings.climateStart.power)
        editor.putBoolean("cl_ac", settings.climateStart.ac)
        editor.putBoolean("cl_temp_on", settings.climateStart.temperatureOn)
        editor.putInt("cl_temp", settings.climateStart.temperatureC.coerceIn(15, 31))
        editor.putBoolean("cl_fan_on", settings.climateStart.fanOn)
        editor.putInt("cl_fan", settings.climateStart.fanLevel.coerceIn(1, 7))
        editor.putBoolean("cl_recirc", settings.climateStart.recirculation)
        editor.putBoolean("panorama", settings.openPanorama)
        editor.putStringSet("launch_apps", settings.launchPackages.toSet())
        val kept = settings.drivers.map { it.slot }.toSet()
        editor.putString("driver_slots", kept.sorted().joinToString(","))
        (1..DriverProfiles.MAX).filter { it !in kept }.forEach { forgetDriver(editor, it) }
        settings.drivers.forEach { driver ->
            editor.putString(key(driver.slot, "name"), driver.name)
            editor.putString(key(driver.slot, "bt"), driver.bluetoothName)
            driver.rules.forEach { rule ->
                val id = rule.id.name
                editor.putBoolean(key(driver.slot, "${id}_on"), rule.enabled)
                editor.putInt(key(driver.slot, "${id}_t"), rule.thresholdC)
                editor.putInt(key(driver.slot, "${id}_l"), rule.level.coerceIn(1, 3))
                editor.putInt(key(driver.slot, "${id}_off"), rule.offAfterMin.coerceIn(0, 60))
            }
        }
        editor.commit()
    }

    private fun driverSlots(): List<Int> {
        val listed = prefs.getString("driver_slots", null)
        if (listed != null) {
            return listed.split(",").mapNotNull { it.toIntOrNull() }.filter { it in 1..DriverProfiles.MAX }.distinct().sorted()
        }
        val extra = (2..DriverProfiles.MAX).filter { slot ->
            val name = prefs.getString(key(slot, "name"), null)
            val bluetooth = prefs.getString(key(slot, "bt"), "").orEmpty()
            (name != null && name != "Водитель $slot") || bluetooth.isNotBlank()
        }
        return listOf(1) + extra
    }

    private fun readDriver(slot: Int): DriverProfile {
        return DriverProfile(
            slot = slot,
            name = prefs.getString(key(slot, "name"), "Водитель $slot") ?: "Водитель $slot",
            bluetoothName = prefs.getString(key(slot, "bt"), "") ?: "",
            rules = RuleCatalog.all.map { spec ->
                val id = spec.id.name
                val onKey = key(slot, "${id}_on")
                val enabled = if (prefs.contains(onKey)) {
                    prefs.getBoolean(onKey, spec.defaultEnabled)
                } else if (slot == 1 && spec.id == RuleId.RECIRC) {
                    prefs.getBoolean("cl_recirc", spec.defaultEnabled)
                } else {
                    spec.defaultEnabled
                }
                Rule(
                    id = spec.id,
                    enabled = enabled,
                    thresholdC = prefs.getInt(key(slot, "${id}_t"), spec.defaultThreshold),
                    level = prefs.getInt(key(slot, "${id}_l"), spec.defaultLevel).coerceIn(1, 3),
                    offAfterMin = prefs.getInt(key(slot, "${id}_off"), 3).coerceIn(0, 60),
                )
            },
        )
    }

    private fun forgetDriver(editor: android.content.SharedPreferences.Editor, slot: Int) {
        editor.remove(key(slot, "name"))
        editor.remove(key(slot, "bt"))
        RuleCatalog.all.forEach { spec ->
            val id = spec.id.name
            editor.remove(key(slot, "${id}_on"))
            editor.remove(key(slot, "${id}_t"))
            editor.remove(key(slot, "${id}_l"))
            editor.remove(key(slot, "${id}_off"))
        }
    }

    fun loadRuns(): List<RunEntry> = RunLog.decode(prefs.getString("run_log", "") ?: "")

    fun saveRuns(entries: List<RunEntry>) {
        prefs.edit().putString("run_log", RunLog.encode(entries)).commit()
    }

    fun loadSession(): SessionState {
        val applied = prefs.getStringSet("applied", emptySet()).orEmpty().mapNotNull { name ->
            runCatching { RuleId.valueOf(name) }.getOrNull()
        }.toSet()
        return SessionState(
            activeDriver = prefs.getInt("active", 1).coerceIn(1, 3),
            applied = applied,
            engineLatched = prefs.getBoolean("latched", false),
            headUnitOnAt = prefs.getLong("hu_on", 0L),
            lastEngineOffAt = prefs.getLong("eng_off", 0L),
            dismissedBluetooth = prefs.getString("bt_dismissed", "") ?: "",
            connectedBluetooth = prefs.getString("bt_connected", "") ?: "",
            pendingDriver = prefs.getInt("pending", 0),
            appliedAt = decodeTimes(prefs.getStringSet("applied_at", emptySet()).orEmpty()),
            released = decodeIds(prefs.getStringSet("released", emptySet()).orEmpty()),
            cameraArmed = prefs.getBoolean("ls_cam_arm", false),
            sensorArmed = prefs.getBoolean("ls_sen_arm", false),
            cameraOpen = prefs.getBoolean("ls_cam_open", false),
            climateStartApplied = prefs.getBoolean("cl_applied", false),
            panoramaOpened = prefs.getBoolean("panorama_opened", false),
            appsLaunched = prefs.getBoolean("apps_launched", false),
        )
    }

    fun saveSession(session: SessionState) {
        prefs.edit()
            .putInt("active", session.activeDriver.coerceIn(1, 3))
            .putStringSet("applied", session.applied.map { it.name }.toSet())
            .putBoolean("latched", session.engineLatched)
            .putLong("hu_on", session.headUnitOnAt)
            .putLong("eng_off", session.lastEngineOffAt)
            .putString("bt_dismissed", session.dismissedBluetooth)
            .putString("bt_connected", session.connectedBluetooth)
            .putInt("pending", session.pendingDriver)
            .putStringSet("applied_at", session.appliedAt.map { (id, at) -> "${id.name}=$at" }.toSet())
            .putStringSet("released", session.released.map { it.name }.toSet())
            .putBoolean("ls_cam_arm", session.cameraArmed)
            .putBoolean("ls_sen_arm", session.sensorArmed)
            .putBoolean("ls_cam_open", session.cameraOpen)
            .putBoolean("cl_applied", session.climateStartApplied)
            .putBoolean("panorama_opened", session.panoramaOpened)
            .putBoolean("apps_launched", session.appsLaunched)
            .commit()
    }

    private fun speedRule(name: String, defaultKmh: Int, sensors: Boolean): SpeedRule {
        val legacy = prefs.getString("low_speed", null)
        val enabled = if (prefs.contains("${name}_on")) {
            prefs.getBoolean("${name}_on", false)
        } else {
            legacy == "BOTH" || legacy == if (sensors) "SENSORS" else "CAMERA"
        }
        return SpeedRule(
            enabled = enabled,
            belowKmh = SpeedRule.speed(prefs.getInt("${name}_kmh", defaultKmh)),
        )
    }

    private fun decodeIds(names: Set<String>): Set<RuleId> =
        names.mapNotNull { name -> runCatching { RuleId.valueOf(name) }.getOrNull() }.toSet()

    private fun decodeTimes(entries: Set<String>): Map<RuleId, Long> =
        entries.mapNotNull { entry ->
            val parts = entry.split("=", limit = 2)
            val id = runCatching { RuleId.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            id to at
        }.toMap()

    private fun key(slot: Int, suffix: String) = "d${slot}_$suffix"

    companion object {
        private const val PREFS = "automatizator"
    }
}
