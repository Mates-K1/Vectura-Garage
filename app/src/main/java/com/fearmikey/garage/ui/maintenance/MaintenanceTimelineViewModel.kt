package com.fearmikey.garage.ui.maintenance

import com.fearmikey.garage.data.cost.OneOffExpenses
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.VehicleType
import com.fearmikey.garage.data.repository.ChargingRepository
import com.fearmikey.garage.data.repository.FuelRepository
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.ui.components.OdometerReadings
import com.fearmikey.garage.ui.fuel.OdometerReading
import com.fearmikey.garage.notification.WorkScheduler
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.UnitSystem
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import com.fearmikey.garage.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MaintenanceTimelineViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val maintenanceRepository: MaintenanceRepository,
    vehicleRepository: VehicleRepository,
    preferencesRepository: PreferencesRepository,
    fuelRepository: FuelRepository,
    chargingRepository: ChargingRepository,
    @ApplicationContext private val context: Context,
    /** Deletes run after an Undo window and may land as the screen closes, so they outlive the ViewModel. */
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    val unitSystem: StateFlow<UnitSystem> = preferencesRepository.unitSystem
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitSystem.IMPERIAL)

    val currencySymbol: StateFlow<String> = preferencesRepository.appCurrency
        .map { it.symbol }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "$")

    val vehicleType: StateFlow<VehicleType> = vehicleRepository.getVehicleById(vehicleId)
        .map { it?.vehicleType ?: VehicleType.CAR }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleType.CAR)

    // One-off expenses (car wash, tolls...; D14) live on the Expenses tab, not on the Timeline.
    val records: StateFlow<List<MaintenanceRecord>> = maintenanceRepository.getRecordsForVehicle(vehicleId)
        .map(OneOffExpenses::withoutExpenses)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _filter = MutableStateFlow(TimelineFilter())
    val filter: StateFlow<TimelineFilter> = _filter.asStateFlow()

    /** [records] with the current [filter] applied. */
    val filteredRecords: StateFlow<List<MaintenanceRecord>> = combine(records, _filter) { all, filter ->
        filter.apply(all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChanged(query: String) = _filter.update { it.copy(query = query) }

    fun onCategoryToggled(category: MaintenanceCategory) = _filter.update {
        it.copy(categories = if (category in it.categories) it.categories - category else it.categories + category)
    }

    fun onDateRangeSelected(range: TimelineDateRange) = _filter.update { it.copy(dateRange = range) }

    fun onReceiptsOnlyToggled() = _filter.update { it.copy(receiptsOnly = !it.receiptsOnly) }

    fun onHideAutoEntriesToggled() = _filter.update { it.copy(hideAutoEntries = !it.hideAutoEntries) }

    fun clearFilters() = _filter.update { TimelineFilter() }

    /** Highest logged reading, or the vehicle's initial mileage while nothing has been logged. */
    val latestMileage: StateFlow<Double?> = combine(
        maintenanceRepository.getLatestMileageForVehicle(vehicleId),
        vehicleRepository.getVehicleById(vehicleId),
    ) { latest, vehicle -> OdometerReadings.knownMileage(latest, vehicle?.initialMileage) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Every dated odometer reading (maintenance, fuel, charging) for the forms' order check (issue #118). */
    val odometerReadings: StateFlow<List<OdometerReading>> = combine(
        maintenanceRepository.getRecordsForVehicle(vehicleId),
        fuelRepository.getRecordsForVehicle(vehicleId),
        chargingRepository.getRecordsForVehicle(vehicleId),
    ) { maintenance, fuel, charging -> OdometerReading.fromRecords(maintenance, fuel, charging) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The vehicle's initial mileage, checked only while nothing dated has been logged. */
    val initialMileage: StateFlow<Double?> = vehicleRepository.getVehicleById(vehicleId)
        .map { it?.initialMileage }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun receiptFileFor(filename: String): File? = maintenanceRepository.imageFileFor(filename)

    fun saveRecord(
        record: MaintenanceRecord,
        newPickedFiles: List<Uri> = emptyList(),
        removedAttachments: List<MaintenanceAttachment> = emptyList(),
    ) {
        viewModelScope.launch {
            maintenanceRepository.saveRecord(
                record = record.copy(vehicleId = vehicleId),
                newPickedFiles = newPickedFiles,
                removedAttachments = removedAttachments,
            )
            WorkScheduler.triggerImmediateReminderCheck(context)
            WorkScheduler.triggerImmediateLubeLoggerSync(context)
        }
    }

    fun deleteRecord(record: MaintenanceRecord) {
        appScope.launch {
            maintenanceRepository.deleteRecord(record)
            WorkScheduler.triggerImmediateReminderCheck(context)
            WorkScheduler.triggerImmediateLubeLoggerSync(context)
        }
    }
}
