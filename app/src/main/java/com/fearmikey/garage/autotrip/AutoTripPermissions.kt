package com.fearmikey.garage.autotrip

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

/** Permission checks for "Start trips automatically". */
object AutoTripPermissions {

    /**
     * Seeing car connections needs Nearby devices (BLUETOOTH_CONNECT) on Android 12+; it is the
     * permission the OBD2 scanner already asks for. Android 10/11 cover it with the install-time
     * BLUETOOTH permission.
     */
    val bluetoothPermissions: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyArray()
        }

    val preciseLocationPermissions: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasBluetooth(context: Context): Boolean = bluetoothPermissions.all { granted(context, it) }

    fun hasPreciseLocation(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    /** "Allow all the time": the only way Android lets a GPS trip start while the app isn't on screen. */
    fun hasBackgroundLocation(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun notificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun status(context: Context, deviceChosen: Boolean): AutoTripStatus = AutoTripStatus.of(
        deviceChosen = deviceChosen,
        bluetoothPermission = hasBluetooth(context),
        preciseLocation = hasPreciseLocation(context),
        backgroundLocation = hasBackgroundLocation(context),
        notifications = notificationsEnabled(context),
    )

    /**
     * Whether a location trip may start right now without a tap: with "all the time" location, or
     * while the app itself is on screen (then while-in-use location applies).
     */
    fun canStartInBackground(context: Context): Boolean =
        hasPreciseLocation(context) && (hasBackgroundLocation(context) || isAppOnScreen())

    private fun isAppOnScreen(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}

/** A paired Bluetooth device offered in the picker. */
data class PairedDevice(val address: String, val name: String, val isCarAudio: Boolean)

object PairedDevices {

    /**
     * Debug builds only: fake paired devices for the emulator, which has none
     * (set by the debug-only AutoTripDebugReceiver; release code never writes it).
     */
    val debugExtra = MutableStateFlow<List<PairedDevice>>(emptyList())

    /** Paired (bonded) devices, car audio first. Empty without the Bluetooth permission or adapter. */
    @SuppressLint("MissingPermission") // checked by hasBluetooth()
    fun list(context: Context): List<PairedDevice> {
        val real = if (AutoTripPermissions.hasBluetooth(context)) {
            runCatching {
                val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                adapter?.bondedDevices.orEmpty().map { device ->
                    val major = device.bluetoothClass?.deviceClass
                    PairedDevice(
                        address = AutoTripMachine.normalizeAddress(device.address),
                        name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                        isCarAudio = major == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
                            major == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE,
                    )
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return (real + debugExtra.value)
            .distinctBy { it.address }
            .sortedWith(compareByDescending<PairedDevice> { it.isCarAudio }.thenBy { it.name.lowercase() })
    }
}
