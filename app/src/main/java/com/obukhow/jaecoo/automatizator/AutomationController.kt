package com.obukhow.jaecoo.automatizator

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.obukhow.jaecoo.automatizator.car.DesayVehicle
import com.obukhow.jaecoo.automatizator.car.VehicleSnapshot
import com.obukhow.jaecoo.automatizator.engine.BlockReason
import com.obukhow.jaecoo.automatizator.engine.ClimateEngine
import com.obukhow.jaecoo.automatizator.engine.LowSpeedEngine
import com.obukhow.jaecoo.automatizator.engine.RunEntry
import com.obukhow.jaecoo.automatizator.engine.RunLog
import com.obukhow.jaecoo.automatizator.engine.LowSpeedMemory
import com.obukhow.jaecoo.automatizator.engine.World
import com.obukhow.jaecoo.automatizator.model.DriverProfile
import com.obukhow.jaecoo.automatizator.model.DriverProfiles
import com.obukhow.jaecoo.automatizator.model.LaunchApps
import com.obukhow.jaecoo.automatizator.model.Rule
import com.obukhow.jaecoo.automatizator.model.RuleId
import com.obukhow.jaecoo.automatizator.model.SessionState
import com.obukhow.jaecoo.automatizator.model.Settings
import com.obukhow.jaecoo.automatizator.store.AutomationStore
import java.util.concurrent.Executors

enum class RunStatus {
    OFFLINE,
    WAIT_IGNITION,
    COOLDOWN,
    CUTOFF,
    NO_TEMP,
    APPLIED,
    IDLE,
}

data class Snapshot(
    val settings: Settings,
    val session: SessionState,
    val outsideC: Int?,
    val online: Boolean,
    val status: RunStatus,
)

class AutomationController(context: Context) {
    private val appContext = context.applicationContext
    private val store = AutomationStore(appContext)
    private val vehicle = DesayVehicle(appContext)
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var settings: Settings = store.loadSettings()
    private var session: SessionState = store.loadSession()
    private var runs: List<RunEntry> = store.loadRuns()
    private var outsideC: Int? = null
    private var online: Boolean = false
    private var status: RunStatus = RunStatus.OFFLINE
    private var ignoreCarSlotUntil: Long = 0L
    private var aroundViewWasShowing = false

    var listener: ((Snapshot) -> Unit)? = null

    fun runs(): List<RunEntry> = runs

    fun start() {
        executor.execute {
            vehicle.initialize()
            evaluate(force = false)
        }
    }

    fun poll() {
        executor.execute { evaluate(force = false) }
    }

    fun edit(transform: (Settings) -> Settings) {
        executor.execute {
            settings = transform(settings)
            store.saveSettings(settings)
            dispatch()
        }
    }

    fun noteScreen(on: Boolean) {
        executor.execute {
            if (on && session.headUnitOnAt == 0L) {
                session = session.copy(headUnitOnAt = System.currentTimeMillis())
                store.saveSession(session)
            }
            evaluate(force = false)
        }
    }

    fun noteBluetooth(name: String?) {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return
        executor.execute {
            val dismissed = if (trimmed.equals(session.connectedBluetooth, true)) {
                session.dismissedBluetooth
            } else {
                ""
            }
            session = session.copy(connectedBluetooth = trimmed, dismissedBluetooth = dismissed)
            store.saveSession(session)
            evaluate(force = false)
        }
    }

    fun selectDriver(slot: Int) {
        executor.execute {
            if (settings.drivers.none { it.slot == slot }) return@execute
            ignoreCarSlotUntil = System.currentTimeMillis() + 8_000L
            session = session.copy(
                activeDriver = slot,
                applied = emptySet(),
                appliedAt = emptyMap(),
                released = emptySet(),
                pendingDriver = 0,
                dismissedBluetooth = session.connectedBluetooth,
            )
            store.saveSession(session)
            vehicle.allOff()
            vehicle.recallDriver(slot)
            evaluate(force = true)
        }
    }

    fun addDriver() {
        executor.execute {
            val used = settings.drivers.map { it.slot }.toSet()
            val slot = (1..DriverProfiles.MAX).firstOrNull { it !in used } ?: return@execute
            settings = settings.copy(
                drivers = (settings.drivers + DriverProfiles.fresh(slot)).sortedBy { it.slot },
            )
            store.saveSettings(settings)
            dispatch()
        }
    }

    fun renameDriver(slot: Int, name: String) {
        val trimmed = name.trim().ifEmpty { "Водитель $slot" }
        edit { current ->
            current.copy(
                drivers = current.drivers.map { driver ->
                    if (driver.slot == slot) driver.copy(name = trimmed) else driver
                },
            )
        }
    }

    fun deleteDriver(slot: Int) {
        executor.execute {
            if (settings.drivers.size <= 1) return@execute
            val remaining = settings.drivers.filter { it.slot != slot }
            if (remaining.size == settings.drivers.size) return@execute
            settings = settings.copy(drivers = remaining)
            store.saveSettings(settings)
            if (session.activeDriver == slot) {
                session = session.copy(
                    activeDriver = remaining.first().slot,
                    applied = emptySet(),
                    appliedAt = emptyMap(),
                    released = emptySet(),
                    pendingDriver = 0,
                )
                store.saveSession(session)
                vehicle.allOff()
                vehicle.recallDriver(session.activeDriver)
                evaluate(force = true)
            } else {
                dispatch()
            }
        }
    }

