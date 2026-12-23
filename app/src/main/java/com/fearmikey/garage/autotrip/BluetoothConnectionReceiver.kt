package com.fearmikey.garage.autotrip

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

/**
 * Car Bluetooth connected / disconnected. Declared in the manifest (ACL_CONNECTED/DISCONNECTED are
 * on Android's implicit-broadcast exception list) but disabled until some vehicle picks a car
 * device; see [AutoTripCoordinator.refreshReceiver].
 *
 * The Bluetooth stack sends these broadcasts with a temporary foreground-service allowlist
 * (PowerExemptionManager.REASON_BLUETOOTH_BROADCAST, 20 s by default), which is what lets the
 * trip service start from the background on Android 12+. docs/DECISIONS.md D4 has the details.
 */
class BluetoothConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val connected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?: return
        val transport = intent.getIntExtra(EXTRA_TRANSPORT, -1)
        if (!AutoTripMachine.isRelevantTransport(transport, deviceType(context, device))) return
        dispatch(context, device.address, connected)
    }

    @SuppressLint("MissingPermission") // checked: only read with Nearby devices granted
    private fun deviceType(context: Context, device: BluetoothDevice): Int =
        if (AutoTripPermissions.hasBluetooth(context)) {
            runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        } else {
            BluetoothDevice.DEVICE_TYPE_UNKNOWN
        }

    companion object {
        /** BluetoothDevice.EXTRA_TRANSPORT (public constant only since Android 13). */
        private const val EXTRA_TRANSPORT = "android.bluetooth.device.extra.TRANSPORT"

        /** Shared with the debug-only simulator so both take the same path. */
        fun BroadcastReceiver.dispatch(context: Context, address: String, connected: Boolean) {
            val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, AutoTripEntryPoint::class.java)
            val pending = goAsync()
            entryPoint.applicationScope().launch {
                try {
                    entryPoint.autoTripCoordinator().onAclEvent(address, connected)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
