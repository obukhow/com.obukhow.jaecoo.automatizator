package com.obukhow.jaecoo.automatizator.car

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.util.Log

/** Binds one Desay IVDBus service and calls get/set (transactions 1 and 2). */
internal class CarInfoBus(
    private val context: Context,
    private val servicePackage: String,
    private val serviceAction: String,
    private val label: String,
) {
    private val lock = Any()
    private val main = Handler(Looper.getMainLooper())
    private var binder: IBinder? = null
    private var binding = false
    private var bindStartedAt = 0L

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            synchronized(lock) {
                binder = service
                binding = false
                Log.i(TAG, "$label connected")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(lock) {
                binder = null
                binding = false
            }
        }
    }

    fun initialize() {
        main.post { ensureBound() }
    }

    /** The service process answered. Package presence alone is not a link. */
    fun connected(): Boolean = synchronized(lock) { binder != null }

    fun available(): Boolean = try {
        context.packageManager.getPackageInfo(servicePackage, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun publish(event: VdEvent): Boolean = synchronized(lock) {
        ensureBound()
        val remote = binder ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            event.stamp()
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeInt(1)
            event.writeToParcel(data, 0)
            remote.transact(TRANSACTION_SET, data, reply, 0)
            reply.readException()
            true
        } catch (e: Exception) {
            Log.w(TAG, "set ${event.id} failed: ${e.message}")
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    fun query(event: VdEvent): VdEvent? = synchronized(lock) {
        ensureBound()
        val remote = binder ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            event.stamp()
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeInt(1)
            event.writeToParcel(data, 0)
            remote.transact(TRANSACTION_GET, data, reply, 0)
            reply.readException()
            if (reply.readInt() == 0) {
                null
            } else {
                VdEvent.CREATOR.createFromParcel(reply).also { event ->
                    event.payload?.classLoader = VdEvent::class.java.classLoader
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "get ${event.id} failed: ${e.message}")
            null
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun ensureBound() {
        val retry = synchronized(lock) {
            if (binder != null || !available()) return
            val now = SystemClock.elapsedRealtime()
            if (binding && now - bindStartedAt < BIND_RETRY_MS) return
            binding = true
            bindStartedAt = now
            binding
        }
        if (!retry) return
        val connect = Runnable {
            val intent = Intent(serviceAction).setPackage(servicePackage)
            try {
                if (!context.bindService(intent, connection, Context.BIND_AUTO_CREATE)) {
                    synchronized(lock) { binding = false }
                    Log.w(TAG, "$label bind refused")
                }
            } catch (e: Exception) {
                synchronized(lock) { binding = false }
                Log.w(TAG, "$label bind failed: ${e.message}")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) connect.run() else main.post(connect)
    }

    companion object {
        private const val TAG = "Automatizator"
        private const val DESCRIPTOR = "com.desaysv.ivi.vdb.IVDBus"
        private const val TRANSACTION_GET = 1
        private const val TRANSACTION_SET = 2
        private const val BIND_RETRY_MS = 4_000L
    }
}