    fun saveSeats(slot: Int) {
        executor.execute {
            if (settings.drivers.none { it.slot == slot }) return@execute
            vehicle.saveDriver(slot)
        }
    }

    fun applyNow() {
        executor.execute {
            session = session.copy(applied = emptySet())
            store.saveSession(session)
            evaluate(force = true)
        }
    }

    fun setBluetooth(slot: Int, deviceName: String) {
        edit { current ->
            current.copy(
                drivers = current.drivers.map { driver ->
                    if (driver.slot == slot) driver.copy(bluetoothName = deviceName) else driver
                },
            )
        }
    }

    private fun evaluate(force: Boolean) {
        val reading = vehicle.read()
        online = reading.online
        if (reading.outsideC != null) outsideC = reading.outsideC

        val now = System.currentTimeMillis()
        val knownIgnition = knownIgnition(reading)
        val wasLatched = session.engineLatched
        session = updateLatch(session, knownIgnition, now)
        val justStarted = !wasLatched && session.engineLatched

        val known = settings.drivers.map { it.slot }.toSet()
        val followCar = System.currentTimeMillis() >= ignoreCarSlotUntil
        val carPick = ClimateEngine.profileSlot(
            if (followCar) reading.driverSlot else null,
            session.activeDriver,
            known,
        )
        val matched = ClimateEngine.matchedDriver(
            session.connectedBluetooth,
            settings.drivers,
            session.dismissedBluetooth,
        )
        val slot = if (matched != 0) matched else carPick
        if (slot != session.activeDriver) {
            if (reading.online) vehicle.allOff()
            if (matched != 0 && reading.online) vehicle.recallDriver(slot)
            session = session.copy(
                activeDriver = slot,
                applied = emptySet(),
                appliedAt = emptyMap(),
                released = emptySet(),
                pendingDriver = 0,
            )
        }
        if (justStarted) {
            val driverName = profile(settings, session.activeDriver).name
            remember(RunLog.begin(runs, now, reading.outsideC, driverName))
        }
        if (session.engineLatched) remember(RunLog.noteTemp(runs, reading.outsideC))

        val speed = applyLowSpeed(reading.online, knownIgnition, reading.speedKmh)
        session = speed.session
        if (speed.sensors) noteTrip(RunLog.SENSORS)
        if (speed.camera) noteTrip(RunLog.CAMERA)

        val profile = profile(settings, session.activeDriver)
        val world = world(now, knownIgnition, reading)
        val plan = ClimateEngine.plan(profile.rules, settings.gates, world)
        val tripOpen = ClimateEngine.plan(emptyList(), settings.gates, world).block == BlockReason.NONE
        val beforeExtras = session
        if (reading.online && tripOpen) session = applyTripExtras()
        if (!beforeExtras.climateStartApplied && session.climateStartApplied) noteTrip(RunLog.CLIMATE)
        if (!beforeExtras.panoramaOpened && session.panoramaOpened) noteTrip(RunLog.PANORAMA)
        if (!beforeExtras.appsLaunched && session.appsLaunched) noteTrip(RunLog.APPS)
        if (reading.online && (force || plan.actions.isNotEmpty())) {
            plan.actions.forEach { action -> vehicle.apply(action.id, action.level) }
            if (plan.actions.isNotEmpty()) {
                val started = session.appliedAt.toMutableMap()
                plan.actions.forEach { action -> if (action.id !in started) started[action.id] = now }
                session = session.copy(
                    applied = session.applied + plan.actions.map { it.id },
                    appliedAt = started,
                )
                plan.actions.forEach { action -> noteTrip(RunLog.rule(action.id, action.level)) }
            }
        }
        val due = ClimateEngine.dueOff(profile.rules, session.appliedAt, session.released, now)
        if (reading.online && due.isNotEmpty()) {
            due.forEach { id -> vehicle.apply(id, 0) }
            session = session.copy(released = session.released + due)
        }
        status = statusFor(reading.online, knownIgnition, plan.block, session.applied)
        store.saveSession(session)
        dispatch()
    }

    private fun applyTripExtras(): SessionState {
        var next = session
        if (!next.climateStartApplied && settings.climateStart.hasWork()) {
            vehicle.applyClimateStart(settings.climateStart)
            next = next.copy(climateStartApplied = true)
        }
        if (settings.openPanorama && !next.panoramaOpened) {
            vehicle.openPanorama()
            next = next.copy(panoramaOpened = true)
        }
        if (!next.appsLaunched && settings.launchPackages.isNotEmpty()) {
            launchApps(settings.launchPackages)
            next = next.copy(appsLaunched = true)
        }
        return next
    }

    private fun launchApps(packages: List<String>) {
        val manager = appContext.packageManager
        LaunchApps.ordered(packages).forEach { packageName ->
            val intent = manager.getLaunchIntentForPackage(packageName) ?: return@forEach
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
        }
    }

