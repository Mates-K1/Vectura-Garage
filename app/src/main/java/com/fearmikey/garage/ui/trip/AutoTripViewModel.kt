package com.fearmikey.garage.ui.trip

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.autotrip.AutoTripCoordinator
import com.fearmikey.garage.autotrip.AutoTripDevice
import com.fearmikey.garage.autotrip.AutoTripMachine
import com.fearmikey.garage.autotrip.AutoTripSettingsStore
import com.fearmikey.garage.autotrip.PairedDevice
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.ui.navigation.Destinations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AutoTripUiState(
    val loaded: Boolean = false,
    val vehicleUuid: String = "",
    /** The car device this vehicle starts trips with; null = automatic trips off. */
    val device: AutoTripDevice? = null,
    /** Normalized address -> name of the other vehicle that uses it (picking it moves it here). */
    val usedByOtherVehicle: Map<String, String> = emptyMap(),
)

/** Per-vehicle "Start trips automatically" setting on the Trips tab. */
@HiltViewModel
class AutoTripViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    vehicleRepository: VehicleRepository,
    store: AutoTripSettingsStore,
    private val coordinator: AutoTripCoordinator,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    val state: StateFlow<AutoTripUiState> = combine(vehicleRepository.getAllVehicles(), store.devices) { vehicles, devices ->
        val uuid = vehicles.firstOrNull { it.id == vehicleId }?.uuid.orEmpty()
        AutoTripUiState(
            loaded = true,
            vehicleUuid = uuid,
            device = devices[uuid],
            usedByOtherVehicle = devices
                .filterKeys { it != uuid }
                .mapNotNull { (otherUuid, device) ->
                    vehicles.firstOrNull { it.uuid == otherUuid }?.let {
                        AutoTripMachine.normalizeAddress(device.address) to AutoTripCoordinator.displayName(it)
                    }
                }
                .toMap(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoTripUiState())

    fun choose(device: PairedDevice) {
        val uuid = state.value.vehicleUuid.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { coordinator.setDevice(uuid, AutoTripDevice(device.address, device.name)) }
    }

    fun turnOff() {
        val uuid = state.value.vehicleUuid.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { coordinator.clearDevice(uuid) }
    }
}
