package com.fearmikey.garage.autotrip

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Its own file on purpose: the car's Bluetooth address belongs to this phone's pairing, so it is
 * never part of the shared settings sync, backups or a phone-to-phone transfer (excluded in
 * data_extraction_rules.xml). Keyed by vehicle uuid so it survives vehicle id changes on restore.
 */
private val Context.autoTripDataStore by preferencesDataStore(name = "auto_trip")

/** The car Bluetooth device a vehicle starts trips with. */
data class AutoTripDevice(val address: String, val name: String)

@Singleton
open class AutoTripSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val store get() = context.autoTripDataStore

    /** Vehicle uuid -> chosen car device. */
    open val devices: Flow<Map<String, AutoTripDevice>> = store.data.map(::devicesOf)

    suspend fun devicesNow(): Map<String, AutoTripDevice> = devices.first()

    /** Chooses [device] for the vehicle and removes it from any other vehicle (one car, one device). */
    open suspend fun setDevice(vehicleUuid: String, device: AutoTripDevice) {
        store.edit { p ->
            val current = devicesOf(p).mapValues { it.value.address }
            AutoTripMachine.uuidsToClearOnAssign(current, vehicleUuid, device.address).forEach { uuid ->
                p.remove(addressKey(uuid))
                p.remove(nameKey(uuid))
            }
            p[addressKey(vehicleUuid)] = AutoTripMachine.normalizeAddress(device.address)
            p[nameKey(vehicleUuid)] = device.name
        }
    }

    open suspend fun clearDevice(vehicleUuid: String) {
        store.edit { p ->
            p.remove(addressKey(vehicleUuid))
            p.remove(nameKey(vehicleUuid))
        }
    }

    suspend fun machineState(): AutoTripState = AutoTripState.decode(store.data.first()[STATE_KEY])

    suspend fun setMachineState(state: AutoTripState) {
        store.edit { it[STATE_KEY] = AutoTripState.encode(state) }
    }

    private fun devicesOf(p: Preferences): Map<String, AutoTripDevice> = p.asMap().keys
        .map { it.name }
        .filter { it.startsWith(ADDRESS_PREFIX) }
        .mapNotNull { keyName ->
            val uuid = keyName.removePrefix(ADDRESS_PREFIX)
            val address = p[addressKey(uuid)]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            uuid to AutoTripDevice(address, p[nameKey(uuid)].orEmpty())
        }
        .toMap()

    private companion object {
        const val ADDRESS_PREFIX = "device_address_"
        const val NAME_PREFIX = "device_name_"
        val STATE_KEY = stringPreferencesKey("machine_state")
        fun addressKey(uuid: String) = stringPreferencesKey(ADDRESS_PREFIX + uuid)
        fun nameKey(uuid: String) = stringPreferencesKey(NAME_PREFIX + uuid)
    }
}