    private fun applyLowSpeed(online: Boolean, ignition: Boolean?, speedKmh: Int?): SpeedOutcome {
        if (ignition == false) {
            aroundViewWasShowing = false
            return SpeedOutcome(
                session.copy(cameraArmed = false, sensorArmed = false, cameraOpen = false),
                sensors = false,
                camera = false,
            )
        }
        val showing = if (online) vehicle.aroundViewShowing() else null
        var sensors = false
        var camera = false
        if (online && settings.sensorsWithCamera && showing == true && !aroundViewWasShowing) {
            vehicle.enableParkingSensors()
            sensors = true
        }
        if (showing != null) aroundViewWasShowing = showing
        if (speedKmh == null) return SpeedOutcome(session, sensors, camera)
        val step = LowSpeedEngine.step(
            settings.sensors,
            settings.camera,
            speedKmh,
            LowSpeedMemory(session.cameraArmed, session.sensorArmed, session.cameraOpen || showing == true),
        )
        if (online) {
            if (step.action.openCamera) {
                vehicle.openAroundView()
                camera = true
            }
            if (step.action.enableSensors) {
                vehicle.enableParkingSensors()
                sensors = true
            }
        }
        return SpeedOutcome(
            session.copy(
                cameraArmed = step.memory.cameraArmed,
                sensorArmed = step.memory.sensorArmed,
                cameraOpen = step.memory.cameraOpen,
            ),
            sensors,
            camera,
        )
    }

    private fun remember(next: List<RunEntry>) {
        if (next == runs) return
        runs = next
        store.saveRuns(next)
    }

    private fun noteTrip(token: String) {
        if (!session.engineLatched) return
        remember(RunLog.note(runs, token))
    }

    private fun knownIgnition(reading: VehicleSnapshot): Boolean? {
        if (reading.engineRunning == null && reading.remoteStart == null) return null
        return ClimateEngine.ignitionOn(
            reading.engineRunning == true,
            reading.remoteStart == true,
            settings.gates.allowRemoteStart,
        )
    }

    private fun updateLatch(session: SessionState, ignition: Boolean?, now: Long): SessionState {
        if (ignition == null) return session
        return if (session.engineLatched && !ignition) {
            session.copy(
                engineLatched = false,
                applied = emptySet(),
                appliedAt = emptyMap(),
                released = emptySet(),
                lastEngineOffAt = now,
                headUnitOnAt = 0L,
                climateStartApplied = false,
                panoramaOpened = false,
                appsLaunched = false,
            )
        } else if (!session.engineLatched && ignition) {
            session.copy(
                engineLatched = true,
                headUnitOnAt = if (session.headUnitOnAt == 0L) now else session.headUnitOnAt,
            )
        } else {
            session
        }
    }

    private fun world(now: Long, ignition: Boolean?, reading: VehicleSnapshot): World {
        val engine = when {
            reading.engineRunning != null -> reading.engineRunning
            ignition == null -> session.engineLatched
            else -> false
        }
        val remote = reading.remoteStart == true
        return World(
            nowMillis = now,
            engineRunning = engine,
            remoteStart = remote,
            outsideC = outsideC,
            headUnitOnAt = session.headUnitOnAt,
            lastEngineOffAt = session.lastEngineOffAt,
            applied = session.applied,
        )
    }

    private fun statusFor(online: Boolean, ignition: Boolean?, block: BlockReason, applied: Set<RuleId>): RunStatus {
        if (!online && ignition == null && !session.engineLatched) return RunStatus.OFFLINE
        return when (block) {
            BlockReason.IGNITION -> RunStatus.WAIT_IGNITION
            BlockReason.COOLDOWN -> RunStatus.COOLDOWN
            BlockReason.CUTOFF -> RunStatus.CUTOFF
            BlockReason.NO_TEMP -> RunStatus.NO_TEMP
            BlockReason.NONE -> if (applied.isNotEmpty()) RunStatus.APPLIED else RunStatus.IDLE
        }
    }

    private fun dispatch() {
        val snap = Snapshot(settings, session, outsideC, online, status)
        val callback = listener
        main.post { callback?.invoke(snap) }
    }

    private class SpeedOutcome(
        val session: SessionState,
        val sensors: Boolean,
        val camera: Boolean,
    )

    companion object {
        fun profile(settings: Settings, slot: Int): DriverProfile =
            settings.drivers.firstOrNull { it.slot == slot } ?: settings.drivers.first()

        fun updateRule(settings: Settings, slot: Int, ruleId: RuleId, transform: (Rule) -> Rule): Settings =
            settings.copy(
                drivers = settings.drivers.map { driver ->
                    if (driver.slot != slot) driver
                    else driver.copy(rules = driver.rules.map { if (it.id == ruleId) transform(it) else it })
                },
            )
    }
}

object Automatizator {
    @Volatile
    private var controller: AutomationController? = null

    fun controller(context: Context): AutomationController =
        controller ?: synchronized(this) {
            controller ?: AutomationController(context.applicationContext).also { controller = it }
        }
}
