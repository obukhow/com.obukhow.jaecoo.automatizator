package com.obukhow.jaecoo.automatizator

import android.bluetooth.BluetoothAdapter
import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        )
        setContentView(ui.root)
        controller.listener = onSnapshot
        AutomationService.start(this)
        controller.start()
    }

    override fun onDestroy() {
        if (controller.listener === onSnapshot) controller.listener = null
        super.onDestroy()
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
