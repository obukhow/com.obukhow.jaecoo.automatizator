package com.obukhow.jaecoo.automatizator

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val name = bluetoothName(intent)
        AutomationService.start(context, name)
    }

    @Suppress("DEPRECATION")
    private fun bluetoothName(intent: Intent?): String? {
        val device = intent?.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return null
        return try {
            device.name
        } catch (_: SecurityException) {
            null
        }
    }
}
