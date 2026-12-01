package com.obukhow.jaecoo.automatizator

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat

class AutomationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var receiverRegistered = false

    private val tick = object : Runnable {
        override fun run() {
            Automatizator.controller(this@AutomationService).poll()
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val on = intent?.action == Intent.ACTION_SCREEN_ON || intent?.action == Intent.ACTION_USER_PRESENT
            Automatizator.controller(this@AutomationService).noteScreen(on)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val controller = Automatizator.controller(this)
        controller.start()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        handler.postDelayed(tick, INTERVAL_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra(EXTRA_BLUETOOTH)
        if (!name.isNullOrBlank()) {
            Automatizator.controller(this).noteBluetooth(name)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_BLUETOOTH = "bluetooth_name"
        /** Fast enough to see a slowdown through 15 and 10 km/h, not only a full stop. */
        private const val INTERVAL_MS = 2_000L

        fun start(context: Context, bluetoothName: String? = null) {
            val intent = Intent(context, AutomationService::class.java)
            if (!bluetoothName.isNullOrBlank()) intent.putExtra(EXTRA_BLUETOOTH, bluetoothName)
            context.startService(intent)
        }
    }
}
