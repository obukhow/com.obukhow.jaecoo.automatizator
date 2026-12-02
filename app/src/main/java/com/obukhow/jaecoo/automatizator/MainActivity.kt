package com.obukhow.jaecoo.automatizator

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.DisplayMetrics
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.obukhow.jaecoo.automatizator.ui.AutomatizatorUi
import com.obukhow.jaecoo.automatizator.ui.theme.AppPalette

class MainActivity : AppCompatActivity() {
    private lateinit var controller: AutomationController
    private val onSnapshot: (Snapshot) -> Unit = { snapshot ->
        if (!isFinishing) ui.bind(snapshot)
    }
    private lateinit var ui: AutomatizatorUi
    private var systemDensityDpi = 0
    private var scaleRebuilds = 0

    override fun attachBaseContext(newBase: Context) {
        systemDensityDpi = newBase.applicationContext.resources.configuration.densityDpi
            .takeIf { it > 0 } ?: newBase.resources.configuration.densityDpi
        super.attachBaseContext(newBase)
        val scaled = InterfaceScale.scale(
            systemDensityDpi,
            newBase.resources.displayMetrics.widthPixels,
            newBase.resources.displayMetrics.heightPixels,
            InterfaceScale.stored(newBase),
        ) ?: return
        val locales = newBase.resources.configuration.locales
        applyOverrideConfiguration(Configuration().apply {
            densityDpi = scaled.densityDpi
            if (!locales.isEmpty) {
                setLocales(locales)
                setLayoutDirection(locales[0])
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enforceScale()
        val palette = AppPalette.DARK
        window.statusBarColor = palette.background
        window.navigationBarColor = palette.background

        controller = Automatizator.controller(this)
        ui = AutomatizatorUi(
            activity = this,
            onEdit = { transform -> controller.edit(transform) },
            onSelectDriver = { controller.selectDriver(it) },
            onSaveSeats = { controller.saveSeats(it) },
            onBluetooth = { pickBluetooth(it) },
            onApplyNow = { controller.applyNow() },
            onAddDriver = { controller.addDriver() },
            onDeleteDriver = { controller.deleteDriver(it) },
            onRenameDriver = { slot, name -> controller.renameDriver(slot, name) },
            logs = { controller.runs() },
            onInterfaceScale = { pickInterfaceScale() },
        )
        setContentView(ui.root)
        controller.listener = onSnapshot
        AutomationService.start(this)
        controller.start()
    }

    override fun onResume() {
        super.onResume()
        // Some head-unit frameworks put their own density back after the screen is shown.
        if (enforceScale() && scaleRebuilds < 1) {
            scaleRebuilds += 1
            recreate()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && enforceScale() && scaleRebuilds < 1) {
            scaleRebuilds += 1
            recreate()
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized && controller.listener === onSnapshot) controller.listener = null
        super.onDestroy()
    }

    private fun enforceScale(): Boolean {
        val metrics: DisplayMetrics = resources.displayMetrics
        val scaled = InterfaceScale.scale(
            systemDensityDpi,
            metrics.widthPixels,
            metrics.heightPixels,
            InterfaceScale.stored(this),
        ) ?: return false
        val before = metrics.densityDpi
        val changed = InterfaceScale.enforce(resources, scaled)
        return changed && resources.displayMetrics.densityDpi != before
    }

    private fun pickInterfaceScale() {
        val current = InterfaceScale.stored(this)
        val labels = InterfaceScale.CHOICES.map { getString(R.string.interface_size_value, it) }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.interface_size)
            .setSingleChoiceItems(labels, InterfaceScale.CHOICES.indexOf(current)) { dialog, which ->
                val next = InterfaceScale.CHOICES[which]
                dialog.dismiss()
                if (next == current) return@setSingleChoiceItems
                InterfaceScale.save(this, next)
                recreate()
            }
            .show()
    }

    private fun pickBluetooth(slot: Int) {
        val names = bondedNames()
        val labels = listOf(getString(R.string.bt_not_set)) + names
        AlertDialog.Builder(this)
            .setTitle(R.string.bt_pick)
            .setItems(labels.toTypedArray()) { _, which ->
                controller.setBluetooth(slot, if (which == 0) "" else labels[which])
            }
            .show()
    }

    private fun bondedNames(): List<String> = try {
        BluetoothAdapter.getDefaultAdapter()
            ?.bondedDevices
            ?.mapNotNull { device ->
                try {
                    device.name
                } catch (_: SecurityException) {
                    null
                }
            }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.sorted()
            .orEmpty()
    } catch (_: SecurityException) {
        emptyList()
    }
}
