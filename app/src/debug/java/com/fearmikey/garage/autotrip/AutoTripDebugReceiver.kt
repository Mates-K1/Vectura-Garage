package com.fearmikey.garage.autotrip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fearmikey.garage.autotrip.BluetoothConnectionReceiver.Companion.dispatch
import com.fearmikey.garage.data.repository.VehicleRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Debug builds only. The emulator has no car to pair with, so this drives "Start trips
 * automatically" from adb through the same coordinator entry point as the real receiver:
 *
 *   A=com.fearmikey.garage.debug.AUTOTRIP; P=com.fearmikey.garage
 *   adb shell am broadcast -a $A -p $P --es op fake_paired --es address AA:BB:CC:DD:EE:01 --es name "My Car"
 *   adb shell am broadcast -a $A -p $P --es op assign --el vehicle_id 1 --es address AA:BB:CC:DD:EE:01 --es name "My Car"
 *   adb shell am broadcast -a $A -p $P --es op grace --el ms 20000
 *   adb shell am broadcast -a $A -p $P --es op connect --es address AA:BB:CC:DD:EE:01
 *   adb shell am broadcast -a $A -p $P --es op disconnect --es address AA:BB:CC:DD:EE:01
 *
 * A shell broadcast doesn't carry the Bluetooth stack's foreground-service allowlist. To mimic it,
 * run `adb shell cmd deviceidle tempwhitelist -d 20000 com.fearmikey.garage` first (same
 * "FGS start allowed, no while-in-use" allowlist type the real ACL broadcast gets).
 */
class AutoTripDebugReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DebugEntryPoint {
        fun vehicleRepository(): VehicleRepository
    }

    override fun onReceive(context: Context, intent: Intent) {
        val address = intent.getStringExtra("address").orEmpty()
        val name = intent.getStringExtra("name") ?: address
        Log.i(TAG, "op=${intent.getStringExtra("op")} address=$address")
        when (intent.getStringExtra("op")) {
            "connect" -> dispatch(context, address, connected = true)
            "disconnect" -> dispatch(context, address, connected = false)
            "fake_paired" -> PairedDevices.debugExtra.value = PairedDevices.debugExtra.value +
                PairedDevice(AutoTripMachine.normalizeAddress(address), name, isCarAudio = intent.getBooleanExtra("car", true))
            "grace" -> coordinator(context).debugGraceMillis = intent.getLongExtra("ms", 20_000L)
            "assign" -> {
                val vehicleId = intent.getLongExtra("vehicle_id", -1L)
                val app = context.applicationContext
                val pending = goAsync()
                EntryPointAccessors.fromApplication(app, AutoTripEntryPoint::class.java).applicationScope().launch {
                    try {
                        val repo = EntryPointAccessors.fromApplication(app, DebugEntryPoint::class.java).vehicleRepository()
                        val uuid = repo.getAllVehicles().first().firstOrNull { it.id == vehicleId }?.uuid
                        if (uuid.isNullOrBlank()) {
                            Log.w(TAG, "No vehicle $vehicleId")
                        } else {
                            coordinator(app).setDevice(uuid, AutoTripDevice(address, name))
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private fun coordinator(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, AutoTripEntryPoint::class.java).autoTripCoordinator()

    private companion object {
        const val TAG = "AutoTripDebug"
    }
}
