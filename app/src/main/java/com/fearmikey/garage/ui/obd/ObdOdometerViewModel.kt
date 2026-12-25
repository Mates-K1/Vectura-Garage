package com.fearmikey.garage.ui.obd

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.R
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.obd.ObdAdapterConfig
import com.fearmikey.garage.obd.ObdAdapterType
import com.fearmikey.garage.obd.ObdOdometerHandoff
import com.fearmikey.garage.obd.ObdOdometerReader
import com.fearmikey.garage.obd.OdometerReadResult
import com.fearmikey.garage.ui.util.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Read from OBD" in the Update-odometer dialog (issue #113 phase 4). Reads the odometer through
 * the adapter saved on the OBD2 scanner screen. It only reports the value: the dialog prefills
 * its field and the user confirms with Save.
 */
@HiltViewModel
class ObdOdometerViewModel @Inject constructor(
    private val reader: ObdOdometerReader,
    private val handoff: ObdOdometerHandoff,
    preferencesRepository: PreferencesRepository,
) : ViewModel() {

    sealed interface State {
        data object Idle : State
        data object Reading : State

        /** [fromScan]: the value came from the scan on the OBD2 scanner screen, not a new read. */
        data class Done(val result: OdometerReadResult, val fromScan: Boolean = false) : State

        /** Bluetooth permission was refused, so nothing could be read. */
        data object PermissionDenied : State
    }

    /** The adapter saved on the OBD2 scanner screen; "Read from OBD" is only offered when there is one. */
    val savedAdapter: StateFlow<ObdAdapterConfig?> =
        preferencesRepository.savedObdAdapter.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var readJob: Job? = null

    /**
     * Called when the dialog opens or another vehicle is picked: drops any earlier result and picks
     * up a reading the scanner screen handed over for [vehicleId].
     */
    fun onVehicleSelected(vehicleId: Long) {
        readJob?.cancel()
        val pending = handoff.take(vehicleId)
        _state.value = if (pending != null) {
            State.Done(OdometerReadResult.Success(pending.km, pending.vin), fromScan = true)
        } else {
            State.Idle
        }
    }

    fun read() {
        if (_state.value == State.Reading) return
        val adapter = savedAdapter.value
        if (adapter == null) {
            _state.value = State.Done(OdometerReadResult.NoAdapter)
            return
        }
        _state.value = State.Reading
        readJob = viewModelScope.launch { _state.value = State.Done(reader.read(adapter)) }
    }

    /** Bluetooth permission was refused, so nothing can be read. */
    fun onPermissionDenied() {
        readJob?.cancel()
        _state.value = State.PermissionDenied
    }

    /** The dialog closed: stop a running read (its finally block disconnects) and forget the result. */
    fun reset() {
        readJob?.cancel()
        readJob = null
        _state.value = State.Idle
    }

    override fun onCleared() {
        readJob?.cancel()
    }
}

/** The line shown under the odometer field for a finished read, or null for a successful one. */
internal fun odometerReadMessage(result: OdometerReadResult): UiText? = when (result) {
    is OdometerReadResult.Success -> null
    OdometerReadResult.NotSupported -> UiText.res(R.string.obd_odo_not_supported)
    is OdometerReadResult.NoData -> UiText.res(R.string.obd_odo_no_data)
    OdometerReadResult.NoAdapter -> UiText.res(R.string.obd_odo_no_adapter)
    OdometerReadResult.AdapterBusy -> UiText.res(R.string.obd_odo_busy)
    is OdometerReadResult.ConnectFailed -> when (result.config.type) {
        ObdAdapterType.WIFI -> UiText.res(R.string.obd_error_connect_wifi, result.config.address)
        ObdAdapterType.BLE -> UiText.res(R.string.obd_error_connect_ble)
        ObdAdapterType.CLASSIC -> UiText.res(R.string.obd_error_connect_classic)
    }
    is OdometerReadResult.AdapterError -> UiText.Res(result.reason.messageRes, listOfNotNull(result.detail))
    OdometerReadResult.Timeout -> UiText.res(R.string.obd_error_timeout)
    OdometerReadResult.ConnectionLost -> UiText.res(R.string.obd_error_lost_connection)
}

/** True when the car answered with a VIN that differs from [vehicleVin] (a blank vehicle VIN never warns). */
internal fun isOtherCar(readVin: String?, vehicleVin: String?): Boolean {
    val read = readVin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return false
    val saved = vehicleVin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return false
    return read != saved
}
