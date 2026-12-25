package com.fearmikey.garage.ui.trip

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.PreferencesManager
import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.TripRepository
import com.fearmikey.garage.data.trip.MileageReport
import com.fearmikey.garage.data.trip.ReportPeriod
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.di.ApplicationScope
import com.fearmikey.garage.service.TripRecoveryManager
import com.fearmikey.garage.service.TripTrackingService
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.AppCurrency
import com.fearmikey.garage.ui.util.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

/** Business trips this week and this month, for the Trips tab card (DECISIONS D13). Canonical miles. */
data class BusinessSummary(
    val weekMiles: Double = 0.0,
    val weekAmount: Double = 0.0,
    val monthMiles: Double = 0.0,
    val monthAmount: Double = 0.0,
)

@HiltViewModel
class TripViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: TripRepository,
    preferencesRepository: PreferencesRepository,
    private val tripRecovery: TripRecoveryManager,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    /**
     * Trips deleted from the list but not from the database yet: the delete is committed when its
     * Undo snackbar goes away (or the screen closes), so Undo never has to re-create a synced row.
     */
    private val pendingDeletes = MutableStateFlow<Map<Long, TripRecord>>(emptyMap())

    val trips: StateFlow<List<TripRecord>> =
        combine(repository.getTripsForVehicle(vehicleId), pendingDeletes) { trips, pending ->
            if (pending.isEmpty()) trips else trips.filterNot { it.id in pending }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Category a new trip starts with: the vehicle's latest trip's (E15), Business for the first. */
    val defaultCategory: StateFlow<TripCategory> = trips.map { TripDates.defaultCategory(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripCategory.BUSINESS)

    /** User-configured default reimbursement rate, prefilled when logging a new trip. */
    val defaultReimbursementRate: StateFlow<Double> = preferencesRepository.mileageReimbursementRate
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            PreferencesManager.DEFAULT_MILEAGE_REIMBURSEMENT_RATE,
        )

    val currency: StateFlow<AppCurrency> = preferencesRepository.appCurrency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppCurrency.USD)

    val unitSystem: StateFlow<UnitSystem> = preferencesRepository.unitSystem
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitSystem.IMPERIAL)

    val businessSummary: StateFlow<BusinessSummary> = combine(trips, unitSystem) { list, units ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val week = MileageReport.businessTotals(list, ReportPeriod.THIS_WEEK, today, firstDay, vehicleId, units, zone)
        val month = MileageReport.businessTotals(list, ReportPeriod.THIS_MONTH, today, firstDay, vehicleId, units, zone)
        BusinessSummary(week.first, week.second, month.first, month.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSummary())

    val tripState = TripTrackingService.tripState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripTrackingService.TripState.Stopped)

    /** Trip just saved by GPS "Stop & Save" for this vehicle, offered for editing. */
    val lastSavedGpsTrip = TripTrackingService.lastSavedTrip

    /** A trip saved after Android stopped the app mid-recording (E3), announced once. */
    val interruptedTrip: StateFlow<TripRecord?> = tripRecovery.interruptedTrip

    init {
        // Android may have killed the app mid-trip without restarting the recording (force stop):
        // save that trip now rather than leaving its distance behind.
        viewModelScope.launch { tripRecovery.recoverOrphanedTrip() }
    }

    fun consumeLastSavedGpsTrip() {
        TripTrackingService.consumeLastSavedTrip()
    }

    fun consumeInterruptedTrip() {
        tripRecovery.consumeInterruptedTrip()
    }

    fun saveTrip(trip: TripRecord) {
        viewModelScope.launch {
            if (trip.id == 0L) {
                repository.insertTrip(trip.copy(vehicleId = vehicleId))
            } else {
                repository.updateTrip(trip.copy(vehicleId = vehicleId))
            }
        }
    }

    /** Hides [trip] at once; [commitDelete] or [undoDelete] settles it (Undo snackbar, E16). */
    fun requestDelete(trip: TripRecord) {
        pendingDeletes.update { it + (trip.id to trip) }
    }

    fun undoDelete(trip: TripRecord) {
        pendingDeletes.update { it - trip.id }
    }

    fun commitDelete(trip: TripRecord) {
        val pending = pendingDeletes.value[trip.id] ?: return
        // App scope: the delete must still happen if the screen closes meanwhile.
        appScope.launch {
            repository.deleteTrip(pending)
            pendingDeletes.update { it - trip.id }
        }
    }

    override fun onCleared() {
        // Leaving the screen while an Undo is still offered: the delete stands.
        val pending = pendingDeletes.value.values.toList()
        if (pending.isNotEmpty()) {
            appScope.launch { pending.forEach { repository.deleteTrip(it) } }
        }
    }
}
