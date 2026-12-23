package com.fearmikey.garage.autotrip

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.di.ApplicationScope
import com.fearmikey.garage.service.TripTrackingService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs [AutoTripMachine] for real: one event at a time, state persisted in [AutoTripSettingsStore],
 * effects carried out on [TripTrackingService] and [AutoTripNotifications].
 *
 * Entry points: [onAclEvent] (BluetoothConnectionReceiver, and the debug-only simulator), [post]
 * (the trip service reporting starts, stops and its grace timer), and the per-vehicle settings.
 */
@Singleton
class AutoTripCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AutoTripSettingsStore,
    private val vehicleRepository: VehicleRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Debug builds only (set by AutoTripDebugReceiver): a short grace period for emulator tests. */
    @Volatile
    var debugGraceMillis: Long? = null

    suspend fun onAclEvent(address: String, connected: Boolean, now: Long = System.currentTimeMillis()) {
        handle(if (connected) AutoTripEvent.Connected(address, now) else AutoTripEvent.Disconnected(address, now))
    }

    fun post(event: AutoTripEvent) {
        scope.launch { handle(event) }
    }

    suspend fun handle(event: AutoTripEvent) = mutex.withLock { process(event) }

    private suspend fun process(event: AutoTripEvent) {
        val vehicles = vehicleRepository.getAllVehicles().first()
        val devices = store.devicesNow()
        val idByUuid = vehicles.filter { it.uuid.isNotBlank() }.associate { it.uuid to it.id }
        val context = AutoTripContext(
            vehiclesByAddress = AutoTripMachine.vehiclesByAddress(devices.mapValues { it.value.address }, idByUuid),
            tripRunning = TripTrackingService.tripState.value is TripTrackingService.TripState.Active,
            canStartInBackground = AutoTripPermissions.canStartInBackground(this.context),
            graceMillis = debugGraceMillis ?: AutoTripMachine.DEFAULT_GRACE_MILLIS,
        )
        val before = store.machineState()
        val transition = AutoTripMachine.reduce(before, event, context)
        if (transition.state != before || transition.effects.isNotEmpty()) {
            Log.i(TAG, "$event: $before -> ${transition.state} ${transition.effects}")
        }
        if (transition.state != before) store.setMachineState(transition.state)
        transition.effects.forEach { execute(it, vehicles, devices) }
    }

    private suspend fun execute(effect: AutoTripEffect, vehicles: List<Vehicle>, devices: Map<String, AutoTripDevice>) {
        fun deviceName(address: String) = devices.values.firstOrNull {
            AutoTripMachine.normalizeAddress(it.address) == address
        }?.name?.takeIf { it.isNotBlank() } ?: address
        fun vehicleName(id: Long) = vehicles.firstOrNull { it.id == id }?.let(::displayName).orEmpty()

        when (effect) {
            is AutoTripEffect.StartTrip -> {
                val intent = serviceIntent(TripTrackingService.ACTION_START)
                    .putExtra(TripTrackingService.EXTRA_VEHICLE_ID, effect.vehicleId)
                    .putExtra(TripTrackingService.EXTRA_AUTO_ADDRESS, effect.address)
                    .putExtra(TripTrackingService.EXTRA_AUTO_DEVICE_NAME, deviceName(effect.address))
                try {
                    // Allowed from the background by the Bluetooth broadcast's FGS allowlist
                    // (REASON_BLUETOOTH_BROADCAST); see docs/DECISIONS.md D4.
                    context.startForegroundService(intent)
                } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException
                    Log.w(TAG, "Background trip start refused; asking instead", e)
                    process(AutoTripEvent.StartFailed(effect.vehicleId, effect.address))
                } catch (e: SecurityException) {
                    Log.w(TAG, "Background trip start refused; asking instead", e)
                    process(AutoTripEvent.StartFailed(effect.vehicleId, effect.address))
                }
            }
            is AutoTripEffect.AskToStart -> AutoTripNotifications.showAsk(
                context,
                vehicleId = effect.vehicleId,
                address = effect.address,
                vehicleName = vehicleName(effect.vehicleId),
                deviceName = deviceName(effect.address),
            )
            AutoTripEffect.DismissAsk -> AutoTripNotifications.dismissAsk(context)
            is AutoTripEffect.BeginGrace -> sendToService(
                serviceIntent(TripTrackingService.ACTION_AUTO_GRACE_BEGIN)
                    .putExtra(TripTrackingService.EXTRA_STOP_AT, effect.stopAt),
            )
            AutoTripEffect.EndGrace -> sendToService(serviceIntent(TripTrackingService.ACTION_AUTO_GRACE_END))
            is AutoTripEffect.StopTrip -> sendToService(
                serviceIntent(TripTrackingService.ACTION_STOP)
                    .putExtra(TripTrackingService.EXTRA_END_TIME, effect.endTime),
            )
            is AutoTripEffect.SwitchTrip -> sendToService(
                serviceIntent(TripTrackingService.ACTION_SWITCH_VEHICLE)
                    .putExtra(TripTrackingService.EXTRA_VEHICLE_ID, effect.vehicleId)
                    .putExtra(TripTrackingService.EXTRA_AUTO_ADDRESS, effect.address)
                    .putExtra(TripTrackingService.EXTRA_AUTO_DEVICE_NAME, deviceName(effect.address))
                    .putExtra(TripTrackingService.EXTRA_END_TIME, effect.endTime),
            )
        }
    }

    private fun serviceIntent(action: String) = Intent(context, TripTrackingService::class.java).setAction(action)

    /** Commands for a trip that is already running (its foreground service keeps the app startable). */
    private fun sendToService(intent: Intent) {
        try {
            context.startService(intent)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Trip service not reachable for ${intent.action}", e)
        }
    }

    /** Chooses the car device for a vehicle (moving it off any other vehicle). */
    suspend fun setDevice(vehicleUuid: String, device: AutoTripDevice) {
        store.setDevice(vehicleUuid, device)
        refreshReceiver()
    }

    /** Turns automatic trips off for a vehicle; a trip it is managing keeps recording, unmanaged. */
    suspend fun clearDevice(vehicleUuid: String) {
        val address = store.devicesNow()[vehicleUuid]?.address
        store.clearDevice(vehicleUuid)
        val state = store.machineState()
        val managed = when (state) {
            is AutoTripState.Asking -> state.address
            is AutoTripState.Recording -> state.address
            is AutoTripState.Grace -> state.address
            AutoTripState.Idle -> null
        }
        if (address != null && managed == AutoTripMachine.normalizeAddress(address)) {
            handle(AutoTripEvent.Detach)
        }
        refreshReceiver()
    }

    /**
     * The Bluetooth receiver is disabled in the manifest and only enabled while some vehicle has a
     * car device, so the app isn't woken for every headset connection when nobody uses this.
     */
    suspend fun refreshReceiver() {
        val enabled = store.devicesNow().isNotEmpty()
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, BluetoothConnectionReceiver::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    companion object {
        private const val TAG = "AutoTrip"

        fun displayName(vehicle: Vehicle): String =
            listOfNotNull(vehicle.year?.toString(), vehicle.make, vehicle.model)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { vehicle.vin }
    }
}

/** For components Hilt can't inject directly (manifest receivers, the debug simulator). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoTripEntryPoint {
    fun autoTripCoordinator(): AutoTripCoordinator

    @ApplicationScope
    fun applicationScope(): CoroutineScope
}
