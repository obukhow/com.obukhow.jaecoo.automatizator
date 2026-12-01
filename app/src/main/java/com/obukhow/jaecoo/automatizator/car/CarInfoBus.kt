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
import android.util.Log

/** Binds one Desay IVDBus service and calls get/set (transactions 1 and 2). */
internal class CarInfoBus(
    private val context: Context,
    private val servicePackage: String,
    private val serviceAction: String,
    private val label: String,
) {
    private val lock = Any()
    private var binder: IBinder? = null
    private var binding = false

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
        Handler(Looper.getMainLooper()).post {
            synchronized(lock) { ensureBound() }
        }
    }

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
            if (reply.readInt() == 0) null else VdEvent.CREATOR.createFromParcel(reply)
        } catch (e: Exception) {
            Log.w(TAG, "get ${event.id} failed: ${e.message}")
            null
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun ensureBound() {
        if (binder != null || binding || !available()) return
        binding = true
        val intent = Intent(serviceAction).setPackage(servicePackage)
        try {
            if (!context.bindService(intent, connection, Context.BIND_AUTO_CREATE)) {
                binding = false
            }
        } catch (e: Exception) {
            binding = false
            Log.w(TAG, "bind failed: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "Automatizator"
        private const val DESCRIPTOR = "com.desaysv.ivi.vdb.IVDBus"
        private const val TRANSACTION_GET = 1
        private const val TRANSACTION_SET = 2
    }
}
